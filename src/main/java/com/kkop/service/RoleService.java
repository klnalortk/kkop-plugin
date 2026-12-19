package com.kkop.service;

import com.kkop.KkopPlugin;
import com.kkop.domain.OwnerState;
import com.kkop.domain.PlayerIdentity;
import com.kkop.permission.PermissionManager;
import com.kkop.repository.PlayerRepository;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public class RoleService {
    private final KkopPlugin plugin;
    private final PlayerRepository repo;
    private final PermissionManager pm;
    private final AuditService audit;

    /** v5.2.0：任期到期提醒节流（同一任期每 5 分钟最多提醒一次，避免状态机每 60 秒巡检刷屏） */
    private final Map<UUID, Long> lastExpiryWarn = new java.util.concurrent.ConcurrentHashMap<>();

    public RoleService(KkopPlugin plugin) {
        this.plugin = plugin;
        this.repo = plugin.getRepository();
        this.pm = plugin.getPermissionManager();
        this.audit = plugin.getAuditService();
    }

    public void setRank(UUID uuid, int rank, UUID actor) {
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        int old = id.getRank();
        id.setRank(rank);
        repo.savePlayer(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            // OP 权限优先于 PermissionAttachment，降级时若不同步去 OP，
            // 玩家表面 rank 降了、实际仍能执行所有 OP 指令 —— 即"/deop 没效果"。
            pm.stripOp(p);
            pm.applyRank(p, rank);
            plugin.getDisplayUtil().refresh(p);
        }
        audit.log(actor, "set_rank", uuid, old + " -> " + rank);
    }

    public void grantOwner(UUID uuid, UUID actor, boolean permanent) {
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        lastExpiryWarn.remove(uuid);
        id.setOwner(true);
        id.setOwnerState(OwnerState.NORMAL);
        id.setTermEnd(permanent ? 0 : System.currentTimeMillis() + plugin.getCooldownManager().getOwnerDuration());
        repo.savePlayer(uuid);
        repo.flushNow();   // 服主变更是关键权限操作，立即落盘不等后台批量
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) { pm.applyOwner(p); p.setOp(true); plugin.getDisplayUtil().refresh(p); }
        audit.log(actor, "grant_owner", uuid, permanent ? "permanent" : "temporary");
    }

    /**
     * 撤销服主身份。
     *
     * D7 修复：之前 revokeOwner 保留原 rank、puppetize 强制 rank3，两者语义不一致。
     * 现在 rank 处置统一由 security.revoke-rank 配置决定：
     *   keep   保留当前 rank（默认）
     *   reset  归零为 rank0
     *   demote 降为 rank1
     */
    public void revokeOwner(UUID uuid, UUID actor) {
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        lastExpiryWarn.remove(uuid);
        id.setOwner(false);
        id.setOwnerState(OwnerState.NORMAL);
        id.setTermEnd(0);

        String mode = plugin.getConfig().getString("security.revoke-rank", "keep").toLowerCase();
        if ("reset".equals(mode)) {
            id.setRank(0);
        } else if ("demote".equals(mode)) {
            id.setRank(1);
        }
        repo.savePlayer(uuid);
        repo.flushNow();   // 服主变更是关键权限操作，立即落盘不等后台批量

        Player p = Bukkit.getPlayer(uuid);
        // 必须先 stripOp 再 applyRank：OP 权限优先于任何 PermissionAttachment，
        // 顺序反了则降级只是"表面降级"，实际仍保有 OP 的全部能力。
        if (p != null) { pm.stripOp(p); pm.applyRank(p, id.getRank()); plugin.getDisplayUtil().refresh(p); }
        audit.log(actor, "revoke_owner", uuid, "op-stripped, rank-mode=" + mode);
    }

    /**
     * 架空服主为"笨服主"。
     *
     * D7 修复：记录架空前的原始 rank，解除架空时可精确还原，
     * 不再出现"架空前 rank2、解除后只剩 rank3 或 rank0"的错乱。
     */
    public void puppetize(UUID uuid, UUID actor) {
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        if (!id.isOwner()) return;
        id.setOwner(false);
        id.setOwnerState(OwnerState.PUPPET);
        id.setOriginalRank(id.getRank());   // 记录原 rank
        id.setRank(3);
        repo.savePlayer(uuid);
        repo.flushNow();   // 架空是关键权限操作，立即落盘不等后台批量
        Player p = Bukkit.getPlayer(uuid);
        // 关键：不能用 applyRank(3) —— rank3 含 bukkit.command.* 会放行 /op，
        // 笨服主一句 /op 自己就能把服主权抢回去，架空形同虚设。
        // applyPuppet 在 rank3 基础上显式否定全部 OP 节点并强制去 OP。
        if (p != null) {
            pm.applyPuppet(p);
            plugin.getDisplayUtil().refresh(p);
            // v5.2.1：被架空 = 成就解锁，周围持续冒紫色气泡（粒子由 PuppetEffectTask 生成）
            if (plugin.getConfig().getBoolean("puppet.effect", true)) {
                p.sendTitle("\u00a76\u2605 \u6210\u5c31\u89e3\u9501 \u2605",
                    "\u00a75\u88ab\u63a7\u5236\u7684\u7b28\u670d\u4e3b\uff5e\u7d2b\u8272\u6c14\u6ce1\u5c06\u968f\u4f60\u800c\u884c",
                    10, 70, 20);
                p.sendMessage("\u00a76\u2605 \u6210\u5c31\u89e3\u9501\uff1a\u88ab\u63a7\u5236\u7684\u7b28\u670d\u4e3b\uff01"
                    + "\u00a75 \u5468\u56f4\u5c06\u5192\u51fa\u7d2b\u8272\u6c14\u6ce1\uff5e");
            }
        }
        audit.log(actor, "puppetize", uuid, "became puppet (op-stripped), originalRank=" + id.getOriginalRank());
    }

    /**
     * 解除架空，还原为普通身份并恢复原始 rank。
     * 与 puppetize 成对使用，保证 rank 可预期（D7）。
     */
    public void restoreFromPuppet(UUID uuid, UUID actor) {
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        if (!id.isPuppetOwner()) return;
        int restored = id.hasOriginalRank() ? id.getOriginalRank() : 0;
        id.setOwnerState(OwnerState.NORMAL);
        id.setOriginalRank(-1);
        id.setRank(restored);
        repo.savePlayer(uuid);
        repo.flushNow();
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) { pm.stripOp(p); pm.applyRank(p, restored); plugin.getDisplayUtil().refresh(p); }
        audit.log(actor, "unpuppetize", uuid, "restored to rank " + restored);
    }

    /**
     * 任期巡检。
     *
     * R3 修复：之前只遍历在线玩家，离线服主的任期到期不会被撤销，
     * 直到他上线才处理。现在遍历全部已知身份（含离线）。
     */
    public void checkAllTerms() {
        Collection<PlayerIdentity> all = plugin.getRepository().getAllIdentities();
        for (PlayerIdentity id : all) {
            if (id.getNoticeEnd() > 0 && id.isNoticeFinished()) {
                finishPublicNotice(id.getUuid());
                continue;
            }
            if (id.isEffectiveOwner()) {
                warnTermExpiry(id);
                if (id.isTermExpired()) {
                    handleOwnerExpire(id);
                }
            }
        }
    }

    /**
     * v5.2.0：任期到期前提醒。
     * owner.expiry-warning-ms 控制提前多久开始提醒（默认 10 分钟，0 = 关闭）。
     * 同一任期每 5 分钟最多提醒一次；重新授予服主后重置。
     */
    private void warnTermExpiry(PlayerIdentity id) {
        long termEnd = id.getTermEnd();
        if (termEnd <= 0) return;                                    // 永久服主
        long warningMs = plugin.getConfig().getLong("owner.expiry-warning-ms", 600000L);
        if (warningMs <= 0) return;
        long now = System.currentTimeMillis();
        long remaining = termEnd - now;
        if (remaining > warningMs || remaining <= 0) return;
        Long last = lastExpiryWarn.get(id.getUuid());
        if (last != null && now - last < 300000L) return;
        lastExpiryWarn.put(id.getUuid(), now);
        Player p = Bukkit.getPlayer(id.getUuid());
        if (p == null) return;
        p.sendMessage("\u00a7e\u23f3 \u4f60\u7684\u670d\u4e3b\u4efb\u671f\u8fd8\u5269 " + CooldownManager.human(remaining)
            + "\uff0c\u5230\u671f\u540e\u5c06\u6309 owner.expire-action \u5904\u7406\u3002");
        p.sendTitle("\u00a7e\u670d\u4e3b\u4efb\u671f\u5c06\u5c3d", "\u00a77\u5269\u4f59 " + CooldownManager.human(remaining), 10, 60, 10);
        plugin.getNotifier().console("\u4efb\u671f\u63d0\u9192: " + Bukkit.getOfflinePlayer(id.getUuid()).getName()
            + " \u5269\u4f59 " + CooldownManager.human(remaining));
    }

    /**
     * 服主任期到期的处置。
     * 支持三种策略（owner.expire-action）：
     * - demote   降级为 rank3 管理员保留管理权（默认，最安全）
     * - handover 移交给在线的最高 rank 玩家，无人可接时退化为 demote
     * - reset    完全撤销，变回 rank0
     */
    private void handleOwnerExpire(PlayerIdentity id) {
        UUID uuid = id.getUuid();
        String action = plugin.getConfig().getString("owner.expire-action", "demote").toLowerCase();
        Player p = Bukkit.getPlayer(uuid);

        if ("handover".equals(action)) {
            Player heir = findHeir(uuid);
            if (heir != null) {
                revokeOwner(uuid, null);
                setRank(uuid, 3, null);
                grantOwner(heir.getUniqueId(), null, false);
                plugin.getNotifier().console("\u670d\u4e3b\u4efb\u671f\u5230\u671f\uff0c\u81ea\u52a8\u79fb\u4ea4\uff1a"
                    + Bukkit.getOfflinePlayer(uuid).getName() + " -> " + heir.getName());
                if (p != null) {
                    p.sendMessage("\u00a7e\u4f60\u7684\u670d\u4e3b\u4efb\u671f\u5df2\u5230\u671f\uff0c\u5df2\u79fb\u4ea4\u7ed9 " + heir.getName()
                        + "\uff0c\u4f60\u4fdd\u7559 rank 3\u3002");
                }
                heir.sendMessage("\u00a76\u2605 \u670d\u4e3b\u4efb\u671f\u5230\u671f\uff0c\u4f60\u88ab\u81ea\u52a8\u79fb\u4ea4\u4e3a\u65b0\u670d\u4e3b\uff01");
                plugin.getDisplayUtil().refresh(heir);
                if (p != null) plugin.getDisplayUtil().refresh(p);
                return;
            }
            // 无人可接，退化为 demote
        }

        if ("reset".equals(action)) {
            revokeOwner(uuid, null);
            if (p != null) p.sendMessage("\u00a7c\u4f60\u7684\u670d\u4e3b\u4efb\u671f\u5df2\u5230\u671f\uff0c\u6743\u9650\u5df2\u5168\u90e8\u5265\u593a\u3002");
            plugin.getNotifier().console("\u670d\u4e3b\u4efb\u671f\u5230\u671f\uff08reset\uff09: " + Bukkit.getOfflinePlayer(uuid).getName());
        } else {
            // demote（默认）：撤销服主身份但保留 rank3 管理员权限
            revokeOwner(uuid, null);
            setRank(uuid, 3, null);
            if (p != null) p.sendMessage("\u00a7e\u4f60\u7684\u670d\u4e3b\u4efb\u671f\u5df2\u5230\u671f\uff0c\u5df2\u964d\u4e3a rank 3 \u7ba1\u7406\u5458\uff08\u4fdd\u7559\u7ba1\u7406\u6743\uff09\u3002");
            plugin.getNotifier().console("\u670d\u4e3b\u4efb\u671f\u5230\u671f\uff08demote\uff09: " + Bukkit.getOfflinePlayer(uuid).getName() + " -> rank 3");
        }
        if (p != null) plugin.getDisplayUtil().refresh(p);
    }

    /** 找继承人：在线、非自己、非笨服主、rank 最高者 */
    private Player findHeir(UUID exclude) {
        Player best = null;
        int bestRank = -1;
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.getUniqueId().equals(exclude)) continue;
            PlayerIdentity id = plugin.getIdentityService().resolve(pl.getUniqueId());
            if (id.isPuppetOwner()) continue;
            if (id.getRank() > bestRank) { bestRank = id.getRank(); best = pl; }
        }
        return bestRank >= 0 ? best : null;
    }

    /**
     * 启动公示期：把截止时刻记录在 PlayerIdentity 上，
     * 由 checkAllTerms() 在到期后调用 finishPublicNotice() 真正授予 rank 1。
     * 修复前这里立刻 setRank(1)，3 天公示期形同虚设。
     */
    public void startPublicNotice(Player player, boolean permanent) {
        long noticeMs = plugin.getCooldownManager().getPublicNotice();
        PlayerIdentity id = plugin.getIdentityService().resolve(player.getUniqueId());
        id.setNoticeEnd(System.currentTimeMillis() + noticeMs);
        id.setNoticePermanent(permanent);
        repo.savePlayer(player.getUniqueId());
        repo.flushNow();   // 公示期开始/永久标记必须立即持久化（B3）
        player.sendMessage("\u00a7e\u5f39\u52be\u901a\u8fc7\uff01\u516c\u793a\u671f\u5f00\u59cb\uff0c\u5171 "
            + CooldownManager.human(noticeMs) + "\uff0c\u5230\u671f\u540e\u6210\u4e3a\u7ba1\u7406\u5458(rank 1)\u3002");
        plugin.getNotifier().announce("\u00a7e\u3010\u516c\u793a\u3011" + player.getName()
            + " \u5f39\u52be\u6210\u529f\uff0c\u516c\u793a\u671f " + CooldownManager.human(noticeMs)
            + "\uff0c\u5230\u671f\u540e\u4e0a\u4f4d\u7ba1\u7406\u5458(rank 1)\u3002");
    }

    /** 公示期结束：正式授予 rank 1。permanent=false 时按 adminDuration 设置任期。 */
    public void finishPublicNotice(UUID uuid) {
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        id.setNoticeEnd(0);
        setRank(uuid, 1, null);

        // impeachmentCount 在"弹劾真正成功（公示结束上位）"时递增，
        // 供 /kkopsdd（条件接管）判定使用。
        id.incrementImpeachment();

        if (!id.isNoticePermanent()) {
            id.setTermEnd(System.currentTimeMillis() + plugin.getCooldownManager().getAdminDuration());
        }
        repo.savePlayer(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            p.sendMessage("\u00a7a\u516c\u793a\u671f\u7ed3\u675f\uff0c\u4f60\u5df2\u6210\u4e3a\u7ba1\u7406\u5458(rank 1)\uff01");
            p.sendMessage("\u00a77\u5f39\u52be\u6210\u529f\u6b21\u6570\uff1a" + id.getImpeachmentCount()
                + " / " + plugin.getConfig().getInt("takeover.conditional.min_impeachments", 10)
                + " \uff08\u96c6\u6ee1\u53ef\u7528 /kkopsdd \u6761\u4ef6\u63a5\u7ba1\uff09");
        }
        plugin.getNotifier().announce("\u00a7a\u3010\u516c\u793a\u3011"
            + Bukkit.getOfflinePlayer(uuid).getName() + " \u5df2\u4e0a\u4f4d\u7ba1\u7406\u5458(rank 1)\u3002"
            + " \u5f39\u52be\u8ba1\u6570 " + id.getImpeachmentCount());
    }

    /**
     * D1 修复：弹劾结果的统一处理入口。
     *
     * 传统"弹劾"= 把现任服主拉下台；而 KKOP 原实现是"发起人自己上位"，
     * 两者语义不同。这里用配置区分：
     *
     *   impeach.mode:
     *     self_promote  发起人自己上位（原行为，默认）
     *     dethrone      把现任服主拉下台
     *
     *   impeach.dethrone-action（mode=dethrone 时生效）:
     *     demote  现任降为 rank3 管理员（默认）
     *     revoke  现任完全撤销为普通玩家
     *     puppet  现任被架空为笨服主
     *
     *   impeach.promote-requester:
     *     true    发起人进入公示期并最终成为 rank1（默认）
     *     false   发起人不上位（纯拉下台）
     */
    public void applyImpeachResult(Player requester, boolean permanent) {
        String mode = plugin.getConfig().getString("impeach.mode", "self_promote").toLowerCase();
        boolean promote = plugin.getConfig().getBoolean("impeach.promote-requester", true);

        if ("dethrone".equals(mode)) {
            Player owner = findOnlineOwner();
            if (owner == null) {
                plugin.getNotifier().console("\u5f39\u52c3\uff1a\u5f53\u524d\u65e0\u5728\u7ebf\u6709\u6548\u670d\u4e3b\uff0c\u65e0\u6cd5\u6267\u884c\u62c9\u4e0b\u53f0\u3002");
                requester.sendMessage("\u00a7c\u5f53\u524d\u6ca1\u6709\u5728\u7ebf\u7684\u6709\u6548\u670d\u4e3b\uff0c\u65e0\u6cd5\u5c06\u5176\u62c9\u4e0b\u53f0\u3002");
            } else if (owner.getUniqueId().equals(requester.getUniqueId())) {
                requester.sendMessage("\u00a7c\u4f60\u5c31\u662f\u73b0\u4efb\u670d\u4e3b\uff0c\u65e0\u6cd5\u5f39\u52be\u81ea\u5df1\u3002");
            } else {
                dethrone(owner);
                plugin.getNotifier().console("\u5f39\u52c3\uff08dethrone\uff09\uff1a\u73b0\u4efb\u670d\u4e3b "
                    + owner.getName() + " \u88ab\u62c9\u4e0b\u53f0\uff0c\u53d1\u8d77\u4eba " + requester.getName());
            }
        }

        if (promote) {
            startPublicNotice(requester, permanent);
        } else {
            requester.sendMessage("\u00a7a\u5f39\u52be\u5df2\u751f\u6548\uff08\u672c\u670d\u914d\u7f6e\u4e3a\u53d1\u8d77\u4eba\u4e0d\u4e0a\u4f4d\uff09\u3002");
        }
    }

    /** 把现任服主拉下台（D1 配套） */
    private void dethrone(Player owner) {
        String action = plugin.getConfig().getString("impeach.dethrone-action", "demote").toLowerCase();
        UUID uuid = owner.getUniqueId();
        switch (action) {
            case "revoke":
                revokeOwner(uuid, null);
                setRank(uuid, 0, null);
                owner.sendMessage("\u00a7c\u4f60\u5df2\u88ab\u5f39\u52be\uff0c\u670d\u4e3b\u8eab\u4efd\u4e0e\u6743\u9650\u5747\u88ab\u5265\u593a\u3002");
                break;
            case "puppet":
                puppetize(uuid, null);
                owner.sendMessage("\u00a75\u4f60\u5df2\u88ab\u5f39\u52be\u5e76\u67b6\u7a7a\uff0c\u6210\u4e3a\u7b28\u670d\u4e3b\u55b5\u3002");
                break;
            case "demote":
            default:
                revokeOwner(uuid, null);
                setRank(uuid, 3, null);
                owner.sendMessage("\u00a7e\u4f60\u5df2\u88ab\u5f39\u52be\uff0c\u964d\u4e3a rank 3 \u7ba1\u7406\u5458\u3002");
                break;
        }
        plugin.getDisplayUtil().refresh(owner);
    }

    /** 找当前在线的有效服主 */
    private Player findOnlineOwner() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.getIdentityService().resolve(p.getUniqueId()).isEffectiveOwner()) return p;
        }
        return null;
    }
}

package com.kkop.listener;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.UUID;

/**
 * 玩家事件监听：
 * - onJoin：任期检查 + 权限刷新 + Tab 列表标签（主线程，Bukkit 事件天然同步）
 * - onChat：聊天事件（异步）。规则：只读 + setMessage 在异步线程做；
 *          任何 Player 状态变更 / sendTitle 都切回主线程。
 *
 * B1 修复要点（调戏"喵～"永远不生效）：
 * AsyncPlayerChatEvent 的 format 支持占位符 %1$s(显示名) / %2$s(消息)。
 * 旧代码先 setFormat 把 event.getMessage() 的旧值拼进格式串，
 * 之后再 setMessage 追加"喵～"就完全无效 —— 因为格式串里的消息已经定死。
 * 正确做法：先 setMessage 算出最终消息，再 setFormat 用 %2$s 占位符，
 * 由 Bukkit 把最终消息代入。
 */
public class PlayerListener implements Listener {

    private final KkopPlugin plugin;

    public PlayerListener(KkopPlugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PlayerIdentity id = plugin.getIdentityService().resolve(p.getUniqueId());

        // 任期检查
        if (id.isEffectiveOwner() && id.isTermExpired()) {
            plugin.getRoleService().revokeOwner(p.getUniqueId(), null);
            p.sendMessage(ChatColor.RED + "\u23f0 \u4f60\u7684\u670d\u4e3b\u4efb\u671f\u5df2\u5230\u671f\uff0c\u5df2\u964d\u7ea7\u3002");
            return;
        }

        // 权限刷新（单向：KKOP 决定 OP）
        // 要点：OP 权限的优先级高于任何 PermissionAttachment，
        // 所以"降级/架空"必须同步 setOp(false)，否则玩家仍保有 OP 的全部能力。
        if (id.isEffectiveOwner()) {
            plugin.getPermissionManager().applyOwner(p);
            p.setOp(true);
        } else if (id.isPuppetOwner()) {
            // 笨服主：rank3 的全部权限，但掐掉 OP 节点并强制去 OP，
            // 杜绝 "/op 自己" 把服主权抢回去。
            plugin.getPermissionManager().applyPuppet(p);
        } else {
            plugin.getPermissionManager().stripOp(p);
            plugin.getPermissionManager().applyRank(p, id.getRank());
        }

        // 兜底：非有效服主一律不得持有 OP（防止被其他插件或外部途径重新加上）
        // v5.1.0 修订：该兜底受 security.force-strip-op-on-join 配置控制（默认开启），
        // 修复此前该配置项是死配置的问题。
        if (!id.isEffectiveOwner() && plugin.getConfig().getBoolean("security.force-strip-op-on-join", true)) {
            plugin.getPermissionManager().enforceNoOp(p, id.isPuppetOwner() ? "\u7b28\u670d\u4e3b" : "rank " + id.getRank());
        }

        updateTabList(p, id);

        // v5.0.2：OP 但不是 KKOP 有效服主时给出指引，避免"命令都用不了却不知为什么"
        if (p.isOp() && !id.isEffectiveOwner() && !plugin.getAuthorizationService().hasAnyEffectiveOwner()) {
            p.sendMessage(ChatColor.RED + "\u26a0 \u670d\u52a1\u5668\u5c1a\u672a\u8bbe\u7f6e KKOP \u6709\u6548\u670d\u4e3b\uff01");
            p.sendMessage(ChatColor.YELLOW + "  \u8bf7\u5728\u540e\u53f0\u6267\u884c: " + ChatColor.AQUA + "kklctpop " + p.getName());
            p.sendMessage(ChatColor.GRAY + "  \u6388\u6743\u540e\u91cd\u65b0\u4e0a\u7ebf\u5373\u53ef\u4f7f\u7528\u5168\u90e8\u7ba1\u7406\u547d\u4ee4\u3002");
        }

        // B2 修复：把新上线的合格玩家补进所有进行中的投票资格表，
        // 避免"重启后资格表为空 + 上线的人永远进不去"导致投票系统假死。
        plugin.getVoteService().refreshEligibilityFor(p);

        // v5.2.0：弹劾投票通过时发起人离线，结果在此补发（状态已持久化，重启不丢失）
        for (com.kkop.domain.VoteSession s : plugin.getRepository().getAllVoteSessions()) {
            if (s.getRequester().equals(p.getUniqueId())
                    && s.getType() == com.kkop.domain.VoteType.IMPEACH
                    && s.getStatus() == com.kkop.domain.VoteStatus.PASSED
                    && !s.isOutcomeApplied()) {
                plugin.getNotifier().console("\u8865\u53d1\u79bb\u7ebf\u5f39\u52be\u7ed3\u679c: " + p.getName());
                plugin.getRoleService().applyImpeachResult(p, s.isPermanent());
                s.setOutcomeApplied(true);
                plugin.getRepository().saveVotes();
            }
        }
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player p = event.getPlayer();
        UUID uuid = p.getUniqueId();
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);

        // ==== 1) 先算出"最终消息内容"并 setMessage ====
        String message = event.getMessage();

        boolean meow = plugin.getTeaseManager().isBeingTeased(uuid);
        // 喵～阶段与傲娇阶段互斥，先判喵～
        String tsundere = meow ? null : plugin.getTeaseManager().peekTsundereTail(uuid);

        if (meow) {
            message = message + " \u55b5\uff5e";
        } else if (tsundere != null) {
            message = message + " " + tsundere;
        }
        event.setMessage(message);

        // ==== 2) 再 setFormat，且必须用 %2$s 占位符 ====
        //     这样 Bukkit 才会把上面 setMessage 后的最终值代入，
        //     若像旧代码那样直接拼 event.getMessage()，追加的"喵～"会被丢弃。
        String tag = buildChatTag(id);
        if (tag != null) {
            event.setFormat(tag + ChatColor.WHITE + " " + "%1$s" + ChatColor.RESET + ": " + "%2$s");
        }
        // tag 为 null 时不设置 format，保持 Bukkit 默认 "<%1$s> %2$s"，
        // 默认格式同样使用 %2$s，所以追加内容依然生效。

        // ==== 3) 状态消费切回主线程（Player 状态变更必须主线程）====
        if (meow) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                plugin.getTeaseManager().consumeTeaseChat(uuid);
            });
            return;
        }

        if (tsundere != null) {
            // 先捕获服主 UUID（只读，异步安全），避免竞态
            UUID ownerUuid = plugin.getTeaseManager().getTeaseOwner(uuid);

            plugin.getServer().getScheduler().runTask(plugin, () -> {
                // 消费傲娇词（幂等：重复调用返回 null）
                plugin.getTeaseManager().consumeTsundereTail(uuid);

                if (ownerUuid != null) {
                    Player owner = Bukkit.getPlayer(ownerUuid);
                    if (owner != null && owner.isOnline()) {
                        // 成就弹窗（必须主线程，Player 方法非线程安全）
                        owner.sendTitle(
                            "\u00a76\u2605 \u6210\u5c31\u89e3\u9501 \u2605",
                            "\u00a7d\u771f\u662f\u7b28\u7b28\u54d2\uff01", 10, 60, 20);
                        owner.sendMessage("\u00a76\u2605 \u6210\u5c31\u89e3\u9501\uff1a\u771f\u662f\u7b28\u7b28\u54d2\uff01");
                    }
                    // 清除映射，避免内存泄漏
                    plugin.getTeaseManager().clearTeaseOwner(uuid);
                }
            });
        }
    }

    /** 标签构造统一委托给 DisplayUtil，避免两处逻辑不一致 */
    private String buildChatTag(PlayerIdentity id) {
        return plugin.getDisplayUtil().buildTag(id);
    }

    private void updateTabList(Player p, PlayerIdentity id) {
        plugin.getDisplayUtil().refresh(p);
    }
}

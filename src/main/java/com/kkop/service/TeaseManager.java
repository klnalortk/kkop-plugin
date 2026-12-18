package com.kkop.service;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 调戏笨服主管理器。
 *
 * 线程安全说明：
 * - AsyncPlayerChatEvent 是异步事件，所以所有"读 + setMessage"在异步线程做，
 *   所有"修改 Player 状态 / sendTitle"通过 BukkitScheduler 切回主线程。
 * - teaseChatRemaining / pendingTsundere 用 ConcurrentHashMap，且递减用 compute 原子操作，
 *   避免异步聊天时 --r 后再 put 导致的丢更新。
 */
public class TeaseManager {

    private final KkopPlugin plugin;

    /** 25 级 = amplifier 24（Minecraft 显示等级 = amplifier + 1） */
    private static final int TEASE_AMPLIFIER = 24;
    private static final int TEASE_DURATION_TICKS = 600; // 30 秒

    /** 笨服主 → 剩余"喵～"对话次数 */
    private final Map<UUID, Integer> teaseChatRemaining = new ConcurrentHashMap<>();
    /** 笨服主 → 是否等待傲娇收尾 */
    private final Map<UUID, Boolean> pendingTsundere = new ConcurrentHashMap<>();
    /** 笨服主 → 发起调戏的服主 UUID（用于成就通知） */
    private final Map<UUID, UUID> teaseOwner = new ConcurrentHashMap<>();

    private static final String[] TSUNDERE_PHRASES = {
        "\uff08\u8eaf\u9a28\u5730\u8e6c\u4e86\u5634\uff09",
        "\uff08\u8eaf\u9a28\u5730\u8f6c\u8fc7\u5934\u53bb\uff09",
        "\uff28\u8eaf\u9a28\u5730\u8e22\u4e86\u8e22\u5730\uff09",
        "\uff08\u53cd\u6b63\u2026\u2026\u53cd\u6b63\u4e0d\u662f\u6211\u60f3\u55b5\u7684\uff09",
        "\uff08\u601c\u2026\u601c\u2026\u8c01\u8ba9\u4f60\u8c03\u620f\u6211\u7684\uff09",
        "\uff28\u8fd9\u2026\u8fd9\u53ea\u662f\u4e0d\u5c0f\u5fc3\uff01\uff09",
        "\uff08\u8eaf\u9a28\u5730\u811a\u8eaf\u8eaf\u5730\u753b\u5706\u5706\uff09",
        "\uff28\u2026\u2026\u53c8\u4e0d\u662f\u732b\uff0c\u600e\u4e48\u53ef\u80fd\u55b5\uff5e\uff09"
    };

    public TeaseManager(KkopPlugin plugin) { this.plugin = plugin; }

    /**
     * 对笨服主使用调戏。
     * 仅有效服主可调用；目标必须是笨服主且在线。
     */
    public boolean tease(Player owner, UUID targetUuid) {
        PlayerIdentity targetId = plugin.getIdentityService().resolve(targetUuid);
        if (!targetId.isPuppetOwner()) {
            owner.sendMessage("\u00a7c\u76ee\u6807\u4e0d\u662f\u7b28\u670d\u4e3b\uff0c\u65e0\u6cd5\u8c03\u620f\uff01");
            return false;
        }

        Player target = plugin.getServer().getPlayer(targetUuid);
        if (target == null) {
            owner.sendMessage("\u00a7c\u76ee\u6807\u4e0d\u5728\u7ebf\uff01"); return false;
        }

        // 防止重复触发：已在调戏中（喵～阶段 或 傲娇等待阶段）则拒绝
        if (teaseChatRemaining.containsKey(targetUuid) || pendingTsundere.containsKey(targetUuid)) {
            owner.sendMessage("\u00a7c\u73a9\u5bb6\u6b63\u5904\u4e8e\u8c03\u620f\u72b6\u6001\uff0c\u8bf7\u7a0d\u540e\u518d\u8bd5\u3002");
            return false;
        }

        // 记录状态（必须在主逻辑同步完成，避免竞态）
        teaseChatRemaining.put(targetUuid, 3);
        teaseOwner.put(targetUuid, owner.getUniqueId());

        // 25 级虚弱 + 25 级挖掘疲劳（攻击削减 + 行动削减），时长 30 秒
        target.addPotionEffect(new PotionEffect(
            PotionEffectType.WEAKNESS, TEASE_DURATION_TICKS, TEASE_AMPLIFIER, false, true, true));
        target.addPotionEffect(new PotionEffect(
            PotionEffectType.SLOW_DIGGING, TEASE_DURATION_TICKS, TEASE_AMPLIFIER, false, true, true));

        // 粉色爱心粒子（粒子/World 操作必须主线程，此处调度）
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (target.isValid()) {
                target.getWorld().spawnParticle(
                    Particle.HEART, target.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.1);
            }
        });

        target.sendMessage("\u00a75\u2728 \u88ab\u8c03\u620f\u4e86\uff01\u5f53\u524d\u72b6\u6001\uff1a\u653b\u51fb\u524a\u51cf + \u884c\u52a8\u524a\u51cf\uff0825\u7ea7\uff0c30\u79d2\uff09");
        owner.sendMessage("\u00a7a\u5df2\u5bf9 " + target.getName() + " \u4f7f\u7528\u8c03\u620f\uff0c3\u6761\u5bf9\u8bdd\u5185\u5c06\u672b\u5c3e\u6dfb\u52a0\u55b5\uff5e");

        // 30 秒后：清除 buff + 标记傲娇等待
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (target.isValid()) {
                target.removePotionEffect(PotionEffectType.WEAKNESS);
                target.removePotionEffect(PotionEffectType.SLOW_DIGGING);
            }
            teaseChatRemaining.remove(targetUuid);   // 先清喵～计数
            pendingTsundere.put(targetUuid, true);     // 再标记傲娇等待
        }, TEASE_DURATION_TICKS);

        return true;
    }

    /* ========== 供聊天事件调用（注意线程模型，见类注释） ========== */

    /** 是否正在"喵～"阶段 */
    public boolean isBeingTeased(UUID uuid) {
        return teaseChatRemaining.getOrDefault(uuid, 0) > 0;
    }

    /**
     * 原子递减一条"喵～"计数。
     * 返回 true 表示本次确实消费了一条；返回 false 表示当前没有可消费的计数。
     * 用 compute 保证多线程下不会丢更新。
     */
    public boolean consumeTeaseChat(UUID uuid) {
        final java.util.concurrent.atomic.AtomicBoolean consumed =
            new java.util.concurrent.atomic.AtomicBoolean(false);
        teaseChatRemaining.compute(uuid, (k, v) -> {
            if (v == null || v <= 0) return null;       // 无计数 → 移除
            consumed.set(true);
            return (v - 1) <= 0 ? null : (v - 1);       // 减到 0 或以下 → 移除
        });
        return consumed.get();
    }

    /** 预览傲娇词（只读，不改状态），供异步事件判断 */
    public String peekTsundereTail(UUID uuid) {
        return pendingTsundere.getOrDefault(uuid, false) ? randomPhrase() : null;
    }

    /** 消费傲娇词（主线程调用） */
    public String consumeTsundereTail(UUID uuid) {
        if (!pendingTsundere.getOrDefault(uuid, false)) return null;
        pendingTsundere.remove(uuid);
        return randomPhrase();
    }

    public UUID getTeaseOwner(UUID targetUuid) { return teaseOwner.get(targetUuid); }
    public void clearTeaseOwner(UUID targetUuid) { teaseOwner.remove(targetUuid); }

    private String randomPhrase() {
        return TSUNDERE_PHRASES[ThreadLocalRandom.current().nextInt(TSUNDERE_PHRASES.length)];
    }
}

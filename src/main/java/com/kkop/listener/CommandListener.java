package com.kkop.listener;

import com.kkop.KkopPlugin;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 高危指令拦截器。
 *
 * 设计要点：
 * - PlayerCommandPreprocessEvent 只对玩家触发，控制台/命令方块/服务端调度不受限（天然放行）。
 * - 黑名单（authorization.dangerous-commands）中的指令，仅"有效服主"可放行，其余一律拦截并告警。
 * - 笨服主（puppetOwnerState）虽 rank 3，但不是"有效服主"，会被拦截。
 * - 覆盖 minecraft:/bukkit:/vanilla: 等命名空间前缀。
 *
 * P1 修复：之前放行条件是 `isOwnerOrAbove() || hasPermission("kkop.manage")`。
 * 而 plugin.yml 中 kkop.manage 的 default 是 op，于是任何 ops.json 里的普通 OP
 * 都能执行 /stop /op /ban 搞破坏，却用不了 KKOP 自己的管理命令（内部判据是 isOwnerOrAbove）。
 * 现在两边统一为 isOwnerOrAbove，并把 kkop.* 的 default 改为 false。
 *
 * D5 修复：disabled-native 之前在代码中从未被读取，是彻底的死配置。
 * 现在生效，格式为"原版命令: 替代命令"的映射。
 */
public class CommandListener implements Listener {

    private final KkopPlugin plugin;

    public CommandListener(KkopPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String raw = event.getMessage();
        if (raw == null || raw.isEmpty() || raw.charAt(0) != '/') return;

        // 提取指令名（去掉 "/" 与参数），处理命名空间前缀
        String noSlash = raw.substring(1).trim().split(" ")[0].toLowerCase(Locale.ROOT);
        String cmd = noSlash;
        if (cmd.contains(":")) {
            String[] ns = cmd.split(":", 3);
            if (ns.length >= 2) cmd = ns[1]; // 取 "minecraft:op" -> "op"
        }
        if (cmd.isEmpty()) return;
        final String cmdName = cmd; // lambda 捕获要求 effectively final

        /* ========== D5：disabled-native 生效 ========== */
        Map<String, String> disabledNative = readDisabledNative();
        if (disabledNative.containsKey(cmdName)) {
            String alt = disabledNative.get(cmdName);
            event.setCancelled(true);
            player.sendMessage("\u00a7c\u274c \u539f\u7248\u6307\u4ee4 /" + cmdName + " \u5df2\u88ab KKOP \u7981\u7528\u3002"
                + (alt == null || alt.isEmpty() ? "" : "\u00a77\u8bf7\u6539\u7528: \u00a7f/" + alt));
            plugin.getNotifier().consoleWarn("\u539f\u7248\u6307\u4ee4\u62e6\u622a: " + player.getName() + " -> " + raw);
            return;
        }

        /* ========== 安全兜底：OP 类指令 ========== */
        // 任何 op/deop/kkopop，非"有效服主"一律拦截。
        // 这是 puppet-denied 之外的最后一道防线（防止配置漏配）。
        // v5.0.2 防死锁：若服务器上还没有任何有效服主，则不对 OP 放行做拦截，
        // 否则会出现"谁都不是服主 → 谁都用不了 /op → 永远授权不了"的死循环。
        boolean noOwnerYet = !plugin.getAuthorizationService().hasAnyEffectiveOwner();
        boolean selfRescue = noOwnerYet && player.isOp();

        if (plugin.getConfig().getBoolean("security.block-op-commands", true)
                && plugin.getPermissionManager().isOpCommand(cmdName)
                && !plugin.getAuthorizationService().isOwnerOrAbove(player)
                && !selfRescue) {
            event.setCancelled(true);
            player.sendMessage("\u00a7c\u274c \u4f60\u65e0\u6743\u4f7f\u7528 OP \u76f8\u5173\u6307\u4ee4\uff01");
            plugin.getNotifier().alertStaff("\u00a7c[\u5b89\u5168\u62e6\u622a] " + player.getName()
                + " \u5c1d\u8bd5\u6267\u884c OP \u6307\u4ee4 " + raw + " \u5df2\u88ab\u62d2\u7edd");
            return;
        }

        List<String> dangerous = plugin.getConfig().getStringList("authorization.dangerous-commands");
        if (dangerous == null || dangerous.isEmpty()) return;

        boolean isDangerous = dangerous.stream().anyMatch(d -> d.equalsIgnoreCase(cmdName));
        if (!isDangerous) return;

        // 笨服主（傀儡）：即使 rank 3 也禁止执行 puppet-denied 中的指令
        if (plugin.getAuthorizationService().isPuppetOwner(player)) {
            List<String> puppetDenied = plugin.getConfig().getStringList("authorization.puppet-denied");
            if (puppetDenied != null && puppetDenied.stream().anyMatch(d -> d.equalsIgnoreCase(cmdName))) {
                event.setCancelled(true);
                player.sendMessage("\u00a7c\u274c \u4f60\u73b0\u5728\u662f\u7b28\u670d\u4e3b\uff0c\u65e0\u6743\u6267\u884c\u8be5\u6307\u4ee4\uff01");
                plugin.getLogger().warning("[\u7b28\u670d\u4e3b\u62e6\u622a] " + player.getName() + " \u5c1d\u8bd5\u6267\u884c " + raw);
                return;
            }
        }

        // P1：放行条件统一为"有效服主"（不再看 kkop.manage 权限节点，
        // 避免普通 OP 因 default:op 获得破坏性指令的执行权）
        if (plugin.getAuthorizationService().isOwnerOrAbove(player)) {
            plugin.getNotifier().console("\u9ad8\u5371\u6307\u4ee4: " + player.getName() + " \u6267\u884c\u4e86 " + raw);
            return;
        }

        // ============ 关键修复：rank 分级授权 ============
        // 修复前：dangerous-commands 对所有"非有效服主"一刀切拦截，
        // 而黑名单里恰好包含 tp/teleport/time/weather/kill/effect/enchant/... ，
        // 也就是 rank1/rank2/rank3 的全部差异化能力 ——
        // 结果三档表现完全一致（全被拦），分级形同虚设。
        //
        // 现在：若该玩家的 rank 节点里显式授权了这条命令，则放行。
        // 这样 rank1 能用 tp、rank2 能用 time/weather/kill、rank3 全放行，
        // 三档差异立刻体现。
        com.kkop.domain.PlayerIdentity identity =
            plugin.getIdentityService().resolve(player.getUniqueId());
        if (plugin.getPermissionManager().hasPermission(identity.getRank(), cmdName)) {
            plugin.getNotifier().console("\u5206\u7ea7\u6388\u6743\u653e\u884c: rank" + identity.getRank()
                + " " + player.getName() + " \u6267\u884c\u4e86 " + raw);
            return;
        }

        // 拦截
        event.setCancelled(true);
        player.sendMessage("\u00a7c\u274c \u8be5\u6307\u4ee4\u4ec5\u9650\u670d\u4e3b\u6216\u63a7\u5236\u53f0\u6267\u884c\uff01");
        plugin.getLogger().warning(String.format(
            "[\u9ad8\u5371\u6307\u4ee4\u62e6\u622a] %s \u5c1d\u8bd5\u6267\u884c %s \u88ab\u62d2\u7edd", player.getName(), raw));

        // 告警：只发给有效服主 + 后台日志，不再全服可见
        plugin.getNotifier().alertStaff(String.format(
            "\u00a7c[\u544a\u8b66] %s \u5c1d\u8bd5\u6267\u884c\u9ad8\u5371\u6307\u4ee4 %s \u88ab\u62d2\u7edd",
            player.getName(), raw));
    }

    /**
     * 读取 disabled-native。
     * 兼容两种写法：
     *   映射式（推荐）：disabled-native: { op: kkopop }
     *   列表式（旧）：  disabled-native: [ op, deop ]
     * 列表式没有替代命令，仅做禁用提示。
     */
    private Map<String, String> readDisabledNative() {
        Map<String, String> map = new HashMap<>();
        Object node = plugin.getConfig().get("disabled-native");
        if (node instanceof ConfigurationSection) {
            ConfigurationSection sec = (ConfigurationSection) node;
            for (String key : sec.getKeys(false)) {
                Object val = sec.get(key);
                String alt = (val == null) ? "" : String.valueOf(val);
                if ("true".equalsIgnoreCase(alt) || "false".equalsIgnoreCase(alt)) alt = "";
                map.put(key.toLowerCase(Locale.ROOT), alt);
            }
        } else if (node instanceof List) {
            for (Object o : (List<?>) node) {
                map.put(String.valueOf(o).toLowerCase(Locale.ROOT), "");
            }
        }
        return map;
    }
}

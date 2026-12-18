package com.kkop.permission;

import com.kkop.KkopPlugin;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PermissionManager {
    private final KkopPlugin plugin;

    /**
     * 傀儡服主（笨服主）必须被剥夺的 OP 相关节点。
     *
     * rank3 的配置是 "bukkit.command.*"，会连带放行 /op 与 /deop，
     * 导致笨服主能一句 /op 自己就把服主权限抢回去 —— 架空形同虚设。
     *
     * 这里用"显式 false"覆盖通配符：Bukkit 的权限解析中，
     * 具体节点的设置优先于通配节点，所以 false 能压住 "*" 的 true。
     */
    private static final String[] OP_NODES = {
        "bukkit.command.op",
        "bukkit.command.deop",
        "minecraft.command.op",
        "minecraft.command.deop",
        "bukkit.command.op.give",
        "bukkit.command.op.take",
        "kkop.manage",
        "kkop.server",
        "kkop.puppet"
    };

    public PermissionManager(KkopPlugin plugin) { this.plugin = plugin; }

    public void applyRank(Player player, int rank) {
        clearAttachment(player);
        PermissionAttachment attachment = player.addAttachment(plugin);
        List<String> nodes = plugin.getConfig().getStringList("permissions.rank" + rank + ".nodes");
        for (String node : nodes) {
            if (node == null) continue;
            attachment.setPermission(node, true);
            // Arclight 混合端兼容：原版命令可能按 minecraft.command.* 判定，
            // 这里把 bukkit.command.X 同步挂到 minecraft.command.X，反之亦然。
            String twin = twinNode(node);
            if (twin != null) attachment.setPermission(twin, true);
        }
        player.recalculatePermissions();
    }

    /** 生成对应的另一个命名空间节点；非命令节点或已是通配符则返回 null */
    private static String twinNode(String node) {
        String n = node.trim();
        if (n.startsWith("bukkit.command.")) {
            return "minecraft.command." + n.substring("bukkit.command.".length());
        }
        if (n.startsWith("minecraft.command.")) {
            return "bukkit.command." + n.substring("minecraft.command.".length());
        }
        return null;
    }

    /**
     * 授予傀儡服主权限：rank3 的全部能力，但显式掐掉 OP 相关节点。
     * 同时强制 setOp(false)，杜绝"架空后一句 /op 自己夺权"。
     */
    public void applyPuppet(Player player) {
        clearAttachment(player);
        PermissionAttachment attachment = player.addAttachment(plugin);
        List<String> nodes = plugin.getConfig().getStringList("permissions.rank3.nodes");
        for (String node : nodes) {
            attachment.setPermission(node, true);
        }
        for (String denied : OP_NODES) {
            attachment.setPermission(denied, false);
        }
        stripOp(player);
    }

    public void applyOwner(Player player) {
        clearAttachment(player);
        PermissionAttachment attachment = player.addAttachment(plugin);
        attachment.setPermission("bukkit.command.*", true);
        attachment.setPermission("kkop.*", true);
        // P1：kkop.* 的 default 已改为 false，这里必须显式授予，
        // 否则服主会因为拿不到 kkop.manage 而被本插件自己的命令拒绝。
        attachment.setPermission("kkop.manage", true);
        attachment.setPermission("kkop.server", true);
        attachment.setPermission("kkop.puppet", true);
        player.recalculatePermissions();
    }

    /**
     * 彻底剥夺 OP 及其带来的全部权限。
     *
     * 注意：PermissionAttachment 无法覆盖 OP 权限 —— Bukkit 中 isOp()==true 的
     * 玩家默认拥有所有权限，且优先级高于任何 attachment。
     * 所以"废掉 op 给予的权限"必须先 setOp(false)，再 recalculatePermissions()。
     *
     * 只改 rank 而不同步 setOp(false)，玩家表面上降级了、实则仍拥有 OP 的全部权限，
     * 这正是 /deop 看起来没效果的原因。
     */
    public void stripOp(Player player) {
        if (player == null) return;
        if (player.isOp()) {
            player.setOp(false);
            plugin.getLogger().info("[KKOP] 已强制移除 " + player.getName() + " 的 OP(同步更新 ops.json)");
        }
        player.recalculatePermissions();
    }

    /**
     * 强制收敛权限：非有效服主一律不得持有 OP。
     * 用于登录时兜底，防止被其他插件/外部途径重新加上 OP。
     */
    public void enforceNoOp(Player player, String reason) {
        if (player == null) return;
        if (player.isOp()) {
            stripOp(player);
            plugin.getLogger().warning("[KKOP] 检测到 " + player.getName()
                + " 持有 OP 但身份为[" + reason + "]，已强制移除。");
        }
    }

    /**
     * 判断某 rank 是否具备执行某条命令的权限。
     *
     * 修复前有两个致命问题：
     * 1) 末尾 "|| nodes.contains(\"kkop.use\")" —— kkop.use 在每一档都有，
     *    导致本方法对任何 rank、任何命令都返回 true，分级完全失效。
     * 2) 只认 bukkit.command.* 前缀 —— Arclight 混合端下原版命令
     *    可能按 minecraft.command.* 判定，导致明明配了却过不了。
     */
    public boolean hasPermission(int rank, String command) {
        if (command == null || command.isEmpty()) return false;
        List<String> nodes = plugin.getConfig().getStringList("permissions.rank" + rank + ".nodes");
        if (nodes == null || nodes.isEmpty()) return false;
        String c = command.toLowerCase(Locale.ROOT);
        for (String n : nodes) {
            if (n == null) continue;
            String node = n.toLowerCase(Locale.ROOT).trim();
            // 通配符
            if (node.equals("*") || node.equals("bukkit.command.*")
                    || node.equals("minecraft.command.*")) return true;
            // 具体节点（同时兼容两种命名空间前缀）
            if (node.equals("bukkit.command." + c)) return true;
            if (node.equals("minecraft.command." + c)) return true;
        }
        return false;
    }

    /** 取某 rank 配置里显式列出的、非通配符的命令名集合（供 /kkop perm 展示） */
    public List<String> listAllowedCommands(int rank) {
        List<String> nodes = plugin.getConfig().getStringList("permissions.rank" + rank + ".nodes");
        List<String> out = new ArrayList<>();
        if (nodes == null) return out;
        for (String n : nodes) {
            if (n == null) continue;
            String node = n.trim();
            if (node.equals("*") || node.equals("bukkit.command.*")
                    || node.equals("minecraft.command.*")) {
                out.add("*（全部 Bukkit 命令）");
                continue;
            }
            for (String prefix : new String[]{"bukkit.command.", "minecraft.command."}) {
                if (node.startsWith(prefix)) {
                    String cmd = node.substring(prefix.length());
                    if (!out.contains(cmd)) out.add(cmd);
                }
            }
        }
        return out;
    }

    /**
     * 判断某条指令是否在"OP 相关"范围内（用于拦截器二次兜底）。
     * 覆盖原版 op/deop 以及本插件的 kkopop。
     */
    public boolean isOpCommand(String cmd) {
        if (cmd == null || cmd.isEmpty()) return false;
        String c = cmd.toLowerCase();
        return c.equals("op") || c.equals("deop") || c.equals("kkopop");
    }

    private void clearAttachment(Player player) {
        for (PermissionAttachment attachment : player.getEffectivePermissions().stream()
            .filter(info -> info.getAttachment() != null && info.getAttachment().getPlugin() == plugin)
            .map(info -> info.getAttachment()).toList()) {
            attachment.remove();
        }
    }
}

package com.kkop.util;

import com.kkop.KkopPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * 统一消息出口。
 *
 * 设计目的：
 * 服主的权力变更、弹劾公示、接管成功等消息属于"管理后台事件"，
 * 全服广播会打扰普通玩家，也容易被用来刷屏挑事。
 *
 * 因此这里把消息分成三类：
 * - console()  只写服务端日志（后台可见，玩家完全看不到）
 * - tell()     只发给指定玩家
 * - announce() 受配置控制：开启时全服广播，关闭时只进后台日志
 *
 * 配置项 general.broadcast.enabled 默认 false（只进后台）。
 */
public class Notifier {

    private final KkopPlugin plugin;

    public Notifier(KkopPlugin plugin) { this.plugin = plugin; }

    /** 只写服务端后台日志。去掉颜色码，避免日志里出现 §x 噪声。 */
    public void console(String message) {
        plugin.getLogger().info("[KKOP] " + strip(message));
    }

    /** 只写后台日志（warning 级别） */
    public void consoleWarn(String message) {
        plugin.getLogger().warning("[KKOP] " + strip(message));
    }

    /** 只发给指定玩家 */
    public void tell(Player player, String message) {
        if (player != null && player.isOnline()) {
            player.sendMessage(message);
        }
    }

    /**
     * 全服公告 —— 受配置控制。
     * general.broadcast.enabled = true  → 广播给所有人，同时写日志
     * general.broadcast.enabled = false → 只写后台日志（默认）
     */
    public void announce(String message) {
        String plain = strip(message);
        plugin.getLogger().info("[KKOP] " + plain);
        if (isBroadcastEnabled()) {
            Bukkit.broadcastMessage(message);
        }
    }

    /**
     * 安全告警：发给所有有效服主 + 后台。
     * 不发给普通玩家，避免"谁被拦截了"变成公开信息。
     */
    public void alertStaff(String message) {
        plugin.getLogger().warning("[KKOP] " + strip(message));
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.getAuthorizationService().isOwnerOrAbove(p)) {
                p.sendMessage(message);
            }
        }
    }

    /** 给指定玩家发消息，同时写后台日志 */
    public void tellAndLog(Player player, String message) {
        tell(player, message);
        if (player != null) {
            plugin.getLogger().info("[KKOP] -> " + player.getName() + " : " + strip(message));
        }
    }

    private boolean isBroadcastEnabled() {
        return plugin.getConfig().getBoolean("general.broadcast.enabled", false);
    }

    /**
     * 去掉 § 颜色码，让后台日志干净可读。
     * 自己实现而不依赖 ChatColor.stripColor，避免不同 Bukkit 实现间签名差异。
     */
    private static String strip(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00a7' || c == '&') {
                // 跳过颜色码本身及其后一位（颜色/格式字符）
                if (i + 1 < s.length()) i++;
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }
}

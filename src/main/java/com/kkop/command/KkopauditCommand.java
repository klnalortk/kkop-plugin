package com.kkop.command;

import com.kkop.KkopPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * 审计日志查询。
 * 用法：
 *   /kkopaudit           查看最近 20 条
 *   /kkopaudit <n>       查看最近 n 条
 *   /kkopaudit find <kw> 按关键字过滤
 *   /kkopaudit rotate    手动轮转
 */
public class KkopauditCommand implements CommandExecutor {

    private final KkopPlugin plugin;

    public KkopauditCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        // CommandSender 没有 isOp()，控制台天然放行；玩家需 kkop.manage
        if (sender instanceof org.bukkit.entity.Player
                && !sender.hasPermission("kkop.manage")) {
            sender.sendMessage(ChatColor.RED + "\u6743\u9650\u4e0d\u8db3\uff01"); return true;
        }

        if (args.length >= 1 && args[0].equalsIgnoreCase("rotate")) {
            boolean ok = plugin.getAuditService().rotate();
            sender.sendMessage(ok ? ChatColor.GREEN + "\u5ba1\u8ba1\u65e5\u5fd7\u5df2\u8f6e\u8f6c\u3002"
                                  : ChatColor.YELLOW + "\u65e5\u5fd7\u4e3a\u7a7a\uff0c\u65e0\u9700\u8f6e\u8f6c\u3002");
            return true;
        }

        List<String> lines;
        if (args.length >= 2 && args[0].equalsIgnoreCase("find")) {
            lines = plugin.getAuditService().search(args[1], 20);
            if (lines.isEmpty()) { sender.sendMessage(ChatColor.YELLOW + "\u672a\u627e\u5230\u5305\u542b \"" + args[1] + "\" \u7684\u8bb0\u5f55\u3002"); return true; }
            sender.sendMessage(ChatColor.YELLOW + "\u2501\u2501 \u641c\u7d22 \"" + args[1] + "\" \u2501\u2501");
        } else {
            int n = 20;
            if (args.length >= 1) {
                try { n = Integer.parseInt(args[0]); } catch (NumberFormatException ignored) { }
            }
            n = Math.min(Math.max(n, 1), 200);
            lines = plugin.getAuditService().tail(n);
            if (lines.isEmpty()) { sender.sendMessage(ChatColor.YELLOW + "\u5ba1\u8ba1\u65e5\u5fd7\u4e3a\u7a7a\u3002"); return true; }
            sender.sendMessage(ChatColor.YELLOW + "\u2501\u2501 \u6700\u8fd1 " + lines.size() + " \u6761 \u2501\u2501");
        }

        for (String l : lines) {
            sender.sendMessage(ChatColor.GRAY + l);
        }
        long kb = plugin.getAuditService().sizeBytes() / 1024;
        sender.sendMessage(ChatColor.DARK_GRAY + "\u5f53\u524d\u65e5\u5fd7\u5927\u5c0f: " + kb + " KB");
        return true;
    }
}

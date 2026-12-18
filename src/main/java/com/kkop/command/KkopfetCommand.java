package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.VoteSession;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KkopfetCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KkopfetCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player p = (Player) sender;

        if (args.length == 0) { p.sendMessage(ChatColor.YELLOW + "\u7528\u6cd5: /kkopfet <\u9a8c\u8bc1\u7801> | confirm | cancel"); return true; }
        String action = args[0].toLowerCase();

        if (action.equals("cancel")) { plugin.getTakeoverService().cancel(p.getUniqueId()); p.sendMessage(ChatColor.GRAY + "\u5df2\u53d6\u6d88\u63a5\u7ba1\u64cd\u4f5c\u3002"); return true; }

        if (action.equals("confirm")) {
            if (!plugin.getTakeoverService().isVerified(p.getUniqueId())) { p.sendMessage(ChatColor.RED + "\u8bf7\u5148\u9a8c\u8bc1\u9a8c\u8bc1\u7801\uff01"); return true; }
            if (plugin.getTakeoverService().confirmTakeover(p.getUniqueId())) {
                plugin.getRoleService().grantOwner(p.getUniqueId(), null, true);
                p.sendMessage(ChatColor.GREEN + "\u606d\u559c\uff01\u63a5\u7ba1\u6210\u529f\uff01\u4f60\u5df2\u6210\u4e3a\u670d\u4e3b\uff01");
                plugin.getNotifier().announce(ChatColor.YELLOW + "\u73a9\u73b9 " + p.getName() + " \u5df2\u6210\u4e3a\u670d\u52a1\u5668\u4e3b\u4eba\uff01");
            } else {
                p.sendMessage(ChatColor.RED + "\u786e\u8ba4\u7a97\u53e3\u5df2\u8d85\u65f6\uff0c\u8bf7\u91cd\u65b0\u7533\u8bf7\u3002");
            }
            return true;
        }

        if (plugin.getTakeoverService().verifyCode(p.getUniqueId(), action)) {
            p.sendMessage(ChatColor.GREEN + "\u2713 \u9a8c\u8bc1\u7801\u6b63\u786e\uff01");
            p.sendMessage(ChatColor.YELLOW + "\u8f93\u5165 " + ChatColor.WHITE + "/kkopfet confirm" + ChatColor.YELLOW + " \u786e\u8ba4\u63a5\u7ba1");
            p.sendMessage(ChatColor.YELLOW + "\u8f93\u5165 " + ChatColor.WHITE + "/kkopfet cancel" + ChatColor.YELLOW + " \u53d6\u6d88");
        } else {
            p.sendMessage(ChatColor.RED + "\u2717 \u9a8c\u8bc1\u7801\u9519\u8bef\u6216\u5df2\u8fc7\u671f\uff01\u8bf7\u91cd\u65b0 /kkop cc \u7533\u8bf7");
        }
        return true;
    }
}

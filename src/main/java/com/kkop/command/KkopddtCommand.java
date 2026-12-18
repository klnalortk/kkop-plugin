package com.kkop.command;

import com.kkop.KkopPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KkopddtCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KkopddtCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player p = (Player) sender;
        if (!plugin.getAuthorizationService().canManage(sender)) {
            p.sendMessage(plugin.getAuthorizationService().denyReason(p)); return true; }
        if (args.length != 2) { p.sendMessage(ChatColor.RED + "\u7528\u6cd5: /kkopddt <\u73a9\u5bb6> <1|2|3>"); return true; }
        Player target = org.bukkit.Bukkit.getPlayer(args[0]);
        if (target == null) { p.sendMessage(ChatColor.RED + "\u73a9\u5bb6\u4e0d\u5728\u7ebf\u3002"); return true; }
        int rank; try { rank = Integer.parseInt(args[1]); } catch (NumberFormatException e) { p.sendMessage(ChatColor.RED + "\u53c2\u6570\u5fc5\u987b\u662f 1/2/3\u3002"); return true; }
        if (rank < 1 || rank > 3) { p.sendMessage(ChatColor.RED + "\u53c2\u6570\u5fc5\u987b\u662f 1/2/3\u3002"); return true; }
        plugin.getRoleService().setRank(target.getUniqueId(), rank, p.getUniqueId());
        p.sendMessage(ChatColor.GREEN + "\u5df2\u7ed9\u4e88 " + target.getName() + " rank " + rank);
        target.sendMessage(ChatColor.YELLOW + "\u4f60\u7684\u6743\u9650\u5df2\u88ab\u63d0\u5347\u81f3 rank " + rank);
        return true;
    }
}

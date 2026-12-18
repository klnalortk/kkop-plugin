package com.kkop.command;

import com.kkop.KkopPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KktbfCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KktbfCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player p = (Player) sender;
        if (!plugin.getAuthorizationService().canManage(sender)) {
            p.sendMessage(plugin.getAuthorizationService().denyReason(p)); return true; }

        // 无参数：查看自己的标签
        if (args.length == 0) { showTag(p, p); return true; }
        // 单参数且是 "list"：查看所有在线玩家的标签
        if (args.length == 1 && args[0].equalsIgnoreCase("list")) { listTags(p); return true; }
        if (args.length < 2) {
            p.sendMessage(ChatColor.RED + "\u7528\u6cd5: /kkTBF <\u73a9\u5bb6> <\u6807\u7b7e> | /kkTBF <\u73a9\u5bb6> remove | /kkTBF list | /kkTBF");
            return true;
        }

        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) { p.sendMessage(ChatColor.RED + "\u73a9\u5bb6\u4e0d\u5728\u7ebf\u3002"); return true; }

        if (args[1].equalsIgnoreCase("remove")) {
            plugin.getIdentityService().resolve(target.getUniqueId()).setCustomTag(null);
            plugin.getRepository().savePlayer(target.getUniqueId());
            // 修复：改完标签后必须立即刷新 Tab 列表与聊天前缀，
            // 否则只有重新进服才会生效。
            plugin.getDisplayUtil().refresh(target);
            p.sendMessage(ChatColor.GREEN + "\u5df2\u79fb\u9664 " + target.getName() + " \u7684\u6807\u7b7e\u3002");
            target.sendMessage(ChatColor.YELLOW + "\u4f60\u7684\u6807\u7b7e\u5df2\u88ab\u79fb\u9664\u3002");
            return true;
        }

        StringBuilder tag = new StringBuilder(args[1]);
        for (int i = 2; i < args.length; i++) tag.append(" ").append(args[i]);
        String tagStr = tag.toString();
        if (tagStr.length() > 32) {
            p.sendMessage(ChatColor.RED + "\u6807\u7b7e\u8fc7\u957f\uff08\u6700\u591a 32 \u5b57\u7b26\uff09\u3002");
            return true;
        }
        plugin.getIdentityService().resolve(target.getUniqueId()).setCustomTag(tagStr);
        plugin.getRepository().savePlayer(target.getUniqueId());
        plugin.getDisplayUtil().refresh(target);
        p.sendMessage(ChatColor.GREEN + "\u5df2\u7ed9 " + target.getName() + " \u8bbe\u7f6e\u6807\u7b7e: "
            + ChatColor.LIGHT_PURPLE + "[" + tagStr + "]");
        target.sendMessage(ChatColor.LIGHT_PURPLE + "\u4f60\u7684\u6807\u7b7e\u5df2\u66f4\u65b0\u4e3a: [" + tagStr + "]");
        return true;
    }

    private void showTag(Player viewer, Player target) {
        String tag = plugin.getIdentityService().resolve(target.getUniqueId()).getCustomTag();
        if (tag == null || tag.isEmpty()) {
            viewer.sendMessage(ChatColor.YELLOW + target.getName() + " \u5f53\u524d\u6ca1\u6709\u81ea\u5b9a\u4e49\u6807\u7b7e\u3002");
        } else {
            viewer.sendMessage(ChatColor.YELLOW + target.getName() + " \u7684\u6807\u7b7e: "
                + ChatColor.LIGHT_PURPLE + "[" + tag + "]");
        }
    }

    private void listTags(Player viewer) {
        viewer.sendMessage(ChatColor.YELLOW + "\u2501\u2501 \u5728\u7ebf\u73a9\u5bb6\u6807\u7b7e \u2501\u2501");
        boolean any = false;
        for (Player pl : Bukkit.getOnlinePlayers()) {
            String tag = plugin.getIdentityService().resolve(pl.getUniqueId()).getCustomTag();
            if (tag != null && !tag.isEmpty()) {
                viewer.sendMessage(ChatColor.AQUA + "  " + pl.getName() + " : "
                    + ChatColor.LIGHT_PURPLE + "[" + tag + "]");
                any = true;
            }
        }
        if (!any) viewer.sendMessage(ChatColor.GRAY + "  \u6682\u65e0\u5df2\u8bbe\u7f6e\u6807\u7b7e\u7684\u73a9\u5bb6\u3002");
    }
}

package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KkopsddCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KkopsddCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player p = (Player) sender;
        PlayerIdentity id = plugin.getIdentityService().resolve(p.getUniqueId());

        if (id.isEffectiveOwner()) { p.sendMessage(ChatColor.YELLOW + "\u4f60\u5df2\u662f\u670d\u4e3b\u3002"); return true; }
        // 修复：阈值原来硬编码 10，与 config 的 min_impeachments 不同步
        int min = plugin.getConfig().getInt("takeover.conditional.min_impeachments", 10);
        if (id.getImpeachmentCount() >= min) {
            plugin.getRoleService().grantOwner(p.getUniqueId(), p.getUniqueId(), true);
            p.sendMessage(ChatColor.GREEN + "\u606d\u559c\uff01\u6761\u4ef6\u63a5\u7ba1\u6210\u529f\uff01\u4f60\u5df2\u6210\u4e3a\u670d\u4e3b\uff08\u6c38\u4e45\uff09\uff01");
            plugin.getNotifier().announce(ChatColor.YELLOW + "\u73a9\u73b9 " + p.getName() + " \u901a\u8fc7\u6761\u4ef6\u63a5\u7ba1\u6210\u4e3a\u670d\u4e3b\uff01");
            return true;
        }
        p.sendMessage(ChatColor.RED + "\u6761\u4ef6\u4e0d\u6ee1\u8db3\uff1a\u9700\u6210\u529f\u5f39\u52c3\u6ee1 " + min + " \u6b21\uff08\u5f53\u524d " + id.getImpeachmentCount() + "/" + min + "\uff09");
        p.sendMessage(ChatColor.GRAY + "\u63d0\u793a\uff1a\u5f39\u52c3\u6210\u529f\u6307\u7684\u662f\u201c\u516c\u793a\u671f\u7ed3\u675f\u5b9e\u9645\u4e0a\u4f4d\u201d\uff0c\u4e0d\u662f\u53d1\u8d77\u6295\u7968\u3002");
        return true;
    }
}

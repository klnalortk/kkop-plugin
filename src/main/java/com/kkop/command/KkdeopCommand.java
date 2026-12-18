package com.kkop.command;

import com.kkop.KkopPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KkdeopCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KkdeopCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof Player) { sender.sendMessage(ChatColor.RED + "\u6b64\u6307\u4ee4\u4ec5\u9650\u670d\u52a1\u7aef\u3002"); return true; }
        if (args.length != 1) { sender.sendMessage("\u7528\u6cd5: /kkdeop <\u73a9\u5bb6>"); return true; }
        // v5.1.0：支持离线目标（原先只认在线，人一离线就没法剥夺）
        org.bukkit.OfflinePlayer off = com.kkop.util.PlayerLookup.resolve(args[0]);
        if (off == null) { sender.sendMessage(ChatColor.RED + "\u67e5\u65e0\u6b64\u4eba: " + args[0]); return true; }
        java.util.UUID uuid = off.getUniqueId();
        String name = com.kkop.util.PlayerLookup.displayName(off);
        plugin.getRoleService().revokeOwner(uuid, null);
        plugin.getRoleService().setRank(uuid, 0, null);
        // 显式剥离 OP：OP 权限优先于 PermissionAttachment，
        // 不去 OP 的话 rank 归零也仍保有全部 OP 能力。
        Player online = org.bukkit.Bukkit.getPlayer(uuid);
        if (online != null) plugin.getPermissionManager().stripOp(online);
        plugin.getRepository().flushNow();
        sender.sendMessage("[Kkop] \u5df2\u5265\u593a " + name + " \u7684\u6240\u6709\u6743\u9650\uff01"
            + (online == null ? ChatColor.GRAY + "（\u79bb\u7ebf\uff0c\u4e0a\u7ebf\u540e\u751f\u6548）" : ""));
        if (online != null) online.sendMessage(ChatColor.RED + "\u4f60\u7684\u6240\u6709\u6743\u9650\u5df2\u88ab\u670d\u52a1\u7aef\u5265\u593a\u3002");
        return true;
    }
}

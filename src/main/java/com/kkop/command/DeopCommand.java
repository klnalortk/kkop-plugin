package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class DeopCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public DeopCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u6b64\u6307\u4ee4\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player player = (Player) sender;
        if (!plugin.getAuthorizationService().canManage(sender)) {
            player.sendMessage(plugin.getAuthorizationService().denyReason(player)); return true;
        }
        if (args.length != 2) { player.sendMessage(ChatColor.RED + "\u7528\u6cd5: /deop <\u73a9\u5bb6> <1|2|3|0>"); return true; }
        Player target = org.bukkit.Bukkit.getPlayer(args[0]);
        if (target == null) { player.sendMessage(ChatColor.RED + "\u73a9\u5bb6\u4e0d\u5728\u7ebf\u3002"); return true; }
        int levels;
        try { levels = Integer.parseInt(args[1]); } catch (NumberFormatException e) { player.sendMessage(ChatColor.RED + "\u53c2\u6570\u5fc5\u987b\u662f 1/2/3/0\u3002"); return true; }
        if (levels < 0 || levels > 3) { player.sendMessage(ChatColor.RED + "\u53c2\u6570\u5fc5\u987b\u662f 1/2/3/0\u3002"); return true; }
        PlayerIdentity id = plugin.getIdentityService().resolve(target.getUniqueId());
        if (id.isEffectiveOwner()) { player.sendMessage(ChatColor.RED + "\u76ee\u6807\u662f\u670d\u4e3b\uff0c\u4e0d\u53ef /deop\u3002\u8bf7\u7528 /kkdeop\u3002"); return true; }
        int current = id.getRank();
        if (current == 0 && levels == 0 && !target.isOp()) { player.sendMessage(ChatColor.YELLOW + "\u5df2\u662f\u666e\u901a\u73a9\u5bb6\u3002"); return true; }
        int newRank = Math.max(0, current - levels);

        plugin.getRoleService().setRank(target.getUniqueId(), newRank, player.getUniqueId());

        // 关键修复：OP 权限的优先级高于任何 PermissionAttachment。
        // 只改 rank 而不同步 setOp(false)，玩家表面上降级了、实际仍能执行所有 OP 指令，
        // 这就是"/deop 没效果"的根因。这里显式剥离 OP 并刷新权限。
        plugin.getPermissionManager().stripOp(target);

        player.sendMessage(ChatColor.GREEN + "\u5df2\u5c06 " + target.getName() + " \u4ece rank " + current
            + " \u964d\u7ea7\u5230 rank " + newRank + "\uff08\u5df2\u540c\u6b65\u5265\u593a OP\uff09");
        target.sendMessage(ChatColor.YELLOW + "\u4f60\u7684\u6743\u9650\u5df2\u88ab\u964d\u7ea7\uff0cOP \u5df2\u88ab\u5265\u593a\u3002");
        plugin.getNotifier().console("\u964d\u6743\uff1a" + target.getName() + " rank " + current
            + " -> " + newRank + "\uff0c\u64cd\u4f5c\u8005 " + player.getName());
        return true;
    }
}

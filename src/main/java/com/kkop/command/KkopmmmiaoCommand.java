package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import java.util.UUID;

public class KkopmmmiaoCommand implements CommandExecutor {
    private final KkopPlugin plugin;
    public KkopmmmiaoCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof Player) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u670d\u52a1\u7aef\u3002"); return true; }
        if (args.length != 1) { sender.sendMessage("\u7528\u6cd5: /kkopmmmiao <\u73a9\u5bb6>"); return true; }
        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) { sender.sendMessage("\u73a9\u5bb6\u4e0d\u5728\u7ebf\uff01"); return true; }
        UUID uuid = target.getUniqueId();
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        if (!id.isOwner()) { sender.sendMessage("\u8be5\u73a9\u5bb6\u4e0d\u662f\u670d\u4e3b\u3002"); return true; }
        if (id.getOwnerState() == com.kkop.domain.OwnerState.NORMAL) {
            plugin.getRoleService().puppetize(uuid, null);
            plugin.getNotifier().announce(ChatColor.LIGHT_PURPLE + "\u53ef\u7231\u7684\u670d\u4e3b\u5927\u4eba\u88ab\u67b6\u7a7a\u4e86\u55b5\uff0c\u771f\u662f\u7b28\u7b28\u7684\u5462~");
            target.sendMessage(ChatColor.RED + "\u4f60\u88ab\u67b6\u7a7a\u4e86\uff01\u4f60\u73b0\u5728\u662f " + ChatColor.LIGHT_PURPLE + "\u88ab\u63a7\u5236\u4f4f\u7684\u7b28\u670d\u4e3b\u55b5");
            sender.sendMessage("[Kkop] \u5df2\u5c06 " + target.getName() + " \u5207\u6362\u4e3a\u7b28\u670d\u4e3b\u3002");
        } else {
            plugin.getRoleService().grantOwner(uuid, null, true);
            sender.sendMessage("[Kkop] \u5df2\u6062\u590d " + target.getName() + " \u4e3a\u6b63\u5e38\u670d\u4e3b\u3002");
        }
        return true;
    }
}

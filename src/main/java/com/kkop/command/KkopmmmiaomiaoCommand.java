package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.List;

public class KkopmmmiaomiaoCommand implements CommandExecutor {
    private final KkopPlugin plugin;
    public KkopmmmiaomiaoCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player p = (Player) sender;
        FileConfiguration config = plugin.getConfig();
        // D6：改为列表判定（puppet.allowed-players），兼容旧单值 puppet.allowed_player
        boolean allowed = false;
        List<?> raw = config.getList("puppet.allowed-players");
        if (raw != null) {
            for (Object o : raw) {
                if (o != null && String.valueOf(o).equalsIgnoreCase(p.getName())) { allowed = true; break; }
            }
        }
        if (!allowed) {
            String legacy = config.getString("puppet.allowed_player", "");
            if (legacy != null && !legacy.isEmpty() && p.getName().equalsIgnoreCase(legacy)) allowed = true;
        }
        if (!allowed) {
            p.sendMessage(ChatColor.RED + "\u4f60\u6ca1\u6709\u6743\u9650\u4f7f\u7528\u6b64\u6307\u4ee4\uff01\u8bf7\u8ba9\u670d\u52a1\u7aef\u6267\u884c /kkopmme add " + p.getName());
            return true;
        }
        if (args.length != 1) { p.sendMessage(ChatColor.RED + "\u7528\u6cd5: /kkopmmmiaomiao <\u73a9\u5bb6>"); return true; }
        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) { p.sendMessage(ChatColor.RED + "\u73a9\u5bb6\u4e0d\u5728\u7ebf\uff01"); return true; }
        PlayerIdentity id = plugin.getIdentityService().resolve(target.getUniqueId());
        if (!id.isOwner()) { p.sendMessage(ChatColor.RED + "\u76ee\u6807\u4e0d\u662f\u670d\u4e3b\uff0c\u65e0\u6cd5\u67b6\u7a7a\uff01"); return true; }
        plugin.getRoleService().puppetize(target.getUniqueId(), p.getUniqueId());
        plugin.getNotifier().announce(ChatColor.LIGHT_PURPLE + "\u53ef\u7231\u7684\u670d\u4e3b\u5927\u4eba\u88ab\u67b6\u7a7a\u4e86\u55b5\uff0c\u771f\u662f\u7b28\u7b28\u7684\u5462~");
        target.sendTitle(ChatColor.RED + "\u4f60\u88ab\u67b6\u7a7a\u4e86\uff01", ChatColor.LIGHT_PURPLE + "\u88ab\u63a7\u5236\u4f4f\u7684\u7b28\u670d\u4e3b\u55b5", 10, 100, 20);
        p.sendMessage(ChatColor.GREEN + "\u5df2\u6210\u529f\u67b6\u7a7a " + target.getName() + "\uff01");
        return true;
    }
}

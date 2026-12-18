package com.kkop.command;

import com.kkop.KkopPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KklctpopCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KklctpopCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof Player) { sender.sendMessage(ChatColor.RED + "\u6b64\u6307\u4ee4\u4ec5\u9650\u670d\u52a1\u7aef\u3002"); return true; }
        if (args.length != 1) { sender.sendMessage("\u7528\u6cd5: /kklctpop <\u73a9\u5bb6>"); return true; }
        // 修复：之前只认在线玩家，而"首次设置服主"往往发生在玩家还没进服时，
        // 结果只能是"先让他上线再执行"，很别扭。现在支持离线玩家。
        org.bukkit.OfflinePlayer off = org.bukkit.Bukkit.getOfflinePlayer(args[0]);
        if (off.getName() == null) { sender.sendMessage("\u672a\u77e5\u73a9\u5bb6: " + args[0]); return true; }

        // 已有有效服主时给出提示（避免手滑把服主给了第二个人）
        boolean hadOwner = false;
        for (Player pl : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (plugin.getIdentityService().resolve(pl.getUniqueId()).isEffectiveOwner()) { hadOwner = true; break; }
        }
        if (hadOwner) {
            sender.sendMessage("[Kkop] \u8b66\u544a\uff1a\u5f53\u524d\u5df2\u6709\u6709\u6548\u670d\u4e3b\uff0c\u6b64\u64cd\u4f5c\u5c06\u4f7f\u670d\u52a1\u5668\u51fa\u73b0\u591a\u4e2a\u670d\u4e3b\u3002");
        }

        plugin.getRoleService().grantOwner(off.getUniqueId(), null, true);
        sender.sendMessage("[Kkop] \u5df2\u7ed9\u4e88 " + off.getName() + " \u670d\u4e3b\u6743\u9650\uff08\u6c38\u4e45\uff09\uff01");
        Player online = org.bukkit.Bukkit.getPlayer(off.getUniqueId());
        if (online != null) {
            online.sendMessage(ChatColor.GREEN + "\u606d\u559c\uff01\u4f60\u88ab\u670d\u52a1\u7aef\u6388\u4e88\u4e86\u670d\u4e3b\u6743\u9650\uff01");
        } else {
            sender.sendMessage("[Kkop] \u8be5\u73a9\u5bb6\u5f53\u524d\u79bb\u7ebf\uff0c\u4e0a\u7ebf\u540e\u81ea\u52a8\u751f\u6548\u3002");
        }
        return true;
    }
}

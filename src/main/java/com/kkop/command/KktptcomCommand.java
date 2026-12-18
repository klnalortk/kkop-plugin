package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.VoteType;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KktptcomCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KktptcomCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player p = (Player) sender;
        if (args.length != 1) { p.sendMessage(ChatColor.RED + "\u7528\u6cd5: /kktptcom <mm|cc>"); return true; }
        if (args[0].equalsIgnoreCase("mm")) {
            // v5.1.0 修订：补齐与 /kkop g 一致的防刷屏检查（冷却 + 重复发起拦截）。
            // 修复前 /kktptcom mm 可以绕过 cooldown.takeover_ms 无限发起接管投票。
            com.kkop.domain.PlayerIdentity id = plugin.getIdentityService().resolve(p.getUniqueId());
            long cooldown = plugin.getCooldownManager().getTakeoverCooldown();
            long last = id.getLastVoteAtMs();
            if (last > 0 && cooldown > 0 && System.currentTimeMillis() - last < cooldown) {
                p.sendMessage(ChatColor.RED + "\u63a5\u7ba1\u6295\u7968\u5df2\u5728\u51b7\u5374\u4e2d\uff0c\u8bf7\u7b49\u5f85 "
                    + com.kkop.service.CooldownManager.human(cooldown - (System.currentTimeMillis() - last)) + "\u3002");
                return true;
            }
            if (plugin.getVoteService().getActiveVoteByRequester(p.getUniqueId()) != null) {
                p.sendMessage(ChatColor.RED + "\u4f60\u5df2\u6709\u4e00\u4e2a\u8fdb\u884c\u4e2d\u7684\u6295\u7968\uff01");
                return true;
            }
            plugin.getVoteService().createVote(p.getUniqueId(), VoteType.TAKEOVER, false, plugin.getConfig().getLong("vote.timeout_ms", 300000L));
            id.setLastVoteAtMs(System.currentTimeMillis());
            plugin.getRepository().savePlayer(p.getUniqueId());
            p.sendMessage(ChatColor.GREEN + "\u6295\u7968\u63a5\u7ba1\u5df2\u53d1\u8d77\uff01\u9700 \u226570% \u540c\u610f\u3002");
            for (Player pl : org.bukkit.Bukkit.getOnlinePlayers()) {
                if (!pl.equals(p)) pl.sendMessage(ChatColor.YELLOW + p.getName() + " \u53d1\u8d77\u4e86\u63a5\u7ba1\u6295\u7968\uff0c\u7528 /kkopvote yes/no \u6295\u7968");
            }
            return true;
        }
        if (args[0].equalsIgnoreCase("cc")) {
            // v5.1.0：复用插件持有的 KkopCommand 实例，不再临时 new
            return plugin.getKkopCommand().onCommand(sender, cmd, label, new String[]{"cc"});
        }
        p.sendMessage(ChatColor.RED + "\u672a\u77e5\u53c2\u6570\uff0c\u7528\u6cd5: /kktptcom <mm|cc>");
        return true;
    }
}

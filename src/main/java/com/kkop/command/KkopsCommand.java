package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.VoteSession;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Collection;

public class KkopsCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KkopsCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player p = (Player) sender;
        if (!plugin.getAuthorizationService().canManage(sender)) {
            p.sendMessage(plugin.getAuthorizationService().denyReason(p)); return true; }

        if (args.length == 0) {
            Collection<VoteSession> active = plugin.getVoteService().getAllActiveVotes();
            if (active.isEmpty()) { p.sendMessage(ChatColor.YELLOW + "\u5f53\u524d\u65e0\u6d3b\u8dc3\u5f39\u52be\u8bf7\u6c42\u3002"); return true; }
            p.sendMessage(ChatColor.YELLOW + "\u2501\u2501 \u5f39\u52be\u8bf7\u6c42\u5217\u8868 \u2501\u2501");
            for (VoteSession s : active) {
                p.sendMessage(ChatColor.AQUA + "  " + s.getId().substring(0,8) + " | " + org.bukkit.Bukkit.getOfflinePlayer(s.getRequester()).getName() + " | " + s.getType());
            }
            return true;
        }
        if (args.length != 2) { p.sendMessage(ChatColor.RED + "\u7528\u6cd5: /kkops <\u53d1\u8d77\u8005\u540d> <0|1>"); return true; }
        Player target = org.bukkit.Bukkit.getPlayer(args[0]);
        if (target == null) { p.sendMessage(ChatColor.RED + "\u53d1\u8d77\u8005\u4e0d\u5728\u7ebf\u3002"); return true; }
        VoteSession s = plugin.getVoteService().getActiveVoteByRequester(target.getUniqueId());
        if (s == null) { p.sendMessage(ChatColor.RED + "\u8be5\u73a9\u5bb6\u65e0\u6d3b\u8dc3\u5f39\u52c3\u3002"); return true; }
        int decision; try { decision = Integer.parseInt(args[1]); } catch (NumberFormatException e) { p.sendMessage(ChatColor.RED + "\u53c2\u6570\u5fc5\u987b\u662f 0 \u6216 1\u3002"); return true; }
        if (decision == 1) {
            plugin.getVoteService().finalizeVote(s.getId(), com.kkop.domain.VoteStatus.PASSED);
            // 修复：弹劾的语义是「成为管理员 rank1」，不是「成为服主」；
            //       服主变更只应由接管（验证码 / 投票接管）触发。
            // D1：弹劾结果统一由 RoleService 处理（支持 impeach.mode 两种语义）
            plugin.getRoleService().applyImpeachResult(target, s.isPermanent());
            p.sendMessage(ChatColor.GREEN + "\u5df2\u786e\u8ba4 " + target.getName()
                + " \u7684\u5f39\u52c3\uff0c\u8fdb\u5165\u516c\u793a\u671f\uff0c\u5230\u671f\u540e\u6210\u4e3a\u7ba1\u7406\u5458(rank 1)\u3002");
        } else {
            plugin.getVoteService().finalizeVote(s.getId(), com.kkop.domain.VoteStatus.REJECTED);
            p.sendMessage(ChatColor.YELLOW + "\u5df2\u62d2\u7edd " + target.getName() + " \u7684\u5f39\u52c3\u3002");
        }
        return true;
    }
}

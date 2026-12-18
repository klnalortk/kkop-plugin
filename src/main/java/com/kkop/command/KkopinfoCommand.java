package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.OwnerState;
import com.kkop.domain.PlayerIdentity;
import com.kkop.service.CooldownManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * 状态查询：查看自己的身份/任期，以及全服的权力结构。
 * 任何人可用（kkop.use），只显示与自身相关的信息加简略全服概览。
 */
public class KkopinfoCommand implements CommandExecutor {

    private final KkopPlugin plugin;

    public KkopinfoCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        // 控制台：只看全服概览
        if (!(sender instanceof Player)) {
            showOverview(sender);
            return true;
        }

        Player p = (Player) sender;
        // 指定了玩家名则查别人（需服主权限）
        if (args.length >= 1) {
            if (!plugin.getAuthorizationService().canManage(sender)) {
                p.sendMessage(plugin.getAuthorizationService().denyReason(p));
                return true;
            }
            OfflinePlayer off = Bukkit.getOfflinePlayer(args[0]);
            if (off.getName() == null) { p.sendMessage(ChatColor.RED + "\u672a\u77e5\u73a9\u5bb6\u3002"); return true; }
            showIdentity(p, off.getName(), off.getUniqueId());
            return true;
        }

        showIdentity(p, p.getName(), p.getUniqueId());
        showOverview(p);
        return true;
    }

    private void showIdentity(CommandSender viewer, String name, UUID uuid) {
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        viewer.sendMessage(ChatColor.YELLOW + "\u2501\u2501 " + name + " \u7684\u8eab\u4efd \u2501\u2501");

        String role;
        if (id.isEffectiveOwner()) role = ChatColor.GOLD + "\u670d\u4e3b";
        else if (id.isPuppetOwner()) role = ChatColor.LIGHT_PURPLE + "\u88ab\u63a7\u5236\u4f4f\u7684\u7b28\u670d\u4e3b\u55b5";
        else role = ChatColor.AQUA + "rank " + id.getRank();
        viewer.sendMessage(ChatColor.AQUA + "  \u8eab\u4efd: " + role);

        if (id.getCustomTag() != null && !id.getCustomTag().isEmpty()) {
            viewer.sendMessage(ChatColor.AQUA + "  \u6807\u7b7e: " + ChatColor.LIGHT_PURPLE + "[" + id.getCustomTag() + "]");
        }

        long now = System.currentTimeMillis();
        if (id.getTermEnd() > 0) {
            long left = id.getTermEnd() - now;
            viewer.sendMessage(ChatColor.AQUA + "  \u4efb\u671f: " + (left > 0
                ? "\u5269\u4f59 " + CooldownManager.human(left)
                : ChatColor.RED + "\u5df2\u5230\u671f"));
        } else if (id.isEffectiveOwner()) {
            viewer.sendMessage(ChatColor.AQUA + "  \u4efb\u671f: " + ChatColor.GOLD + "\u6c38\u4e45");
        }

        if (id.getNoticeEnd() > 0) {
            long left = id.getNoticeEnd() - now;
            viewer.sendMessage(ChatColor.AQUA + "  \u516c\u793a\u671f: " + (left > 0
                ? "\u5269\u4f59 " + CooldownManager.human(left) + " \u540e\u4e0a\u4f4d rank 1"
                : "\u5373\u5c06\u4e0a\u4f4d"));
        }

        int min = plugin.getConfig().getInt("takeover.conditional.min_impeachments", 10);
        viewer.sendMessage(ChatColor.AQUA + "  \u5f39\u52be\u6210\u529f\u6b21\u6570: " + id.getImpeachmentCount()
            + " / " + min + (id.getImpeachmentCount() >= min
                ? ChatColor.GREEN + "  \u2713 \u53ef\u7528 /kkopsdd \u6761\u4ef6\u63a5\u7ba1"
                : ChatColor.GRAY + "  \u8fd8\u5dee " + (min - id.getImpeachmentCount()) + " \u6b21"));

        // OP 状态（帮助排查"为什么我还有权限"）
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            viewer.sendMessage(ChatColor.GRAY + "  OP \u72b6\u6001: " + (online.isOp()
                ? ChatColor.GREEN + "\u5df2\u6388\u4e88" : ChatColor.DARK_GRAY + "\u672a\u6388\u4e88"));
        }
    }

    private void showOverview(CommandSender viewer) {
        viewer.sendMessage(ChatColor.YELLOW + "\u2501\u2501 \u670d\u52a1\u5668\u6743\u529b\u7ed3\u6784 \u2501\u2501");
        boolean anyOwner = false;
        for (Player pl : Bukkit.getOnlinePlayers()) {
            PlayerIdentity id = plugin.getIdentityService().resolve(pl.getUniqueId());
            if (id.isEffectiveOwner()) {
                viewer.sendMessage(ChatColor.GOLD + "  \u670d\u4e3b: " + pl.getName());
                anyOwner = true;
            } else if (id.isPuppetOwner()) {
                viewer.sendMessage(ChatColor.LIGHT_PURPLE + "  \u7b28\u670d\u4e3b: " + pl.getName());
            }
        }
        if (!anyOwner) viewer.sendMessage(ChatColor.GRAY + "  \u5f53\u524d\u65e0\u6709\u6548\u670d\u4e3b\uff08\u53ef\u7528 /kkopsdd \u6216 /kkop cc \u63a5\u7ba1\uff09");

        long active = plugin.getVoteService().getAllActiveVotes().size();
        if (active > 0) viewer.sendMessage(ChatColor.AQUA + "  \u8fdb\u884c\u4e2d\u6295\u7968: " + active + " \u4e2a");
    }
}

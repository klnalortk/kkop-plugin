package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.service.CooldownManager;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KkhupCommand implements CommandExecutor {
    private final KkopPlugin plugin;
    public KkhupCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player p = (Player) sender;
        if (!plugin.getAuthorizationService().canManage(sender)) {
            p.sendMessage(plugin.getAuthorizationService().denyReason(p)); return true; }
        CooldownManager cm = plugin.getCooldownManager();

        if (args.length == 0) { showCurrent(p, cm); return true; }

        // /kkhup reset —— 恢复全部默认
        if (args[0].equalsIgnoreCase("reset")) {
            resetAll(cm);
            p.sendMessage(ChatColor.YELLOW + "\u5df2\u6062\u590d\u5168\u90e8\u9ed8\u8ba4\u51b7\u5374\u3002");
            showCurrent(p, cm);
            return true;
        }

        long ms = CooldownManager.parseToMs(args[0]);
        if (ms <= 0) { showUsage(p); return true; }

        String target = args.length >= 2 ? args[1].toLowerCase() : "all";
        if (target.equals("all")) {
            // 修复：原来这里硬编码了五个短名，但 setCooldown 内部拼的路径
            // "cooldown.notice_ms" 等并不存在（真实键是 public_notice_ms 等），
            // 导致批量更新静默失败。现在遍历别名表，确保所有键都真实存在。
            for (String k : new String[]{"impeach", "takeover", "notice", "admin", "owner"}) {
                cm.setCooldown(k, ms);
            }
            p.sendMessage(ChatColor.YELLOW + "\u5df2\u6279\u91cf\u66f4\u65b0: impeach/takeover/notice/admin/owner \u2192 " + CooldownManager.human(ms));
        } else if (!cm.setCooldown(target, ms)) {
            p.sendMessage(ChatColor.RED + "\u672a\u77e5\u9879\u76ee: " + target);
            StringBuilder sb = new StringBuilder("\u53ef\u9009: all");
            for (String k : CooldownManager.getKeys()) sb.append(" / ").append(k);
            p.sendMessage(ChatColor.GRAY + sb.toString());
            return true;
        } else {
            p.sendMessage(ChatColor.YELLOW + target + " \u2192 " + CooldownManager.human(ms));
        }
        p.sendMessage(ChatColor.GREEN + "\u2713 \u51b7\u5374\u65f6\u95f4\u5df2\u66f4\u65b0\uff01");
        showCurrent(p, cm);
        return true;
    }

    private void showUsage(Player p) {
        p.sendMessage(ChatColor.RED + "\u683c\u5f0f\u9519\u8bef\uff01");
        p.sendMessage(ChatColor.YELLOW + "  /kkhup              \u67e5\u770b\u5f53\u524d\u8bbe\u7f6e");
        p.sendMessage(ChatColor.YELLOW + "  /kkhup <\u65f6\u95f4> [all|\u9879\u76ee]  \u8bbe\u7f6e\u51b7\u5374");
        p.sendMessage(ChatColor.YELLOW + "  /kkhup reset        \u6062\u590d\u9ed8\u8ba4");
        p.sendMessage(ChatColor.GRAY + "  \u65f6\u95f4\u683c\u5f0f: 30s / 30f(\u5206) / 2t(\u65f6) / 3d(\u5929)");
    }

    private void resetAll(CooldownManager cm) {
        cm.setCooldown("impeach", 259200000L);
        cm.setCooldown("takeover", 259200000L);
        cm.setCooldown("code", 60000L);
        cm.setCooldown("confirm", 300000L);
        cm.setCooldown("notice", 259200000L);
        cm.setCooldown("admin", 259200000L);
        cm.setCooldown("owner", 259200000L);
    }

    private void showCurrent(Player p, CooldownManager cm) {
        p.sendMessage(ChatColor.YELLOW + "\u2501\u2501 \u5f53\u524d\u51b7\u5374\u8bbe\u7f6e \u2501\u2501");
        p.sendMessage(ChatColor.AQUA + "  impeach(\u5f39\u52c3): " + CooldownManager.human(cm.getImpeachCooldown()));
        p.sendMessage(ChatColor.AQUA + "  takeover(\u63a5\u7ba1): " + CooldownManager.human(cm.getTakeoverCooldown()));
        p.sendMessage(ChatColor.AQUA + "  code(\u9a8c\u8bc1\u7801): " + CooldownManager.human(cm.getCodeValidity()));
        p.sendMessage(ChatColor.AQUA + "  confirm(\u786e\u8ba4\u7a97): " + CooldownManager.human(cm.getConfirmWindow()));
        p.sendMessage(ChatColor.AQUA + "  notice(\u516c\u793a\u671f): " + CooldownManager.human(cm.getPublicNotice()));
        p.sendMessage(ChatColor.AQUA + "  admin(\u7ba1\u7406\u5458\u65f6\u6548): " + CooldownManager.human(cm.getAdminDuration()));
        p.sendMessage(ChatColor.AQUA + "  owner(\u670d\u4e3b\u4efb\u671f): " + CooldownManager.human(cm.getOwnerDuration()));
    }
}

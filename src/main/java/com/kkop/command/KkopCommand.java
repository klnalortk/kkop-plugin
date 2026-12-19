package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import com.kkop.domain.VoteSession;
import com.kkop.domain.VoteType;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KkopCommand implements CommandExecutor {
    private final KkopPlugin plugin;

    public KkopCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u6e38\u620f\u5185\u3002"); return true; }
        Player player = (Player) sender;

        if (args.length == 0) { showHelp(player); return true; }

        if (args[0].equalsIgnoreCase("g")) {
            boolean permanent = args.length >= 2 && args[1].equalsIgnoreCase("kz");
            int start = permanent ? 2 : 1;
            return startImpeach(player, permanent, joinReason(args, start));
        }
        if (args[0].equalsIgnoreCase("gz")) { return startServerConfirmImpeach(player, joinReason(args, 1)); }
        if (args[0].equalsIgnoreCase("cc")) { return requestCode(player); }
        if (args[0].equalsIgnoreCase("perm")) { return showPerm(player); }
        if (args[0].equalsIgnoreCase("bc")) { return ownerBroadcast(player, args); }
        if (args[0].equalsIgnoreCase("reload")) { return reloadConfig(player); }

        player.sendMessage(ChatColor.RED + "\u672a\u77e5\u53c2\u6570\uff0c\u8f93\u5165 /kkop \u67e5\u770b\u7528\u6cd5\u3002");
        return true;
    }

    private void showHelp(Player p) {
        int minRank = plugin.getVoteService().minRankToStart();
        p.sendMessage(ChatColor.YELLOW + "\u2501\u2501 KKOP \u5f39\u52be/\u63a5\u7ba1 \u2501\u2501");
        p.sendMessage(ChatColor.AQUA + "  /kkop g        - \u6295\u7968\u5f39\u52be \u2192 \u7ba1\u7406\u5458(rank1,\u65f6\u6548)");
        p.sendMessage(ChatColor.AQUA + "  /kkop g kz     - \u6c38\u4e45\u5f39\u52be \u2192 \u7ba1\u7406\u5458(rank1,\u6c38\u4e45)");
        p.sendMessage(ChatColor.AQUA + "  /kkop gz       - \u670d\u52a1\u7aef\u786e\u8ba4\u5f39\u52be \u2192 \u7ba1\u7406\u5458(rank1,\u65f6\u6548)");
        p.sendMessage(ChatColor.GRAY  + "  \u5f39\u52be\u53ef\u9644\u52a0\u7406\u7531: /kkop g \u7406\u7531\u3001/kkop g kz \u7406\u7531\u3001/kkop gz \u7406\u7531");
        p.sendMessage(ChatColor.AQUA + "  /kkop cc       - \u9a8c\u8bc1\u7801\u63a5\u7ba1(rank3\u4e13\u5c5e)");
        p.sendMessage(ChatColor.AQUA + "  /kkop perm     - \u67e5\u770b\u6743\u9650\u77e9\u9635\uff08\u56db\u6863\u5bf9\u6bd4\uff09");
        p.sendMessage(ChatColor.AQUA + "  /kkop bc <\u6d88\u606f>  - \u670d\u4e3b\u5168\u670d\u5e7f\u64ad\uff08\u524d\u7f00\u53ef\u914d\uff09");
        p.sendMessage(ChatColor.AQUA + "  /kkop reload   - \u70ed\u91cd\u8f7d\u914d\u7f6e\uff08\u65e0\u9700\u91cd\u542f\uff09");
        p.sendMessage(ChatColor.GRAY + "  \u5176\u4ed6: /kkopddt /kkopop /kkclear /deop /kkdeop /kkopinfo");
        p.sendMessage(ChatColor.GRAY + "  Tab \u952e\u53ef\u81ea\u52a8\u8865\u5168\u547d\u4ee4\u4e0e\u73a9\u5bb6\u540d");
        if (minRank > 0) {
            p.sendMessage(ChatColor.GRAY + "  \u53d1\u8d77\u5f39\u52be\u9700\u8981 rank \u2265 " + minRank);
        }
    }

    /**
     * D2 修复：
     * 1) 之前的校验 `getRank() < 0` 恒为 false（rank 最小为 0），等于完全没有门槛，
     *    任何新号都能发起弹劾刷屏。现在按 vote.min-rank-to-start 校验。
     * 2) 之前 createVote 传的时长是 cooldown.impeach_ms（3 天），
     *    导致"投票超时"被设成 3 天 —— 投票会挂很久。现在改用 vote.timeout_ms。
     * 3) 之前完全没有冷却检查，现在用 lastVoteAtMs 做真正的冷却。
     */
    private boolean startImpeach(Player p, boolean permanent, String reason) {
        PlayerIdentity id = plugin.getIdentityService().resolve(p.getUniqueId());

        // 门槛：最低 rank
        int minRank = plugin.getVoteService().minRankToStart();
        if (id.getRank() < minRank) {
            p.sendMessage(ChatColor.RED + "\u4f60\u7684\u7b49\u7ea7\u4e0d\u8db3\uff0c\u53d1\u8d77\u5f39\u52be\u9700\u8981 rank \u2265 " + minRank
                + "\uff08\u5f53\u524d rank " + id.getRank() + "\uff09\u3002");
            return true;
        }

        // 冷却：距上次发起不足 cooldown.impeach_ms 则拒绝
        long cooldown = plugin.getCooldownManager().getImpeachCooldown();
        long last = id.getLastVoteAtMs();
        if (last > 0 && cooldown > 0 && System.currentTimeMillis() - last < cooldown) {
            long left = cooldown - (System.currentTimeMillis() - last);
            p.sendMessage(ChatColor.RED + "\u5f39\u52be\u5df2\u5728\u51b7\u5374\u4e2d\uff0c\u8bf7\u7b49\u5f85 "
                + com.kkop.service.CooldownManager.human(left) + "\u3002");
            return true;
        }

        // 重复发起拦截
        if (plugin.getVoteService().getActiveVoteByRequester(p.getUniqueId()) != null) {
            p.sendMessage(ChatColor.RED + "\u4f60\u5df2\u6709\u4e00\u4e2a\u8fdb\u884c\u4e2d\u7684\u6295\u7968\uff01");
            return true;
        }

        long timeoutMs = plugin.getConfig().getLong("vote.timeout_ms", 300000L);
        plugin.getVoteService().createVote(p.getUniqueId(), VoteType.IMPEACH, permanent, reason, timeoutMs);

        id.setLastVoteAtMs(System.currentTimeMillis());
        plugin.getRepository().savePlayer(p.getUniqueId());

        p.sendMessage(ChatColor.GREEN + "\u5f39\u52be\u5df2\u53d1\u8d77\uff01\u901a\u8fc7\u540e 3 \u5929\u516c\u793a\u671f \u2192 \u6210\u4e3a\u7ba1\u7406\u5458(rank1)"
            + (permanent ? ChatColor.GOLD + "(\u6c38\u4e45)" : ""));
        if (reason != null) p.sendMessage(ChatColor.YELLOW + "\u7406\u7531: " + ChatColor.WHITE + reason);
        p.sendMessage(ChatColor.GRAY + "\u6709\u6548\u65f6\u95f4 " + com.kkop.service.CooldownManager.human(timeoutMs));

        for (Player pl : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (!pl.equals(p)) {
                pl.sendMessage(ChatColor.YELLOW + p.getName() + " \u53d1\u8d77\u4e86\u5f39\u52be\uff0c\u7528 /kkopvote yes/no \u6295\u7968");
                if (reason != null) pl.sendMessage(ChatColor.GRAY + "  \u7406\u7531: " + reason);
            }
        }

        // v5.3.0\uff1adethrone \u6a21\u5f0f\u4e0b\u7ed9\u5728\u7ebf\u670d\u4e3b\u53d1\u9192\u76ee\u8b66\u544a
        if ("dethrone".equalsIgnoreCase(plugin.getConfig().getString("impeach.mode", "self_promote"))) {
            for (Player pl : org.bukkit.Bukkit.getOnlinePlayers()) {
                if (plugin.getIdentityService().resolve(pl.getUniqueId()).isEffectiveOwner()) {
                    pl.sendTitle("\u00a7c\u26a0 \u4f60\u88ab\u5f39\u52be\u4e86\uff01",
                        "\u00a7e" + p.getName() + " \u53d1\u8d77\u4e86\u5f39\u52be\u6295\u7968" + (reason != null ? "\uff1a" + reason : ""),
                        10, 80, 20);
                    pl.sendMessage("\u00a7c\u26a0 " + p.getName() + " \u5bf9\u4f60\u53d1\u8d77\u4e86\u5f39\u52be\u6295\u7968\uff01\u8f93\u5165 /kkopvote no \u53cd\u5bf9\u3002");
                }
            }
        }
        plugin.getNotifier().console("\u5f39\u52be\u5df2\u53d1\u8d77: " + p.getName() + (permanent ? " (\u6c38\u4e45)" : "")
            + (reason != null ? " \u7406\u7531: " + reason : ""));
        return true;
    }

    private boolean startServerConfirmImpeach(Player p, String reason) {
        PlayerIdentity id = plugin.getIdentityService().resolve(p.getUniqueId());

        int minRank = plugin.getVoteService().minRankToStart();
        if (id.getRank() < minRank) {
            p.sendMessage(ChatColor.RED + "\u4f60\u7684\u7b49\u7ea7\u4e0d\u8db3\uff0c\u53d1\u8d77\u5f39\u52be\u9700\u8981 rank \u2265 " + minRank + "\u3002");
            return true;
        }
        if (plugin.getVoteService().getActiveVoteByRequester(p.getUniqueId()) != null) {
            p.sendMessage(ChatColor.RED + "\u4f60\u5df2\u6709\u4e00\u4e2a\u8fdb\u884c\u4e2d\u7684\u6295\u7968\uff01");
            return true;
        }
        long cooldown = plugin.getCooldownManager().getImpeachCooldown();
        long last = id.getLastVoteAtMs();
        if (last > 0 && cooldown > 0 && System.currentTimeMillis() - last < cooldown) {
            long left = cooldown - (System.currentTimeMillis() - last);
            p.sendMessage(ChatColor.RED + "\u5f39\u52be\u5df2\u5728\u51b7\u5374\u4e2d\uff0c\u8bf7\u7b49\u5f85 "
                + com.kkop.service.CooldownManager.human(left) + "\u3002");
            return true;
        }

        long timeoutMs = plugin.getConfig().getLong("vote.timeout_ms", 300000L);
        VoteSession s = plugin.getVoteService().createVote(p.getUniqueId(), VoteType.IMPEACH_CONFIRM, false, reason, timeoutMs);
        id.setLastVoteAtMs(System.currentTimeMillis());
        plugin.getRepository().savePlayer(p.getUniqueId());

        p.sendMessage(ChatColor.GREEN + "\u670d\u52a1\u7aef\u786e\u8ba4\u5f39\u52be\u5df2\u53d1\u8d77\uff0c\u7b49\u5f85\u670d\u4e3b\u4f7f\u7528 /kkops " + p.getName() + " 1 \u786e\u8ba4");
        if (reason != null) p.sendMessage(ChatColor.YELLOW + "\u7406\u7531: " + ChatColor.WHITE + reason);
        p.sendMessage(ChatColor.GRAY + "\u82e5\u670d\u4e3b\u8d85\u65f6\u672a\u88c1\u5b9a\uff0c\u5c06\u6309\u914d\u7f6e\u81ea\u52a8\u5904\u7406\uff08\u9ed8\u8ba4\u9a73\u56de\uff09\u3002");

        boolean notified = false;
        for (Player pl : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (plugin.getIdentityService().resolve(pl.getUniqueId()).isEffectiveOwner()) {
                pl.sendMessage(ChatColor.GOLD + "[" + p.getName() + "] \u8bf7\u6c42\u5f39\u52be\u786e\u8ba4\uff0c\u8f93\u5165 /kkops " + p.getName() + " 1 \u540c\u610f"
                    + (reason != null ? ChatColor.GRAY + "\uff08\u7406\u7531: " + reason + "\uff09" : ""));
                notified = true;
            }
        }
        if (!notified) {
            p.sendMessage(ChatColor.YELLOW + "\u5f53\u524d\u6ca1\u6709\u5728\u7ebf\u670d\u4e3b\uff0c\u8bf7\u6c42\u5c06\u4fdd\u7559\u5230\u670d\u4e3b\u4e0a\u7ebf\u6216\u8d85\u65f6\u4e3a\u6b62\u3002");
        }
        plugin.getNotifier().console("\u670d\u52a1\u7aef\u786e\u8ba4\u5f39\u52be\u5df2\u53d1\u8d77: " + p.getName() + " (vote " + s.getId().substring(0, 8) + ")"
            + (reason != null ? " \u7406\u7531: " + reason : ""));
        return true;
    }

    /** v5.3.0\uff1a\u62fc\u63a5\u5f39\u52be\u7406\u7531\uff08\u53ef\u9009\uff0c\u4e0a\u9650 100 \u5b57\uff09 */
    private String joinReason(String[] args, int from) {
        if (args.length <= from) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < args.length; i++) {
            if (i > from) sb.append(' ');
            sb.append(args[i]);
        }
        String r = sb.toString().trim();
        if (r.isEmpty()) return null;
        return r.length() > 100 ? r.substring(0, 100) : r;
    }

    /**
     * 展示自己当前档位被授权的命令清单。
     * 用于排查"rank1/2/3 看起来没区别"这类问题。
     */
    private boolean showPerm(Player p) {
        com.kkop.domain.PlayerIdentity id =
            plugin.getIdentityService().resolve(p.getUniqueId());
        int rank = id.getRank();

        p.sendMessage(ChatColor.YELLOW + "\u2501\u2501 \u4f60\u7684\u6743\u9650\u6863\u4f4d \u2501\u2501");
        p.sendMessage(ChatColor.GRAY + "  rank0 \u804a\u5929 | rank1 +\u4f20\u9001 | rank2 +\u4e16\u754c/\u73a9\u5bb6 | rank3 \u5168\u90e8");
        p.sendMessage(ChatColor.AQUA + "  \u6863\u4f4d: rank " + rank
            + (id.isEffectiveOwner() ? ChatColor.GOLD + "（\u670d\u4e3b\uff0c\u5168\u90e8\u653e\u884c\uff09" : "")
            + (id.isPuppetOwner() ? ChatColor.LIGHT_PURPLE + "（\u7b28\u670d\u4e3b\uff0c\u90e8\u5206\u88ab\u7981\uff09" : ""));

        java.util.List<String> cmds = plugin.getPermissionManager().listAllowedCommands(rank);
        if (cmds.isEmpty()) {
            p.sendMessage(ChatColor.GRAY + "  \u6682\u65e0\u53ef\u6267\u884c\u547d\u4ee4");
        } else {
            StringBuilder sb = new StringBuilder();
            for (String c : cmds) {
                if (sb.length() > 0) sb.append(ChatColor.GRAY).append(", ");
                sb.append(ChatColor.GREEN).append(c);
            }
            p.sendMessage(ChatColor.GRAY + "  " + sb);
        }

        // v5.1.0：完整矩阵 —— 列出全部探针命令在各档位的可用性，
        // 高亮自己所在档位那一列，一眼看出"我比上一档多了什么"。
        String[] probes = {"tp", "teleport", "time", "weather", "kill", "say",
                           "title", "effect", "enchant", "scoreboard",
                           "whitelist", "gamemode", "give", "fill"};
        p.sendMessage(ChatColor.YELLOW + "  \u547d\u4ee4\u53ef\u7528\u77e9\u9635\uff08\u9ad8\u4eae\u4e3a\u4f60\u7684\u6863\u4f4d\uff09:");
        for (String probe : probes) {
            StringBuilder line = new StringBuilder("    ");
            // 档位列
            for (int r = 0; r <= 3; r++) {
                boolean ok = plugin.getPermissionManager().hasPermission(r, probe);
                String cell = ok ? "\u2713" : "\u2717";
                if (r == rank) {
                    line.append(ok ? ChatColor.GREEN : ChatColor.RED)
                        .append(ChatColor.BOLD).append(cell).append(ChatColor.RESET);
                } else {
                    line.append(ok ? ChatColor.DARK_GREEN : ChatColor.DARK_GRAY).append(cell).append(ChatColor.RESET);
                }
                line.append(" ");
            }
            boolean mine = plugin.getPermissionManager().hasPermission(rank, probe);
            line.append(mine ? ChatColor.GREEN : ChatColor.RED).append(probe);
            p.sendMessage(line.toString());
        }
        p.sendMessage(ChatColor.GRAY + "    \u5217\u987a\u5e8f: rank0 rank1 rank2 rank3");
        return true;
    }

    /** v5.2.0：服主全服公告，前缀见 general.broadcast.prefix。 */
    private boolean ownerBroadcast(Player p, String[] args) {
        if (!plugin.getAuthorizationService().canManage(p)) {
            p.sendMessage(plugin.getAuthorizationService().denyReason(p)); return true;
        }
        if (args.length < 2) {
            p.sendMessage(ChatColor.YELLOW + "\u7528\u6cd5: /kkop bc <\u6d88\u606f>");
            return true;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < args.length; i++) {
            if (i > 1) sb.append(' ');
            sb.append(args[i]);
        }
        String prefix = plugin.getConfig().getString("general.broadcast.prefix", "&6\u3010\u670d\u4e3b\u516c\u544a\u3011&r ");
        org.bukkit.Bukkit.broadcastMessage(ChatColor.translateAlternateColorCodes('&', prefix) + sb);
        plugin.getNotifier().console("\u670d\u4e3b\u516c\u544a by " + p.getName() + ": " + sb);
        plugin.getAuditService().log(p.getUniqueId(), "owner_broadcast", p.getUniqueId(), sb.toString());
        return true;
    }

    /** v5.2.0：配置热重载。冷却/投票/广播等设置无需重启即可生效。 */
    private boolean reloadConfig(Player p) {
        if (!plugin.getAuthorizationService().canManage(p)) {
            p.sendMessage(plugin.getAuthorizationService().denyReason(p)); return true;
        }
        plugin.reloadConfig();
        long flushTicks = plugin.getConfig().getLong("storage.flush-interval-ticks", 100L);
        if (flushTicks < 20L) flushTicks = 20L;
        plugin.getRepository().startAutoFlush(plugin, flushTicks);
        p.sendMessage(ChatColor.GREEN + "\u2713 KKOP \u914d\u7f6e\u5df2\u91cd\u8f7d\uff0c\u51b7\u5374/\u6295\u7968/\u5e7f\u64ad\u7b49\u8bbe\u7f6e\u5df2\u751f\u6548\u3002");
        plugin.getNotifier().console("\u914d\u7f6e\u5df2\u7531 " + p.getName() + " \u91cd\u8f7d\u3002");
        plugin.getAuditService().log(p.getUniqueId(), "reload_config", p.getUniqueId(), "reloaded");
        return true;
    }

    private boolean requestCode(Player p) {
        if (plugin.getIdentityService().resolve(p.getUniqueId()).getRank() < 3) {
            p.sendMessage(ChatColor.RED + "\u6743\u9650\u4e0d\u8db3\uff01\u9a8c\u8bc1\u7801\u63a5\u7ba1\u9700 rank 3\u3002"); return true;
        }
        String code = plugin.getTakeoverService().generateCode(p.getUniqueId());
        p.sendMessage(ChatColor.GREEN + "\u2713 \u9a8c\u8bc1\u7801\u5df2\u751f\u6210\uff01\u6709\u6548\u671f " + com.kkop.service.CooldownManager.human(plugin.getCooldownManager().getCodeValidity()));
        p.sendMessage(ChatColor.YELLOW + "\u8bf7\u5728\u804a\u5929\u680f\u8f93\u5165: " + ChatColor.WHITE + "/kkopfet " + code);
        p.sendMessage(ChatColor.GRAY + "\uff08\u5c06\u9a8c\u8bc1\u7801\u66ff\u6362\u4e3a\u6536\u5230\u76846\u4f4d\u6570\u5b57\uff09");
        p.sendMessage(ChatColor.YELLOW + "\u9a8c\u8bc1\u6210\u529f\u540e\u8f93\u5165: " + ChatColor.WHITE + "/kkopfet confirm" + ChatColor.YELLOW + " \u786e\u8ba4\u63a5\u7ba1");
        p.sendMessage(ChatColor.YELLOW + "\u6216\u8f93\u5165: " + ChatColor.WHITE + "/kkopfet cancel" + ChatColor.YELLOW + " \u53d6\u6d88");
        return true;
    }
}

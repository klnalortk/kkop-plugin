package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import com.kkop.domain.VoteSession;
import com.kkop.domain.VoteStatus;
import com.kkop.domain.VoteType;
import com.kkop.service.VoteService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class KkopvoteCommand implements CommandExecutor {

    private final KkopPlugin plugin;

    public KkopvoteCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) { sender.sendMessage(ChatColor.RED + "\u6295\u7968\u53ea\u80fd\u5728\u6e38\u620f\u5185\u8fdb\u884c\u3002"); return true; }
        Player voter = (Player) sender;
        VoteService vs = plugin.getVoteService();

        // 无参数：查看当前进行中的投票状态
        if (args.length == 0) { showStatus(voter, vs); return true; }

        String arg0 = args[0].toLowerCase();

        // /kkopvote change <yes|no> —— 改票（需配置允许）
        if (arg0.equals("change")) {
            if (args.length != 2) { voter.sendMessage(ChatColor.YELLOW + "\u7528\u6cd5: /kkopvote change <yes|no>"); return true; }
            if (!plugin.getConfig().getBoolean("vote.allow_change", true)) {
                voter.sendMessage(ChatColor.RED + "\u670d\u52a1\u5668\u672a\u5f00\u542f\u6539\u7968\u529f\u80fd\u3002"); return true;
            }
            VoteSession s = pickSession(vs, voter.getUniqueId());
            if (s == null) { voter.sendMessage(ChatColor.RED + "\u5f53\u524d\u6ca1\u6709\u8fdb\u884c\u4e2d\u7684\u6295\u7968\u3002"); return true; }
            boolean yes = args[1].equalsIgnoreCase("yes");
            if (!args[1].equalsIgnoreCase("yes") && !args[1].equalsIgnoreCase("no")) {
                voter.sendMessage(ChatColor.YELLOW + "\u7528\u6cd5: /kkopvote change <yes|no>"); return true;
            }
            if (!s.getVotes().containsKey(voter.getUniqueId())) {
                voter.sendMessage(ChatColor.RED + "\u4f60\u8fd8\u6ca1\u6709\u6295\u8fc7\u7968\uff0c\u65e0\u6cd5\u6539\u7968\u3002"); return true;
            }
            s.getVotes().put(voter.getUniqueId(), yes);
            plugin.getRepository().saveVotes();
            voter.sendMessage(ChatColor.GREEN + "\u5df2\u6539\u7968\u4e3a\uff1a" + (yes ? ChatColor.GREEN + "\u540c\u610f" : ChatColor.RED + "\u53cd\u5bf9"));
            plugin.getNotifier().console("\u6539\u7968: " + voter.getName() + " -> " + (yes ? "yes" : "no") + " (vote " + s.getId().substring(0, 8) + ")");
            return true;
        }

        if (!arg0.equals("yes") && !arg0.equals("no")) {
            voter.sendMessage(ChatColor.YELLOW + "\u7528\u6cd5: /kkopvote <yes|no> | /kkopvote change <yes|no> | /kkopvote");
            return true;
        }

        VoteSession session = pickSession(vs, voter.getUniqueId());
        if (session == null) { voter.sendMessage(ChatColor.RED + "\u5f53\u524d\u6ca1\u6709\u8fdb\u884c\u4e2d\u7684\u6295\u7968\u3002"); return true; }

        // 发起人不能给自己投票
        if (session.getRequester().equals(voter.getUniqueId())) {
            voter.sendMessage(ChatColor.YELLOW + "\u4f60\u662f\u8be5\u6295\u7968\u7684\u53d1\u8d77\u4eba\uff0c\u65e0\u9700\u6295\u7968\u3002"); return true;
        }

        boolean yes = arg0.equals("yes");
        if (vs.castVote(session.getId(), voter.getUniqueId(), yes)) {
            voter.sendMessage(ChatColor.GREEN + "\u6295\u7968\u6210\u529f\uff1a" + (yes ? ChatColor.GREEN + "\u540c\u610f" : ChatColor.RED + "\u53cd\u5bf9"));
            // v5.2.0：达标后立即结算，投票已不再 PENDING，展示结果提示而不是空状态
            if (session.getStatus() == VoteStatus.PASSED) {
                voter.sendMessage(ChatColor.GOLD + "\u2728 \u6295\u7968\u5df2\u8fbe\u6807\uff0c\u7ed3\u679c\u5373\u523b\u751f\u6548\uff01");
            } else {
                showStatus(voter, vs);
            }
        } else {
            if (session.getVotes().containsKey(voter.getUniqueId())) {
                voter.sendMessage(ChatColor.RED + "\u4f60\u5df2\u7ecf\u6295\u8fc7\u7968\u4e86\u3002"
                    + (plugin.getConfig().getBoolean("vote.allow_change", true)
                        ? "\u53ef\u7528 /kkopvote change <yes|no> \u6539\u7968\u3002" : ""));
            } else {
                voter.sendMessage(ChatColor.RED + "\u6295\u7968\u5931\u8d25\uff0c\u4f60\u53ef\u80fd\u6ca1\u6709\u6295\u7968\u8d44\u683c\uff08\u9700 rank \u22651\uff09\u6216\u4f1a\u8bae\u5df2\u7ed3\u675f\u3002");
            }
        }
        return true;
    }

    /** 优先取自己发起的投票，否则取当前唯一进行中的投票 */
    private VoteSession pickSession(VoteService vs, UUID uuid) {
        VoteSession s = vs.getActiveVoteByRequester(uuid);
        if (s != null) return s;
        Collection<VoteSession> active = vs.getAllActiveVotes();
        if (active.isEmpty()) return null;
        return active.iterator().next();
    }

    private void showStatus(Player viewer, VoteService vs) {
        Collection<VoteSession> active = vs.getAllActiveVotes();
        double minRatio = plugin.getConfig().getDouble("vote.min_yes_ratio", 0.7);

        if (active.isEmpty()) {
            viewer.sendMessage(ChatColor.YELLOW + "\u5f53\u524d\u6ca1\u6709\u8fdb\u884c\u4e2d\u7684\u6295\u7968\u3002");
        } else {
            viewer.sendMessage(ChatColor.YELLOW + "\u2501\u2501 \u8fdb\u884c\u4e2d\u7684\u6295\u7968 \u2501\u2501");
            for (VoteSession s : active) {
                long yes = s.getVotes().values().stream().filter(Boolean::booleanValue).count();
                long total = s.getVotes().size();
                long left = Math.max(0, s.getExpiresAt() - System.currentTimeMillis());
                String requester = Bukkit.getOfflinePlayer(s.getRequester()).getName();
                viewer.sendMessage(ChatColor.AQUA + "  \u3010" + describeType(s.getType()) + "\u3011\u53d1\u8d77\u4eba: " + requester);
                // v5.3.0\uff1a\u663e\u793a\u5f39\u52be\u7406\u7531
                if (s.getReason() != null && !s.getReason().isEmpty()) {
                    viewer.sendMessage(ChatColor.YELLOW + "    \u7406\u7531: " + s.getReason());
                }
                int minVotes = vs.effectiveMinVotes(s);
                viewer.sendMessage(ChatColor.WHITE + "    \u8d5e\u6210 " + yes + " / \u603b\u7968 " + total
                    + "  \u9700\u6c42: \u2265" + minVotes + "\u7968\u4e14\u8d5e\u6210\u7387\u2265" + (int) (minRatio * 100) + "%");
                viewer.sendMessage(ChatColor.GRAY + "    \u5269\u4f59: " + com.kkop.service.CooldownManager.human(left)
                    + (s.getType() == VoteType.IMPEACH && s.isPermanent() ? "  [\u6c38\u4e45]" : ""));
                Boolean mine = s.getVotes().get(viewer.getUniqueId());
                if (mine != null) {
                    viewer.sendMessage(ChatColor.GREEN + "    \u4f60\u5df2\u6295: " + (mine ? "\u540c\u610f" : "\u53cd\u5bf9"));
                } else {
                    viewer.sendMessage(ChatColor.GRAY + "    \u4f60\u8fd8\u672a\u6295\u7968\uFF0C\u8f93\u5165 /kkopvote yes \u6216 /kkopvote no");
                }
                // v5.3.0\uff1a\u53d1\u8d77\u4eba\u53ef\u89c1\u672a\u6295\u7968\u540d\u5355\uff08\u65b9\u4fbf\u50ac\u7968\uff09
                if (s.getRequester().equals(viewer.getUniqueId())) {
                    List<String> pending = new ArrayList<>();
                    for (Map.Entry<UUID, Boolean> e : s.getEligibleVoters().entrySet()) {
                        if (!s.getVotes().containsKey(e.getKey())) {
                            Player pl = Bukkit.getPlayer(e.getKey());
                            if (pl != null) pending.add(pl.getName());
                        }
                    }
                    if (!pending.isEmpty()) {
                        viewer.sendMessage(ChatColor.GRAY + "    \u5c1a\u672a\u6295\u7968: " + String.join(", ", pending));
                    }
                }
            }
        }

        // v5.3.0\uff1a\u516c\u793a\u671f\u73a9\u5bb6\u516c\u5f00\u53ef\u89c1\uff08\u8c01\u5373\u5c06\u4e0a\u4f4d rank1\uff09
        List<PlayerIdentity> noticed = new ArrayList<>();
        for (PlayerIdentity id : plugin.getRepository().getAllIdentities()) {
            if (id.getNoticeEnd() > 0 && !id.isNoticeFinished()) noticed.add(id);
        }
        if (!noticed.isEmpty()) {
            viewer.sendMessage(ChatColor.LIGHT_PURPLE + "\u2501\u2501 \u516c\u793a\u671f\u73a9\u5bb6 \u2501\u2501");
            for (PlayerIdentity id : noticed) {
                String n = Bukkit.getOfflinePlayer(id.getUuid()).getName();
                long left = Math.max(0, id.getNoticeEnd() - System.currentTimeMillis());
                viewer.sendMessage(ChatColor.AQUA + "  " + n
                    + ChatColor.GRAY + "  \u5269\u4f59 " + com.kkop.service.CooldownManager.human(left)
                    + " \u540e\u4e0a\u4f4d rank1" + (id.isNoticePermanent() ? ChatColor.GOLD + " [\u6c38\u4e45]" : ""));
            }
        }
    }

    private String describeType(VoteType t) {
        switch (t) {
            case IMPEACH: return "\u5f39\u52be";
            case IMPEACH_CONFIRM: return "\u670d\u52a1\u7aef\u786e\u8ba4\u5f39\u52c3";
            case TAKEOVER: return "\u6295\u7968\u63a5\u7ba1";
            default: return t.name();
        }
    }
}

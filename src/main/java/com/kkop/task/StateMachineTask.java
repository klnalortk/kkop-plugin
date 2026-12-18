package com.kkop.task;

import com.kkop.KkopPlugin;
import com.kkop.domain.VoteSession;
import com.kkop.domain.VoteStatus;
import com.kkop.domain.VoteType;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * 投票状态机：每 60 秒巡检一次。
 *
 * D4 修复：/kkop gz（服务端确认弹劾）之前被 `continue` 跳过所有自动判定，
 * 只能靠服主 /kkops 手动裁定；若服主长期不上线，请求就一直悬着。
 * 现在超时后按 vote.server-confirm-auto-action 自动裁定：
 *   reject （默认）→ 视为驳回
 *   approve        → 视为通过，走弹劾流程
 *   none           → 保持旧行为（仅失效，不做实质裁定）
 */
public class StateMachineTask extends BukkitRunnable {

    private final KkopPlugin plugin;

    public StateMachineTask(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public void run() {
        for (VoteSession session : plugin.getVoteService().getAllActiveVotes()) {

            /* ---------- 超时处理 ---------- */
            if (System.currentTimeMillis() > session.getExpiresAt()) {

                if (session.getType() == VoteType.IMPEACH_CONFIRM) {
                    handleServerConfirmTimeout(session);
                    continue;
                }

                plugin.getVoteService().finalizeVote(session.getId(), VoteStatus.EXPIRED);
                Player p = Bukkit.getPlayer(session.getRequester());
                if (p != null) {
                    p.sendMessage("\u00a7c\u6295\u7968\u5df2\u8d85\u65f6\uff0c\u8bf7\u91cd\u65b0\u53d1\u8d77\u3002");
                }
                plugin.getNotifier().console("\u6295\u7968\u8d85\u65f6: " + session.getType()
                    + " \u53d1\u8d77\u4eba " + Bukkit.getOfflinePlayer(session.getRequester()).getName());
                continue;
            }

            // 服务端确认弹劾（/kkop gz）由服主用 /kkops 显式裁定，不参与"投票自动通过"
            if (session.getType() == VoteType.IMPEACH_CONFIRM) continue;

            /* ---------- 正常投票判定 ---------- */
            if (plugin.getVoteService().checkPassed(session.getId())) {
                plugin.getVoteService().finalizeVote(session.getId(), VoteStatus.PASSED);
                Player p = Bukkit.getPlayer(session.getRequester());
                if (p == null) continue;

                p.sendMessage("\u00a7a\u6295\u7968\u901a\u8fc7\uff01");
                switch (session.getType()) {
                    case TAKEOVER:
                        plugin.getRoleService().grantOwner(p.getUniqueId(), null, false);
                        plugin.getNotifier().announce("\u00a7e\u2728 " + p.getName()
                            + " \u901a\u8fc7\u6295\u7968\u63a5\u7ba1\uff0c\u6210\u4e3a\u670d\u52a1\u5668\u4e3b\u4eba\uff01");
                        break;
                    case IMPEACH:
                        // D1：弹劾结果统一由 RoleService 处理，支持"自己上位"/"拉现任下台"两种语义
                        plugin.getRoleService().applyImpeachResult(p, session.isPermanent());
                        break;
                    default:
                        break;
                }
            }
        }
        plugin.getRoleService().checkAllTerms();
    }

    /**
     * /kkop gz 超时后的自动裁定。
     */
    private void handleServerConfirmTimeout(VoteSession session) {
        String action = plugin.getConfig()
            .getString("vote.server-confirm-auto-action", "reject").toLowerCase();
        Player requester = Bukkit.getPlayer(session.getRequester());

        if ("approve".equals(action)) {
            plugin.getVoteService().finalizeVote(session.getId(), VoteStatus.PASSED);
            plugin.getNotifier().console("\u670d\u52a1\u7aef\u786e\u8ba4\u5f39\u52c3\u8d85\u65f6\uff0c\u6309\u914d\u7f6e\u81ea\u52a8\u901a\u8fc7\uff1a"
                + Bukkit.getOfflinePlayer(session.getRequester()).getName());
            if (requester != null) {
                requester.sendMessage("\u00a7a\u670d\u4e3b\u8d85\u65f6\u672a\u88c1\u5b9a\uff0c\u6309\u670d\u52a1\u5668\u914d\u7f6e\u81ea\u52a8\u901a\u8fc7\u4f60\u7684\u5f39\u52c3\u3002");
                plugin.getRoleService().applyImpeachResult(requester, session.isPermanent());
            }
            return;
        }

        if ("none".equals(action)) {
            // 保持旧行为：仅标记失效，不做实质裁定
            plugin.getVoteService().finalizeVote(session.getId(), VoteStatus.EXPIRED);
            if (requester != null) {
                requester.sendMessage("\u00a7c\u670d\u4e3b\u672a\u88c1\u5b9a\uff0c\u5f39\u52c3\u786e\u8ba4\u8bf7\u6c42\u5df2\u5931\u6548\u3002");
            }
            plugin.getNotifier().console("\u670d\u52a1\u7aef\u786e\u8ba4\u5f39\u52c3\u8d85\u65f6\u672a\u88c1\u5b9a\uff08none\uff09: "
                + Bukkit.getOfflinePlayer(session.getRequester()).getName());
            return;
        }

        // 默认 reject：服主超时未裁定 = 驳回
        plugin.getVoteService().finalizeVote(session.getId(), VoteStatus.REJECTED);
        if (requester != null) {
            requester.sendMessage("\u00a7c\u670d\u4e3b\u672a\u5728\u89c4\u5b9a\u65f6\u95f4\u5185\u88c1\u5b9a\uff0c\u5f39\u52c3\u8bf7\u6c42\u5df2\u88ab\u9a73\u56de\u3002");
        }
        plugin.getNotifier().console("\u670d\u52a1\u7aef\u786e\u8ba4\u5f39\u52c3\u8d85\u65f6\u81ea\u52a8\u9a73\u56de: "
            + Bukkit.getOfflinePlayer(session.getRequester()).getName());
    }
}

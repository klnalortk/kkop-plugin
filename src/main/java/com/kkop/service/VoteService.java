package com.kkop.service;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import com.kkop.domain.VoteSession;
import com.kkop.domain.VoteStatus;
import com.kkop.domain.VoteType;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 投票服务。
 *
 * 修复要点：
 * B2 - 重启后资格表可能为空，导致所有人投不了票（"假死"）。
 *      现在：资格表在创建时按 vote.eligible-min-rank 生成并持久化；
 *      castVote 时为空则按同样规则重建；玩家上线时 refreshEligibilityFor 补充。
 * D2 - 之前任何 rank 都能发起投票（原校验 getRank() < 0 恒为 false 等于没校验）。
 *      现在：vote.min-rank-to-start 可配置（默认 0 = 所有人，保持玩法开放）。
 * D3 - min_votes:2 + 只有 rank1+ 能投 → 小服永远通不过。
 *      现在：eligible-min-rank 默认 0（所有在线玩家），min_votes 默认 1，
 *      且 checkPassed 会把 min_votes 自动下调到不超过资格表人数。
 */
public class VoteService {
    private final KkopPlugin plugin;
    private final com.kkop.repository.PlayerRepository repo;

    public VoteService(KkopPlugin plugin) {
        this.plugin = plugin;
        this.repo = plugin.getRepository();
    }

    /* ==================== 配置项读取 ==================== */

    /** 参与投票的最低 rank（默认 0 = 所有在线玩家） */
    private int eligibleMinRank() {
        return plugin.getConfig().getInt("vote.eligible-min-rank", 0);
    }

    /** 发起投票的最低 rank（默认 0 = 所有人可发起） */
    public int minRankToStart() {
        return plugin.getConfig().getInt("vote.min-rank-to-start", 0);
    }

    /** 是否需要至少 min_votes 票 */
    private int configuredMinVotes() {
        return plugin.getConfig().getInt("vote.min_votes", 1);
    }

    private double minYesRatio() {
        return plugin.getConfig().getDouble("vote.min_yes_ratio", 0.7);
    }

    private boolean autoAdjustMinVotes() {
        return plugin.getConfig().getBoolean("vote.auto-adjust-min-votes", true);
    }

    /* ==================== 资格表 ==================== */

    /** 判断某玩家是否具备投票资格 */
    private boolean isEligible(Player p) {
        if (p == null) return false;
        PlayerIdentity id = plugin.getIdentityService().resolve(p.getUniqueId());
        if (id.isPuppetOwner()) return false;      // 笨服主无投票权
        return id.getRank() >= eligibleMinRank();
    }

    /** 按当前在线玩家构造资格表（值 false 表示尚未投票） */
    private Map<UUID, Boolean> buildEligible() {
        return Bukkit.getOnlinePlayers().stream()
            .filter(this::isEligible)
            .collect(Collectors.toMap(
                Player::getUniqueId,
                p -> false,
                (a, b) -> a,
                LinkedHashMap::new
            ));
    }

    /**
     * B2 修复：把新上线的合格玩家补进所有进行中的投票资格表。
     * 这样即使服务器重启时无人在线（资格表为空），之后上线的人也能正常投票。
     */
    public void refreshEligibilityFor(Player player) {
        if (player == null || !isEligible(player)) return;
        boolean changed = false;
        for (VoteSession s : repo.getAllVoteSessions()) {
            if (s.getStatus() != VoteStatus.PENDING) continue;
            if (!s.getEligibleVoters().containsKey(player.getUniqueId())) {
                s.getEligibleVoters().put(player.getUniqueId(), false);
                changed = true;
            }
        }
        if (changed) repo.saveVotes();
    }

    /* ==================== 投票生命周期 ==================== */

    public VoteSession createVote(UUID requester, VoteType type, long durationMs) {
        return createVote(requester, type, false, null, durationMs);
    }

    public VoteSession createVote(UUID requester, VoteType type, boolean permanent, long durationMs) {
        return createVote(requester, type, permanent, null, durationMs);
    }

    /** v5.3.0：可携带弹劾理由（reason 可为 null） */
    public VoteSession createVote(UUID requester, VoteType type, boolean permanent, String reason, long durationMs) {
        Map<UUID, Boolean> eligible = buildEligible();
        // 发起人自己不参与自己的投票
        eligible.remove(requester);

        VoteSession session = new VoteSession(
            UUID.randomUUID().toString(),
            requester,
            type,
            System.currentTimeMillis(),
            System.currentTimeMillis() + durationMs,
            VoteStatus.PENDING,
            eligible,
            permanent,
            reason
        );
        repo.addVoteSession(session);
        repo.saveVotes();
        return session;
    }

    public boolean castVote(String voteId, UUID voter, boolean yes) {
        VoteSession session = repo.getVoteSession(voteId);
        if (session == null || session.getStatus() != VoteStatus.PENDING) return false;
        if (System.currentTimeMillis() > session.getExpiresAt()) {
            session.setStatus(VoteStatus.EXPIRED);
            repo.saveVotes();
            return false;
        }
        if (session.getVotes().containsKey(voter)) return false;

        // B2 修复：资格表为空（重启后未恢复 / 创建时无人在线）时按当前在线玩家重建，
        // 并把投票人自己也补进去，避免"明明在线却说没资格"。
        if (session.getEligibleVoters().isEmpty()) {
            Map<UUID, Boolean> rebuilt = buildEligible();
            rebuilt.remove(session.getRequester());
            session.getEligibleVoters().putAll(rebuilt);
        }
        if (!session.getEligibleVoters().containsKey(voter)) {
            // 兜底：若该玩家当前在线且符合资格，直接补入（例如等级刚提升）
            Player p = Bukkit.getPlayer(voter);
            if (p != null && isEligible(p)) {
                session.getEligibleVoters().put(voter, false);
            } else {
                return false;
            }
        }

        session.getVotes().put(voter, yes);
        repo.saveVotes();
        // v5.2.0：达标立即结算（结果统一由 StateMachineTask.applyPassedOutcome 应用），
        // 不必等下一次 60 秒状态机巡检。
        if (checkPassed(voteId)) {
            com.kkop.task.StateMachineTask sm = plugin.getStateMachineTask();
            if (sm != null) sm.applyPassedOutcome(session);
        }
        return true;
    }

    /**
     * 是否已达到通过条件。
     * D3 修复：min_votes 会自动下调到不超过资格表人数，
     * 避免"只有 1 个可投票玩家 + min_votes=2"导致永远通不过。
     */
    public boolean checkPassed(String voteId) {
        VoteSession session = repo.getVoteSession(voteId);
        if (session == null) return false;

        long yes = session.getVotes().values().stream().filter(Boolean::booleanValue).count();
        long totalVotes = session.getVotes().size();
        if (totalVotes == 0) return false;

        int minVotes = effectiveMinVotes(session);
        if (minVotes <= 0) return false;               // 无人具备资格
        if (totalVotes < minVotes) return false;
        return (double) yes / totalVotes >= minYesRatio();
    }

    /** 对外展示用：当前生效的最低票数（已按资格表人数收敛） */
    public int effectiveMinVotes(VoteSession session) {
        int configured = configuredMinVotes();
        int eligible = session.getEligibleVoters().size();
        if (!autoAdjustMinVotes()) return configured;
        if (eligible <= 0) return configured;
        return Math.max(1, Math.min(configured, eligible));
    }

    public void finalizeVote(String voteId, VoteStatus status) {
        VoteSession s = repo.getVoteSession(voteId);
        if (s != null) { s.setStatus(status); repo.saveVotes(); }
    }

    public VoteSession getActiveVoteByRequester(UUID requester) {
        for (VoteSession s : repo.getAllVoteSessions()) {
            if (s.getRequester().equals(requester) && s.getStatus() == VoteStatus.PENDING) return s;
        }
        return null;
    }

    public Collection<VoteSession> getAllActiveVotes() {
        return repo.getAllVoteSessions().stream()
            .filter(s -> s.getStatus() == VoteStatus.PENDING).toList();
    }
}

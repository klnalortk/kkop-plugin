package com.kkop.domain;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class VoteSession {
    private final String id;
    private final UUID requester;
    private final VoteType type;
    private final long createdAt;
    private final long expiresAt;
    private VoteStatus status;
    private final Map<UUID, Boolean> votes = new HashMap<>();
    private final Map<UUID, Boolean> eligibleVoters;
    private final boolean permanent;

    /** v5.2.0：投票结果是否已应用（弹劾通过但发起人离线时，上线后补发） */
    private boolean outcomeApplied;

    /** v5.3.0：发起弹劾时填写的理由（可为 null） */
    private String reason;

    public VoteSession(String id, UUID requester, VoteType type, long createdAt, long expiresAt, VoteStatus status, Map<UUID, Boolean> eligibleVoters, boolean permanent, String reason) {
        this.id = id;
        this.requester = requester;
        this.type = type;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.status = status;
        this.eligibleVoters = eligibleVoters != null ? new HashMap<>(eligibleVoters) : new HashMap<>();
        this.permanent = permanent;
        this.reason = reason;
    }

    public String getId() { return id; }
    public UUID getRequester() { return requester; }
    public VoteType getType() { return type; }
    public long getCreatedAt() { return createdAt; }
    public long getExpiresAt() { return expiresAt; }
    public VoteStatus getStatus() { return status; }
    public void setStatus(VoteStatus s) { this.status = s; }
    public Map<UUID, Boolean> getVotes() { return votes; }
    public Map<UUID, Boolean> getEligibleVoters() { return eligibleVoters; }
    public boolean isPermanent() { return permanent; }
    public boolean isOutcomeApplied() { return outcomeApplied; }
    public void setOutcomeApplied(boolean b) { this.outcomeApplied = b; }
    public String getReason() { return reason; }
    public void setReason(String r) { this.reason = r; }
}

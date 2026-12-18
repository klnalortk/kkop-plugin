package com.kkop.domain;

import java.util.UUID;

public class PlayerIdentity {
    private final UUID uuid;
    private int rank;
    private boolean isOwner;
    private OwnerState ownerState;
    private long termStart;
    private long termEnd;
    private long noticeEnd;
    private boolean noticePermanent;
    private String customTag;
    private int impeachmentCount;
    /** 被架空前的原始 rank，用于解除架空时还原（D7：与 revokeOwner 行为保持一致） */
    private int originalRank = -1;
    /** 上次发起投票的时间戳，用于投票冷却（D2：防止新号/小号刷屏发起） */
    private long lastVoteAtMs = 0;

    public PlayerIdentity(UUID uuid) {
        this.uuid = uuid;
        this.rank = 0;
        this.ownerState = OwnerState.NORMAL;
    }

    public boolean isEffectiveOwner() {
        return isOwner && ownerState == OwnerState.NORMAL;
    }

    public boolean isPuppetOwner() {
        return ownerState == OwnerState.PUPPET;
    }

    public boolean isTermExpired() {
        return termEnd > 0 && System.currentTimeMillis() > termEnd;
    }

    public boolean isPermanent() {
        return isOwner && termEnd == 0;
    }

    public UUID getUuid() { return uuid; }
    public int getRank() { return rank; }
    public void setRank(int r) { this.rank = r; }
    public boolean isOwner() { return isOwner; }
    public void setOwner(boolean o) { this.isOwner = o; }
    public OwnerState getOwnerState() { return ownerState; }
    public void setOwnerState(OwnerState s) { this.ownerState = s; }
    public long getTermStart() { return termStart; }
    public void setTermStart(long t) { this.termStart = t; }
    public long getTermEnd() { return termEnd; }
    public long getNoticeEnd() { return noticeEnd; }
    public void setNoticeEnd(long t) { this.noticeEnd = t; }
    public boolean isNoticeFinished() { return noticeEnd > 0 && System.currentTimeMillis() >= noticeEnd; }
    public boolean isNoticePermanent() { return noticePermanent; }
    public void setNoticePermanent(boolean p) { this.noticePermanent = p; }
    public void setTermEnd(long t) { this.termEnd = t; }
    public String getCustomTag() { return customTag; }
    public void setCustomTag(String t) { this.customTag = t; }
    public long getLastVoteAtMs() { return lastVoteAtMs; }
    public void setLastVoteAtMs(long t) { this.lastVoteAtMs = t; }

    public int getOriginalRank() { return originalRank; }
    public void setOriginalRank(int r) { this.originalRank = r; }
    public boolean hasOriginalRank() { return originalRank >= 0; }

    public int getImpeachmentCount() { return impeachmentCount; }
    public void setImpeachmentCount(int c) { this.impeachmentCount = c; }
    public void incrementImpeachment() { this.impeachmentCount++; }
}

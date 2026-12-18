package com.kkop.domain;

import java.util.UUID;

public class TakeoverSession {
    private final UUID requester;
    private final String code;
    private final long createdAt;
    private final long expiresAt;
    private boolean verified;
    private long confirmExpiresAt;

    public TakeoverSession(UUID requester, String code, long createdAt, long expiresAt, boolean verified, long confirmExpiresAt) {
        this.requester = requester; this.code = code; this.createdAt = createdAt;
        this.expiresAt = expiresAt; this.verified = verified; this.confirmExpiresAt = confirmExpiresAt;
    }
    public UUID getRequester() { return requester; }
    public String getCode() { return code; }
    public long getExpiresAt() { return expiresAt; }
    public boolean isVerified() { return verified; }
    public void setVerified(boolean v) { this.verified = v; }
    public long getConfirmExpiresAt() { return confirmExpiresAt; }
    public void setConfirmExpiresAt(long t) { this.confirmExpiresAt = t; }
}

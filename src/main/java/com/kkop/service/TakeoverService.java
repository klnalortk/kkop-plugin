package com.kkop.service;

import com.kkop.KkopPlugin;
import com.kkop.domain.TakeoverSession;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 验证码接管服务。
 *
 * R1 修复：之前 sessions 是纯内存 HashMap，服务器重启后所有未使用的验证码失效，
 * 玩家只能重新 /kkop cc。现在持久化到 plugins/kkop/takeover.yml，重启后可继续使用。
 *
 * 安全说明：验证码以明文存盘。任何能读取该文件的人同样能直接改 players.json
 * 给自己服主，因此风险等价；若仍不放心，可将 security.persist-takeover-sessions 设为 false。
 */
public class TakeoverService {
    private final KkopPlugin plugin;
    private final Map<UUID, TakeoverSession> sessions = new HashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final File storeFile;

    public TakeoverService(KkopPlugin plugin) {
        this.plugin = plugin;
        this.storeFile = new File(plugin.getDataFolder(), "takeover.yml");
        loadSessions();
    }

    public String generateCode(UUID requester) {
        cleanupExpired();
        String code = String.format("%06d", random.nextInt(1_000_000));
        long now = System.currentTimeMillis();
        sessions.put(requester, new TakeoverSession(
            requester, code, now, now + plugin.getCooldownManager().getCodeValidity(), false, 0));
        saveSessions();
        plugin.getLogger().info("[Kkop] \u73a9\u5bb6 " + requester + " \u8bf7\u6c42\u4e86\u63a5\u7ba1\u9a8c\u8bc1\u7801");
        return code;
    }

    public boolean verifyCode(UUID requester, String code) {
        cleanupExpired();
        TakeoverSession s = sessions.get(requester);
        if (s == null) return false;
        if (System.currentTimeMillis() > s.getExpiresAt()) { sessions.remove(requester); saveSessions(); return false; }
        if (!s.getCode().equals(code)) return false;
        s.setVerified(true);
        // 验证成功后，会话的有效期从"验证码有效期"切换为"确认窗口"，
        // 后续过期判断应基于 confirmExpiresAt（见 isExpired）。
        s.setConfirmExpiresAt(System.currentTimeMillis() + plugin.getCooldownManager().getConfirmWindow());
        saveSessions();
        return true;
    }

    public boolean confirmTakeover(UUID requester) {
        TakeoverSession s = sessions.get(requester);
        if (s == null || !s.isVerified()) { return false; }
        if (System.currentTimeMillis() > s.getConfirmExpiresAt()) {
            sessions.remove(requester);
            saveSessions();
            return false;
        }
        sessions.remove(requester);
        saveSessions();
        return true;
    }

    public void cancel(UUID requester) { sessions.remove(requester); saveSessions(); }

    /**
     * 是否已通过验证码验证且仍在确认窗口内。
     * 修复：之前只判断 isVerified，不检查确认窗口是否过期，
     * 导致 /kkopfet confirm 在窗口过期后仍会走到 confirmTakeover，
     * 玩家只看到"确认窗口已超时"却不知道自己早就该重新申请。
     */
    public boolean isVerified(UUID requester) {
        TakeoverSession s = sessions.get(requester);
        return s != null && s.isVerified() && System.currentTimeMillis() <= s.getConfirmExpiresAt();
    }

    /** 取会话剩余有效毫秒数（已验证=确认窗口剩余，未验证=验证码剩余），无会话返回 0 */
    public long remainingMs(UUID requester) {
        TakeoverSession s = sessions.get(requester);
        if (s == null) return 0;
        long deadline = s.isVerified() ? s.getConfirmExpiresAt() : s.getExpiresAt();
        long left = deadline - System.currentTimeMillis();
        return Math.max(0, left);
    }

    public boolean hasSession(UUID requester) { return sessions.containsKey(requester); }

    /**
     * 清理过期会话。
     *
     * 修复：之前只看 code 的 expiresAt，
     * 会在玩家已验证、正等待 confirm 期间把会话误删 ——
     * 表现为"刚输完验证码，马上 confirm 却说没验证过"。
     * 现在已验证的会话以 confirmExpiresAt 为准。
     */
    private void cleanupExpired() {
        long now = System.currentTimeMillis();
        boolean removed = sessions.entrySet().removeIf(e -> {
            TakeoverSession s = e.getValue();
            long deadline = s.isVerified() ? s.getConfirmExpiresAt() : s.getExpiresAt();
            return now > deadline;
        });
        if (removed) saveSessions();
    }

    /* ==================== R1：持久化 ==================== */

    private boolean persistEnabled() {
        return plugin.getConfig().getBoolean("security.persist-takeover-sessions", true);
    }

    private void saveSessions() {
        if (!persistEnabled()) return;
        YamlConfiguration y = new YamlConfiguration();
        for (TakeoverSession s : sessions.values()) {
            String k = s.getRequester().toString();
            y.set(k + ".code", s.getCode());
            y.set(k + ".expiresAt", s.getExpiresAt());
            y.set(k + ".verified", s.isVerified());
            y.set(k + ".confirmExpiresAt", s.getConfirmExpiresAt());
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            y.save(storeFile);
        } catch (IOException e) {
            plugin.getLogger().warning("[Kkop] \u4fdd\u5b58 takeover.yml \u5931\u8d25: " + e.getMessage());
        }
    }

    private void loadSessions() {
        if (!persistEnabled() || !storeFile.exists()) return;
        try {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(storeFile);
            long now = System.currentTimeMillis();
            for (String key : y.getKeys(false)) {
                UUID uuid;
                try { uuid = UUID.fromString(key); } catch (IllegalArgumentException e) { continue; }
                String code = y.getString(key + ".code", "");
                long expiresAt = y.getLong(key + ".expiresAt", 0L);
                boolean verified = y.getBoolean(key + ".verified", false);
                long confirmExpiresAt = y.getLong(key + ".confirmExpiresAt", 0L);
                if (code.isEmpty() || expiresAt <= 0) continue;
                // 恢复时同样按"已验证看确认窗口、未验证看验证码有效期"丢弃过期项
                long deadline = verified ? confirmExpiresAt : expiresAt;
                if (deadline <= 0 || now > deadline) continue;
                sessions.put(uuid, new TakeoverSession(uuid, code, now, expiresAt, verified, confirmExpiresAt));
            }
            if (!sessions.isEmpty()) {
                plugin.getLogger().info("[Kkop] \u5df2\u6062\u590d " + sessions.size() + " \u4e2a\u63a5\u7ba1\u4f1a\u8bdd\uff08\u91cd\u542f\u540e\u9a8c\u8bc1\u7801\u4ecd\u53ef\u7528\uff09");
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[Kkop] \u8bfb\u53d6 takeover.yml \u5931\u8d25: " + e.getMessage());
        }
    }
}

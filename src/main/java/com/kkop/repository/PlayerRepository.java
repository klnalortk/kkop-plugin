package com.kkop.repository;

import com.google.gson.*;
import com.kkop.KkopPlugin;
import com.kkop.domain.OwnerState;
import com.kkop.domain.PlayerIdentity;
import com.kkop.domain.VoteSession;
import com.kkop.domain.VoteStatus;
import com.kkop.domain.VoteType;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class PlayerRepository {
    private final KkopPlugin plugin;
    private final Path dataFolder;
    private final Path playersFile;
    private final Path votesFile;
    private final Map<UUID, PlayerIdentity> identities = new ConcurrentHashMap<>();
    private final Map<String, VoteSession> voteSessions = new ConcurrentHashMap<>();
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    /** R4：脏标记集合，避免每次 setRank 都全量重写 players.json */
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();

    public PlayerRepository(KkopPlugin plugin) {
        this.plugin = plugin;
        this.dataFolder = plugin.getDataFolder().toPath();
        this.playersFile = dataFolder.resolve("players.json");
        this.votesFile = dataFolder.resolve("votes.json");
        loadAll();
        loadVotes();
    }

    public PlayerIdentity loadIdentity(UUID uuid) {
        return identities.computeIfAbsent(uuid, PlayerIdentity::new);
    }

    /** R3：暴露全部已知身份（含离线），供任期巡检使用 */
    public Collection<PlayerIdentity> getAllIdentities() {
        return identities.values();
    }

    /**
     * R4 修复：之前每次 setRank 都直接 saveAll() 全量重写 players.json，
     * 玩家多时频繁改权限会有明显 IO 开销。
     * 现在只打脏标记，由后台任务周期性 flush；插件关闭时强制全量落盘。
     */
    public void savePlayer(UUID uuid) {
        dirty.add(uuid);
    }

    /** 立即落盘（关键操作后调用，例如授予/剥夺服主） */
    public void flushNow() {
        saveAllInternal();
    }

    /** 是否有待写入的改动 */
    public boolean hasDirty() { return !dirty.isEmpty(); }

    private org.bukkit.scheduler.BukkitTask autoFlushTask;

    /**
     * 启动周期性落盘任务。
     * v5.2.0：可重复调用（先取消旧任务），供 /kkop reload 按新配置调整间隔。
     */
    public void startAutoFlush(KkopPlugin plugin, long intervalTicks) {
        if (autoFlushTask != null) {
            try { autoFlushTask.cancel(); } catch (Exception ignored) { }
        }
        autoFlushTask = new BukkitRunnable() {
            @Override
            public void run() {
                if (hasDirty()) flushNow();
            }
        }.runTaskTimer(plugin, intervalTicks, intervalTicks);
    }

    /** 全量保存（onDisable / 强制 flush 时调用） */
    public void saveAll() {
        saveAllInternal();
        saveVotes();
    }

    private void saveAllInternal() {
        lock.writeLock().lock();
        try {
            Files.createDirectories(dataFolder);
            JsonObject root = new JsonObject();
            for (Map.Entry<UUID, PlayerIdentity> e : identities.entrySet()) {
                JsonObject obj = new JsonObject();
                PlayerIdentity id = e.getValue();
                obj.addProperty("rank", id.getRank());
                obj.addProperty("isOwner", id.isOwner());
                obj.addProperty("ownerState", id.getOwnerState().name());
                obj.addProperty("termStart", id.getTermStart());
                obj.addProperty("termEnd", id.getTermEnd());
                obj.addProperty("noticeEnd", id.getNoticeEnd());
                obj.addProperty("noticePermanent", id.isNoticePermanent());
                obj.addProperty("customTag", id.getCustomTag());
                obj.addProperty("impeachmentCount", id.getImpeachmentCount());
                // D7：架空前的原始 rank，解除架空时用于还原
                obj.addProperty("originalRank", id.getOriginalRank());
                obj.addProperty("lastVoteAtMs", id.getLastVoteAtMs());
                root.add(e.getKey().toString(), obj);
            }
            // 原子保存 players.json
            Path tmp = playersFile.resolveSibling("players.json.tmp");
            Files.write(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(root).getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, playersFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            dirty.clear();
        } catch (Exception e) {
            plugin.getLogger().warning("[Kkop] saveAll failed: " + e.getMessage());
            e.printStackTrace();
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void loadAll() {
        try {
            if (Files.exists(playersFile)) {
                JsonObject root = JsonParser.parseReader(Files.newBufferedReader(playersFile, StandardCharsets.UTF_8)).getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                    UUID uuid = UUID.fromString(e.getKey());
                    JsonObject obj = e.getValue().getAsJsonObject();
                    PlayerIdentity id = new PlayerIdentity(uuid);
                    id.setRank(obj.has("rank") ? obj.get("rank").getAsInt() : 0);
                    id.setOwner(obj.has("isOwner") ? obj.get("isOwner").getAsBoolean() : false);
                    id.setOwnerState(obj.has("ownerState") ? OwnerState.valueOf(obj.get("ownerState").getAsString()) : OwnerState.NORMAL);
                    id.setTermStart(obj.has("termStart") ? obj.get("termStart").getAsLong() : 0);
                    if (obj.has("noticeEnd")) id.setNoticeEnd(obj.get("noticeEnd").getAsLong());
                    if (obj.has("noticePermanent")) id.setNoticePermanent(obj.get("noticePermanent").getAsBoolean());
                    id.setTermEnd(obj.has("termEnd") ? obj.get("termEnd").getAsLong() : 0);
                    id.setCustomTag(obj.has("customTag") ? obj.get("customTag").getAsString() : null);
                    id.setImpeachmentCount(obj.has("impeachmentCount") ? obj.get("impeachmentCount").getAsInt() : 0);
                    if (obj.has("originalRank")) id.setOriginalRank(obj.get("originalRank").getAsInt());
                    if (obj.has("lastVoteAtMs")) id.setLastVoteAtMs(obj.get("lastVoteAtMs").getAsLong());
                    identities.put(uuid, id);
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[Kkop] loadAll failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /* ========== Vote ========== */

    public void addVoteSession(VoteSession session) { voteSessions.put(session.getId(), session); }
    public VoteSession getVoteSession(String id) { return voteSessions.get(id); }
    public Collection<VoteSession> getAllVoteSessions() { return voteSessions.values(); }

    public void saveVotes() {
        lock.writeLock().lock();
        try {
            Files.createDirectories(dataFolder);
            JsonArray arr = new JsonArray();
            for (VoteSession s : voteSessions.values()) {
                JsonObject obj = new JsonObject();
                obj.addProperty("id", s.getId());
                obj.addProperty("requester", s.getRequester().toString());
                obj.addProperty("type", s.getType().name());
                obj.addProperty("createdAt", s.getCreatedAt());
                obj.addProperty("expiresAt", s.getExpiresAt());
                obj.addProperty("status", s.getStatus().name());
                obj.addProperty("permanent", s.isPermanent());
                obj.addProperty("outcomeApplied", s.isOutcomeApplied());
                if (s.getReason() != null) obj.addProperty("reason", s.getReason());
                JsonObject votesObj = new JsonObject();
                for (Map.Entry<UUID, Boolean> e : s.getVotes().entrySet()) {
                    votesObj.addProperty(e.getKey().toString(), e.getValue());
                }
                obj.add("votes", votesObj);
                // B2：eligibleVoters 必须持久化，否则重启后资格表为空
                JsonObject eligObj = new JsonObject();
                for (Map.Entry<UUID, Boolean> e : s.getEligibleVoters().entrySet()) {
                    eligObj.addProperty(e.getKey().toString(), e.getValue());
                }
                obj.add("eligibleVoters", eligObj);
                arr.add(obj);
            }
            Path tmp = votesFile.resolveSibling("votes.json.tmp");
            Files.write(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(arr).getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, votesFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            plugin.getLogger().warning("[Kkop] saveVotes failed: " + e.getMessage());
            e.printStackTrace();
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void loadVotes() {
        try {
            if (Files.exists(votesFile)) {
                JsonArray arr = JsonParser.parseReader(Files.newBufferedReader(votesFile, StandardCharsets.UTF_8)).getAsJsonArray();
                for (JsonElement el : arr) {
                    JsonObject obj = el.getAsJsonObject();
                    VoteSession s = new VoteSession(
                        obj.get("id").getAsString(),
                        UUID.fromString(obj.get("requester").getAsString()),
                        VoteType.valueOf(obj.get("type").getAsString()),
                        obj.get("createdAt").getAsLong(),
                        obj.get("expiresAt").getAsLong(),
                        VoteStatus.valueOf(obj.get("status").getAsString()),
                        null,
                        obj.has("permanent") && obj.get("permanent").getAsBoolean(),
                        obj.has("reason") ? obj.get("reason").getAsString() : null
                    );
                    if (obj.has("votes")) {
                        JsonObject votesObj = obj.getAsJsonObject("votes");
                        for (Map.Entry<String, JsonElement> e : votesObj.entrySet()) {
                            s.getVotes().put(UUID.fromString(e.getKey()), e.getValue().getAsBoolean());
                        }
                    }
                    if (obj.has("eligibleVoters")) {
                        JsonObject eligObj = obj.getAsJsonObject("eligibleVoters");
                        for (Map.Entry<String, JsonElement> e : eligObj.entrySet()) {
                            s.getEligibleVoters().put(UUID.fromString(e.getKey()), e.getValue().getAsBoolean());
                        }
                    }
                    if (obj.has("outcomeApplied")) {
                        s.setOutcomeApplied(obj.get("outcomeApplied").getAsBoolean());
                    }
                    if (s.getStatus() == VoteStatus.PENDING && System.currentTimeMillis() > s.getExpiresAt()) {
                        s.setStatus(VoteStatus.EXPIRED);
                    }
                    voteSessions.put(s.getId(), s);
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[Kkop] loadVotes failed: " + e.getMessage());
            e.printStackTrace();
        }
    }
}

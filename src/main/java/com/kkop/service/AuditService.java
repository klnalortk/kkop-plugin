package com.kkop.service;

import com.kkop.KkopPlugin;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 审计日志。
 *
 * 补全：
 * - 启动时按大小自动轮转（避免 audit.log 无限增长）
 * - 提供查询接口 tail() / search()，供 /kkopaudit 命令使用
 * - 写入改为追加模式 + 显式 UTF-8，避免 platforms 默认编码导致中文乱码
 */
public class AuditService {
    private final Plugin plugin;
    private final File auditFile;
    private final File dataFolder;
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    private final SimpleDateFormat fileSdf = new SimpleDateFormat("yyyyMMdd-HHmmss");

    /** 超过该大小则轮转（默认 2 MB） */
    private static final long MAX_BYTES = 2L * 1024 * 1024;
    /** 保留的历史文件数量 */
    private static final int MAX_BACKUPS = 5;

    public AuditService(KkopPlugin plugin) {
        this.plugin = plugin;
        this.dataFolder = plugin.getDataFolder();
        this.auditFile = new File(dataFolder, "audit.log");
        try {
            if (!dataFolder.exists() && !dataFolder.mkdirs()) {
                plugin.getLogger().warning("[Kkop] \u65e0\u6cd5\u521b\u5efa\u6570\u636e\u76ee\u5f55");
            }
            if (!auditFile.exists()) auditFile.createNewFile();
            rotateIfNeeded();
        } catch (IOException e) {
            plugin.getLogger().warning("[Kkop] \u521b\u5efa audit.log \u5931\u8d25: " + e.getMessage());
        }
    }

    public void log(UUID actor, String action, UUID target, String details) {
        String line = String.format("[%s] %s | %s -> %s | %s%n",
            sdf.format(new Date()), actor != null ? actor.toString() : "CONSOLE",
            action, target != null ? target.toString() : "-",
            details == null ? "" : details);
        try (java.io.OutputStreamWriter w = new java.io.OutputStreamWriter(
                new java.io.FileOutputStream(auditFile, true), StandardCharsets.UTF_8)) {
            w.write(line);
        } catch (IOException e) {
            plugin.getLogger().warning("[Kkop] \u5199\u5165 audit.log \u5931\u8d25: " + e.getMessage());
        }
    }

    /** 取最后 n 行（按时间倒序，最新的在前） */
    public List<String> tail(int n) {
        try {
            if (!auditFile.exists()) return new ArrayList<>();
            List<String> all = Files.readAllLines(auditFile.toPath(), StandardCharsets.UTF_8);
            int from = Math.max(0, all.size() - n);
            List<String> sub = new ArrayList<>(all.subList(from, all.size()));
            java.util.Collections.reverse(sub);
            return sub;
        } catch (IOException e) {
            plugin.getLogger().warning("[Kkop] \u8bfb\u53d6 audit.log \u5931\u8d25: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /** 按关键字过滤（忽略大小写），返回最后 n 条匹配 */
    public List<String> search(String keyword, int n) {
        String kw = keyword.toLowerCase();
        try {
            if (!auditFile.exists()) return new ArrayList<>();
            try (Stream<String> st = Files.lines(auditFile.toPath(), StandardCharsets.UTF_8)) {
                List<String> hit = st.filter(l -> l.toLowerCase().contains(kw)).collect(Collectors.toList());
                int from = Math.max(0, hit.size() - n);
                List<String> sub = new ArrayList<>(hit.subList(from, hit.size()));
                java.util.Collections.reverse(sub);
                return sub;
            }
        } catch (IOException e) {
            plugin.getLogger().warning("[Kkop] \u641c\u7d22 audit.log \u5931\u8d25: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    public long sizeBytes() { return auditFile.exists() ? auditFile.length() : 0; }

    /** 手动触发轮转 */
    public boolean rotate() {
        if (!auditFile.exists() || auditFile.length() == 0) return false;
        File backup = new File(dataFolder, "audit-" + fileSdf.format(new Date()) + ".log");
        boolean ok = auditFile.renameTo(backup);
        if (ok) {
            try { auditFile.createNewFile(); } catch (IOException ignored) { }
            purgeOldBackups();
            plugin.getLogger().info("[Kkop] \u5ba1\u8ba1\u65e5\u5fd7\u5df2\u8f6e\u8f6c: " + backup.getName());
        }
        return ok;
    }

    private void rotateIfNeeded() {
        if (auditFile.exists() && auditFile.length() > MAX_BYTES) rotate();
    }

    /** 只保留最近 MAX_BACKUPS 个备份 */
    private void purgeOldBackups() {
        File[] files = dataFolder.listFiles((d, n) -> n.startsWith("audit-") && n.endsWith(".log"));
        if (files == null || files.length <= MAX_BACKUPS) return;
        List<File> sorted = new ArrayList<>(java.util.Arrays.asList(files));
        sorted.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        int excess = sorted.size() - MAX_BACKUPS;
        for (int i = 0; i < excess; i++) {
            if (!sorted.get(i).delete()) {
                plugin.getLogger().warning("[Kkop] \u65e7\u5ba1\u8ba1\u65e5\u5fd7\u5220\u9664\u5931\u8d25: " + sorted.get(i).getName());
            }
        }
    }
}

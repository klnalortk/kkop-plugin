package com.kkop.service;

import com.kkop.KkopPlugin;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public class CooldownManager {
    private final KkopPlugin plugin;

    public CooldownManager(KkopPlugin plugin) {
        this.plugin = plugin;
        FileConfiguration c = plugin.getConfig();
        if (!c.isConfigurationSection("cooldown")) {
            c.createSection("cooldown");
            setIfAbsent("cooldown.impeach_ms", 259200000L);
            setIfAbsent("cooldown.takeover_ms", 259200000L);
            setIfAbsent("cooldown.code_validity_ms", 60000L);
            setIfAbsent("cooldown.confirm_window_ms", 300000L);
            setIfAbsent("cooldown.public_notice_ms", 259200000L);
            setIfAbsent("cooldown.admin_duration_ms", 259200000L);
            setIfAbsent("cooldown.owner_duration_ms", 259200000L);
            plugin.saveConfig();
        }
    }

    private void setIfAbsent(String path, long val) { if (!plugin.getConfig().isSet(path)) plugin.getConfig().set(path, val); }

    public static long parseToMs(String input) {
        if (input == null || input.length() < 2) return -1;
        try {
            long num = Long.parseLong(input.substring(0, input.length() - 1));
            switch (input.charAt(input.length() - 1)) {
                case 's': return num * 1000L;
                case 'f': return num * 60000L;
                case 't': return num * 3600000L;
                case 'd': return num * 86400000L;
                default: return -1;
            }
        } catch (NumberFormatException e) { return -1; }
    }

    public static String human(long ms) {
        if (ms < 60000) return (ms / 1000) + "\u79d2";
        if (ms < 3600000) return (ms / 60000) + "\u5206";
        if (ms < 86400000) return (ms / 3600000) + "\u65f6";
        return (ms / 86400000) + "\u5929";
    }

    public long getImpeachCooldown() { return plugin.getConfig().getLong("cooldown.impeach_ms", 259200000L); }
    public long getTakeoverCooldown() { return plugin.getConfig().getLong("cooldown.takeover_ms", 259200000L); }
    public long getCodeValidity() { return plugin.getConfig().getLong("cooldown.code_validity_ms", 60000L); }
    public long getConfirmWindow() { return plugin.getConfig().getLong("cooldown.confirm_window_ms", 300000L); }
    public long getPublicNotice() { return plugin.getConfig().getLong("cooldown.public_notice_ms", 259200000L); }
    public long getAdminDuration() { return plugin.getConfig().getLong("cooldown.admin_duration_ms", 259200000L); }
    public long getOwnerDuration() { return plugin.getConfig().getLong("cooldown.owner_duration_ms", 259200000L); }

    /**
     * 冷却项别名 → 真实配置键。
     *
     * 修复：KkhupCommand 用的是短名（notice / admin / owner），
     * 而配置里的键是 public_notice_ms / admin_duration_ms / owner_duration_ms，
     * 直接拼 "cooldown." + key + "_ms" 会得到不存在的路径，
     * isSet() 返回 false → 命令永远失败且只提示"未知项目"。
     */
    private static final Map<String, String> KEY_ALIAS = new HashMap<>();
    static {
        KEY_ALIAS.put("impeach", "impeach_ms");
        KEY_ALIAS.put("takeover", "takeover_ms");
        KEY_ALIAS.put("code", "code_validity_ms");
        KEY_ALIAS.put("confirm", "confirm_window_ms");
        KEY_ALIAS.put("notice", "public_notice_ms");
        KEY_ALIAS.put("public_notice", "public_notice_ms");
        KEY_ALIAS.put("admin", "admin_duration_ms");
        KEY_ALIAS.put("owner", "owner_duration_ms");
    }

    /** 返回所有可设置项的名称（供帮助信息用） */
    public static Collection<String> getKeys() {
        return new ArrayList<>(KEY_ALIAS.keySet());
    }

    public boolean setCooldown(String key, long ms) {
        String suffix = KEY_ALIAS.get(key.toLowerCase());
        if (suffix == null) return false;
        String path = "cooldown." + suffix;
        plugin.getConfig().set(path, ms);
        plugin.saveConfig();
        return true;
    }
}

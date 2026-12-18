package com.kkop.util;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 玩家查找工具。
 *
 * v5.1.0 重写：统一"在线优先、离线兜底"的解析策略。
 *
 * 之前各命令混用 Bukkit.getPlayer(name)（只认在线）和 getOfflinePlayer(name)，
 * 导致同一个插件里有的命令能操作离线玩家、有的不能，行为很不一致。
 * 统一走这里后，凡是"改数据"的命令都能对离线玩家生效 ——
 * 因为 v5.0.0 起玩家上线会强制收敛权限（stripOp + applyRank），
 * 离线改完档位，一上线就自动生效。
 */
public class PlayerLookup {

    /**
     * 按名字解析 UUID。在线优先，其次离线。
     * 注意：从未进过服的名字 getOfflinePlayer 也会返回对象，
     *      需要配合 hasPlayedBefore / getName 判断。
     */
    public static UUID getUUID(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        OfflinePlayer off = Bukkit.getOfflinePlayer(name);
        return off != null ? off.getUniqueId() : null;
    }

    /**
     * 严格解析：确认该名字确实存在（进过服或当前在线）。
     * 返回 null 表示"查无此人"，调用方应给出明确的错误提示。
     */
    public static OfflinePlayer resolve(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer off = Bukkit.getOfflinePlayer(name);
        // getName()==null 或从未进过服 → 视为不存在
        if (off == null || off.getName() == null) return null;
        if (!off.hasPlayedBefore() && !off.isOnline()) return null;
        return off;
    }

    /** 显示名（离线也能拿到） */
    public static String displayName(OfflinePlayer off) {
        if (off == null) return "未知";
        String n = off.getName();
        return n != null ? n : (off.getUniqueId() != null ? off.getUniqueId().toString().substring(0, 8) : "未知");
    }

    /** 取在线玩家（离线返回 null） */
    public static Player getOnlinePlayer(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        return Bukkit.getPlayerExact(name);
    }

    /** 是否在线 */
    public static boolean isOnline(UUID uuid) {
        return uuid != null && Bukkit.getPlayer(uuid) != null;
    }

    /** 在线玩家名字列表（用于 Tab 补全与提示） */
    public static List<String> onlineNames() {
        List<String> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        return out;
    }
}

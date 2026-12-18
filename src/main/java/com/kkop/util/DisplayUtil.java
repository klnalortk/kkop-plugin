package com.kkop.util;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

/**
 * 玩家显示名（聊天前缀 + Tab 列表）的统一刷新入口。
 *
 * 之前只有 PlayerListener.onJoin 会更新显示，
 * 导致 /kkTBF 改标签、被架空、升/降权之后，
 * 聊天前缀和 Tab 列表仍然是旧的样子，必须重进服务器才生效。
 *
 * 现在所有会改变"显示相关身份"的操作都调用 refresh()。
 */
public class DisplayUtil {

    private final KkopPlugin plugin;

    public DisplayUtil(KkopPlugin plugin) { this.plugin = plugin; }

    /** 即时刷新某玩家的聊天前缀与 Tab 列表显示 */
    public void refresh(Player p) {
        if (p == null || !p.isOnline()) return;
        PlayerIdentity id = plugin.getIdentityService().resolve(p.getUniqueId());
        String tag = buildTag(id);
        if (tag != null) {
            p.setPlayerListName(tag + ChatColor.WHITE + " " + p.getName());
        } else {
            p.setPlayerListName(p.getName());
        }
    }

    /** 刷新所有在线玩家 */
    public void refreshAll() {
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            refresh(p);
        }
    }

    /** 构造显示标签，无标签返回 null */
    public String buildTag(PlayerIdentity id) {
        if (id == null) return null;
        if (id.getCustomTag() != null && !id.getCustomTag().isEmpty()) {
            return ChatColor.LIGHT_PURPLE + "[" + id.getCustomTag() + "]";
        }
        if (id.isPuppetOwner()) {
            return ChatColor.LIGHT_PURPLE + "[\u88ab\u63a7\u5236\u4f4f\u7684\u7b28\u670d\u4e3b\u55b5]";
        }
        if (id.isEffectiveOwner()) {
            return ChatColor.GOLD + "[\u670d\u4e3b]";
        }
        if (id.getRank() == 3) {
            return ChatColor.LIGHT_PURPLE + "[\u9ad8\u9636\u840c\u59b9]";
        }
        return null;
    }
}

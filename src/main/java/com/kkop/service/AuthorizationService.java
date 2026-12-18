package com.kkop.service;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class AuthorizationService {
    private final KkopPlugin plugin;

    public AuthorizationService(KkopPlugin plugin) { this.plugin = plugin; }

    public boolean canExecute(Player player, String command) {
        PlayerIdentity identity = plugin.getIdentityService().resolve(player.getUniqueId());

        if (identity.isEffectiveOwner()) return true;

        if (identity.isPuppetOwner()) {
            if (isPuppetDenied(command)) return false;
            return plugin.getPermissionManager().hasPermission(3, command);
        }

        return plugin.getPermissionManager().hasPermission(identity.getRank(), command);
    }

    public boolean isOwnerOrAbove(Player player) {
        return plugin.getIdentityService().resolve(player.getUniqueId()).isEffectiveOwner();
    }

    /** 是否为笨服主（傀儡服主）状态 */
    public boolean isPuppetOwner(Player player) {
        return plugin.getIdentityService().resolve(player.getUniqueId()).isPuppetOwner();
    }

    /**
     * 服务器上是否"存在"有效服主（含离线）。
     *
     * v5.0.2 新增：用于防死锁。
     * v5.0.0 把 kkop.manage 的 default 从 op 改成 false 之后，如果服务器里
     * 从来没有通过 /kklctpop 授予过有效服主，就会出现：
     *   - 所有管理命令要 kkop.manage → 全被 Bukkit 静默拒绝
     *   - /op 又被 block-op-commands 拦住（因为谁都不是有效服主）
     *   → 彻底锁死，谁都救不回来。
     */
    public boolean hasAnyEffectiveOwner() {
        for (com.kkop.domain.PlayerIdentity id : plugin.getRepository().getAllIdentities()) {
            if (id.isEffectiveOwner()) return true;
        }
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (plugin.getIdentityService().resolve(p.getUniqueId()).isEffectiveOwner()) return true;
        }
        return false;
    }

    /**
     * 统一管理命令的执行资格判定（v5.0.2）。
     *
     * 相对直接用 isOwnerOrAbove 多了两条逃生通道：
     *   1) 控制台永远放行 —— 后台是最高权限，也是最后的恢复手段
     *   2) 服务器上不存在任何有效服主时，OP 玩家可以自救
     *      （否则会出现"谁都没法授权"的死锁）
     */
    public boolean canManage(org.bukkit.command.CommandSender sender) {
        if (sender == null) return false;
        if (!(sender instanceof Player)) return true;          // 控制台
        Player p = (Player) sender;
        if (isOwnerOrAbove(p)) return true;
        // 防死锁：还没有任何有效服主时，允许 OP 先行操作
        if (!hasAnyEffectiveOwner() && p.isOp()) return true;
        return false;
    }

    /** v5.0.2：给玩家一条明确的"为什么没权限"提示，而不是干巴巴一句"权限不足" */
    public String denyReason(Player p) {
        if (isOwnerOrAbove(p)) return null;
        if (!hasAnyEffectiveOwner()) {
            return "\u00a7c\u670d\u52a1\u5668\u5c1a\u672a\u8bbe\u7f6e\u6709\u6548\u670d\u4e3b\uff01\u00a7e\u8bf7\u5728\u540e\u53f0\u6267\u884c kklctpop <\u4f60\u7684\u540d\u5b57>";
        }
        if (p.isOp()) {
            return "\u00a7c\u4f60\u662f\u670d\u52a1\u5668 OP\uff0c\u4f46\u4e0d\u662f KKOP \u6709\u6548\u670d\u4e3b\u3002\u00a7e\u8bf7\u540e\u53f0\u6267\u884c kklctpop <\u540d\u5b57> \u6388\u6743";
        }
        return "\u00a7c\u6743\u9650\u4e0d\u8db3\uff01\u4ec5 KKOP \u6709\u6548\u670d\u4e3b\u53ef\u7528\u3002";
    }

    private boolean isPuppetDenied(String cmd) {
        List<String> denied = plugin.getConfig().getStringList("authorization.puppet-denied");
        return denied != null && denied.stream().anyMatch(d -> d.equalsIgnoreCase(cmd));
    }
}

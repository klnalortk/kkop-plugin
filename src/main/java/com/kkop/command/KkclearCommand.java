package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * 统一去权命令 /kkclear。
 *
 * 存在的理由：原有去权途径有两个硬伤
 *   1) /kkopop / deop / kkdeop 都只认在线玩家，人一离线就没法撤权；
 *   2) RoleService.restoreFromPuppet（解除架空并还原原档位）压根没有命令入口。
 *
 * 本命令补齐这两点，并且支持离线目标 —— 因为 v5.0.0 起登录时会强制收敛
 * （stripOp + enforceNoOp），所以离线改档位后，玩家一上线权限就自动失效。
 *
 * 用法：
 *   /kkclear <玩家>            完全清除（去服主 + rank0 + 去OP + 解架空 + 清标签）
 *   /kkclear <玩家> rank <0-3> 只把档位设为 N（含去 OP）
 *   /kkclear <玩家> owner      只撤销服主身份（保留当前 rank）
 *   /kkclear <玩家> puppet     只解除架空，还原到架空前的档位
 *   /kkclear <玩家> tag        只清除自定义标签
 */
public class KkclearCommand implements CommandExecutor {

    private final KkopPlugin plugin;

    public KkclearCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        // 权限：控制台 → 有效服主 → 无服主时的 OP 自救（防死锁）
        if (!plugin.getAuthorizationService().canManage(sender)) {
            sender.sendMessage(plugin.getAuthorizationService().denyReason((Player) sender));
            return true;
        }

        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        // 支持离线玩家：这是本命令相对 /deop /kkdeop 的关键改进
        OfflinePlayer off = Bukkit.getOfflinePlayer(args[0]);
        if (off.getName() == null) {
            sender.sendMessage(ChatColor.RED + "未知玩家: " + args[0]);
            return true;
        }
        UUID uuid = off.getUniqueId();
        PlayerIdentity id = plugin.getIdentityService().resolve(uuid);
        String name = off.getName();

        String mode = args.length >= 2 ? args[1].toLowerCase() : "all";

        switch (mode) {
            case "all":
                // 顺序敏感：先解架空（会还原档位），再撤服主，最后统一归零
                if (id.isPuppetOwner()) {
                    plugin.getRoleService().restoreFromPuppet(uuid, null);
                }
                if (id.isOwner()) {
                    plugin.getRoleService().revokeOwner(uuid, null);
                }
                if (id.getCustomTag() != null && !id.getCustomTag().isEmpty()) {
                    id.setCustomTag(null);
                }
                plugin.getRoleService().setRank(uuid, 0, null);
                stripIfOnline(uuid, name);
                plugin.getRepository().flushNow();
                sender.sendMessage(ChatColor.GREEN + "已完全清除 " + name + " 的所有 KKOP 权限（rank0 / 非服主 / 已去 OP）。");
                plugin.getNotifier().console("完全去权: " + name + "，操作者 " + sender.getName());
                break;

            case "rank": {
                if (args.length < 3) { sender.sendMessage(ChatColor.RED + "用法: /kkclear <玩家> rank <0-3>"); return true; }
                int r;
                try { r = Integer.parseInt(args[2]); }
                catch (NumberFormatException e) { sender.sendMessage(ChatColor.RED + "档位必须是 0-3 的数字。"); return true; }
                if (r < 0 || r > 3) { sender.sendMessage(ChatColor.RED + "档位必须是 0-3。"); return true; }
                plugin.getRoleService().setRank(uuid, r, null);
                stripIfOnline(uuid, name);
                plugin.getRepository().flushNow();
                sender.sendMessage(ChatColor.GREEN + "已将 " + name + " 的档位设为 rank " + r + "。");
                plugin.getNotifier().console("设置档位: " + name + " -> rank " + r + "，操作者 " + sender.getName());
                break;
            }

            case "owner":
                if (!id.isOwner()) { sender.sendMessage(ChatColor.YELLOW + name + " 本来就不是服主。"); return true; }
                plugin.getRoleService().revokeOwner(uuid, null);
                stripIfOnline(uuid, name);
                plugin.getRepository().flushNow();
                sender.sendMessage(ChatColor.GREEN + "已撤销 " + name + " 的服主身份（保留 rank " + id.getRank() + "）。");
                plugin.getNotifier().console("撤销服主: " + name + "，操作者 " + sender.getName());
                break;

            case "puppet":
                if (!id.isPuppetOwner()) { sender.sendMessage(ChatColor.YELLOW + name + " 当前不是笨服主。"); return true; }
                plugin.getRoleService().restoreFromPuppet(uuid, null);
                plugin.getRepository().flushNow();
                sender.sendMessage(ChatColor.GREEN + "已解除 " + name + " 的架空状态，还原到 rank " + id.getRank() + "。");
                plugin.getNotifier().console("解除架空: " + name + "，操作者 " + sender.getName());
                break;

            case "tag":
                if (id.getCustomTag() == null || id.getCustomTag().isEmpty()) {
                    sender.sendMessage(ChatColor.YELLOW + name + " 没有自定义标签。");
                    return true;
                }
                id.setCustomTag(null);
                plugin.getRepository().flushNow();
                Player tp = Bukkit.getPlayer(uuid);
                if (tp != null) plugin.getDisplayUtil().refresh(tp);
                sender.sendMessage(ChatColor.GREEN + "已清除 " + name + " 的自定义标签。");
                break;

            default:
                sendUsage(sender);
                return true;
        }

        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            online.sendMessage(ChatColor.YELLOW + "你的权限已被 " + sender.getName() + " 调整。");
            plugin.getDisplayUtil().refresh(online);
        } else {
            sender.sendMessage(ChatColor.GRAY + "（" + name + " 当前离线，上线后自动生效）");
        }
        return true;
    }

    /** 目标在线时立即剥离 OP；离线则由登录时的 enforceNoOp 兜底 */
    private void stripIfOnline(UUID uuid, String name) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            plugin.getPermissionManager().stripOp(p);
            plugin.getLogger().info("[KKOP] 去权时已移除 " + name + " 的 OP");
        }
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(ChatColor.YELLOW + "── /kkclear 去权命令 ──");
        sender.sendMessage(ChatColor.AQUA + "  /kkclear <玩家>            完全清除（rank0+去服主+去OP）");
        sender.sendMessage(ChatColor.AQUA + "  /kkclear <玩家> rank <0-3> 设为指定档位");
        sender.sendMessage(ChatColor.AQUA + "  /kkclear <玩家> owner      只撤销服主");
        sender.sendMessage(ChatColor.AQUA + "  /kkclear <玩家> puppet     解除架空并还原档位");
        sender.sendMessage(ChatColor.AQUA + "  /kkclear <玩家> tag        清除自定义标签");
        sender.sendMessage(ChatColor.GRAY + "  支持离线玩家（上线后自动生效）");
    }
}

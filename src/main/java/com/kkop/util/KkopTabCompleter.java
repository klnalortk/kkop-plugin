package com.kkop.util;

import com.kkop.KkopPlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 统一 Tab 补全器。
 *
 * v5.1.0 新增：之前 24 条命令一条补全都没有，
 * 玩家只能手敲完整命令名和参数，极易打错（例如把 kkclear 敲成 kkcelar）。
 *
 * 现在按命令分类提供候选：
 *   - 玩家名参数  → 在线玩家优先
 *   - 固定参数    → 档位 / 模式 / 动作等
 */
public class KkopTabCompleter implements TabCompleter {

    private final KkopPlugin plugin;

    public KkopTabCompleter(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        int idx = args.length;                    // 当前正在填第几个参数（从 1 起）
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);

        List<String> candidates = new ArrayList<>();

        switch (name) {
            case "kkop": {
                if (idx == 1) candidates.addAll(Arrays.asList(
                        "g", "gz", "cc", "perm", "bc", "reload", "help"));
                else if (idx == 2 && args[0].equalsIgnoreCase("g"))
                    candidates.add("kz");
                break;
            }
            case "kkclear": {
                if (idx == 1) candidates.addAll(playerNames());
                else if (idx == 2) candidates.addAll(Arrays.asList(
                        "rank", "owner", "puppet", "tag"));
                else if (idx == 3 && args[1].equalsIgnoreCase("rank"))
                    candidates.addAll(Arrays.asList("0", "1", "2", "3"));
                break;
            }
            case "kkopddt": {
                if (idx == 1) candidates.addAll(playerNames());
                else if (idx == 2) candidates.addAll(Arrays.asList("1", "2", "3"));
                break;
            }
            case "kkopop": {
                if (idx == 1) candidates.addAll(playerNames());
                else if (idx == 2) candidates.addAll(Arrays.asList("0", "1", "2", "3"));
                break;
            }
            case "deop": {
                if (idx == 1) candidates.addAll(playerNames());
                else if (idx == 2) candidates.addAll(Arrays.asList("0", "1", "2", "3"));
                break;
            }
            case "kkdeop": {
                if (idx == 1) candidates.addAll(playerNames());
                break;
            }
            case "kklctpop": {
                if (idx == 1) candidates.addAll(playerNames());
                break;
            }
            case "kkopmmmiao": {
                if (idx == 1) candidates.addAll(playerNames());
                break;
            }
            case "kkopmmmiaomiao": {
                if (idx == 1) candidates.addAll(playerNames());
                break;
            }
            case "kkopmme": {
                if (idx == 1) candidates.addAll(Arrays.asList("list", "add", "remove", "clear"));
                if (idx == 1) candidates.addAll(playerNames());
                else if (idx == 2 && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove")))
                    candidates.addAll(playerNames());
                break;
            }
            case "kktbf": {
                if (idx == 1) candidates.addAll(Arrays.asList("list"));
                if (idx == 1) candidates.addAll(playerNames());
                else if (idx == 2) candidates.addAll(Arrays.asList("remove"));
                break;
            }
            case "kkops": {
                if (idx == 1) candidates.addAll(playerNames());
                else if (idx == 2) candidates.addAll(Arrays.asList("0", "1", "2", "3"));
                break;
            }
            case "kkhup": {
                if (idx == 1) candidates.addAll(Arrays.asList("reset", "30s", "5f", "2t", "3d"));
                else if (idx == 2) candidates.addAll(Arrays.asList(
                        "all", "impeach", "takeover", "code", "confirm", "notice", "admin", "owner"));
                break;
            }
            case "kkopvote": {
                if (idx == 1) candidates.addAll(Arrays.asList("yes", "no", "change"));
                else if (idx == 2 && args[0].equalsIgnoreCase("change"))
                    candidates.addAll(Arrays.asList("yes", "no"));
                break;
            }
            case "kktptcom": {
                if (idx == 1) candidates.addAll(Arrays.asList("mm", "cc"));
                break;
            }
            case "kkopfet": {
                if (idx == 1) candidates.addAll(Arrays.asList("confirm", "cancel"));
                break;
            }
            case "kkopmiao": {
                if (idx == 1) candidates.add("hh");
                else if (idx == 2) candidates.addAll(playerNames());
                break;
            }
            case "kkopinfo": {
                if (idx == 1) candidates.addAll(playerNames());
                break;
            }
            case "kkopaudit": {
                if (idx == 1) candidates.addAll(Arrays.asList("find", "rotate", "10", "20", "50"));
                break;
            }
            case "kkopsdd":
                break;
            default:
                return null;
        }

        // 按当前输入前缀过滤
        List<String> out = new ArrayList<>();
        for (String c : candidates) {
            if (c.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(c);
        }
        return out.isEmpty() ? null : out;
    }

    /** 在线玩家名（Tab 补全只给在线的，避免补全出一堆离线老玩家） */
    private List<String> playerNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }
}

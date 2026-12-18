package com.kkop.command;

import com.kkop.KkopPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 标记可在游戏内使用 /kkopmmmiaomiao（架空服主）的玩家。
 *
 * D6 修复：之前 puppet.allowed_player 是全局单值，只能记录一个人；
 * 换人必须重新执行，且旧玩家立刻失去权限。
 * 现在改为 puppet.allowed-players 列表，支持 add / remove / list / clear。
 */
public class KkopmmeCommand implements CommandExecutor {
    private final KkopPlugin plugin;
    public KkopmmeCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof org.bukkit.entity.Player) { sender.sendMessage(ChatColor.RED + "\u4ec5\u9650\u670d\u52a1\u7aef\u3002"); return true; }

        // 无参数 或 list：查看当前被授权者
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("list"))) {
            showList(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        if ("clear".equals(sub)) {
            setAllowed(new ArrayList<>());
            sender.sendMessage("[Kkop] \u5df2\u6e05\u7a7a\u67b6\u7a7a\u6388\u6743\u5217\u8868\u3002");
            plugin.getNotifier().console("\u67b6\u7a7a\u6388\u6743\u5df2\u6e05\u7a7a");
            return true;
        }

        if ("remove".equals(sub)) {
            if (args.length != 2) { sender.sendMessage("\u7528\u6cd5: /kkopmme remove <\u73a9\u5bb6>"); return true; }
            List<String> cur = getAllowed();
            String name = args[1];
            boolean removed = cur.removeIf(n -> n.equalsIgnoreCase(name));
            if (!removed) { sender.sendMessage("[Kkop] " + name + " \u4e0d\u5728\u6388\u6743\u5217\u8868\u4e2d\u3002"); return true; }
            setAllowed(cur);
            sender.sendMessage("[Kkop] \u5df2\u79fb\u9664\u6388\u6743: " + name);
            plugin.getNotifier().console("\u79fb\u9664\u67b6\u7a7a\u6388\u6743: " + name);
            showList(sender);
            return true;
        }

        // add <玩家>  或  <玩家>（兼容旧用法）
        String name = "add".equals(sub) ? (args.length >= 2 ? args[1] : null) : args[0];
        if (name == null) { sender.sendMessage("\u7528\u6cd5: /kkopmme add <\u73a9\u5bb6>"); return true; }
        if (!"add".equals(sub) && args.length != 1) {
            sender.sendMessage("\u7528\u6cd5: /kkopmme add <\u73a9\u5bb6> | /kkopmme remove <\u73a9\u5bb6> | /kkopmme list | /kkopmme clear");
            return true;
        }

        // 校验玩家是否存在（避免打错名字把无效玩家写进配置）
        OfflinePlayer off = Bukkit.getOfflinePlayer(name);
        if (off.getName() == null) {
            sender.sendMessage("[Kkop] \u8b66\u544a\uff1a\u73a9\u5bb6 " + name + " \u4ece\u672a\u8fdb\u5165\u8fc7\u670d\u52a1\u5668\uff0c\u65e0\u6cd5\u786e\u8ba4\u3002");
            sender.sendMessage("[Kkop] \u82e5\u786e\u8ba4\u65e0\u8bef\uff0c\u8bf7\u91cd\u590d\u6267\u884c: /kkopmme " + name + " !");
            return true;
        }
        String realName = off.getName();

        List<String> cur = getAllowed();
        if (cur.stream().anyMatch(n -> n.equalsIgnoreCase(realName))) {
            sender.sendMessage("[Kkop] " + realName + " \u5df2\u5728\u6388\u6743\u5217\u8868\u4e2d\u3002");
            return true;
        }
        cur.add(realName);
        setAllowed(cur);
        sender.sendMessage("[Kkop] \u5df2\u6388\u6743 " + realName + " \u53ef\u5728\u6e38\u620f\u5185\u4f7f\u7528 /kkopmmmiaomiao");
        plugin.getNotifier().console("\u65b0\u589e\u67b6\u7a7a\u6388\u6743\u64cd\u4f5c\u8005: " + realName);
        showList(sender);
        return true;
    }

    private void showList(CommandSender sender) {
        List<String> cur = getAllowed();
        if (cur.isEmpty()) {
            sender.sendMessage("[Kkop] \u5f53\u524d\u6ca1\u6709\u88ab\u6388\u6743\u7684\u73a9\u5bb6\u3002");
            return;
        }
        sender.sendMessage("[Kkop] \u53ef\u4f7f\u7528 /kkopmmmiaomiao \u7684\u73a9\u5bb6 (" + cur.size() + "):");
        for (String n : cur) sender.sendMessage("  - " + n);
    }

    @SuppressWarnings("unchecked")
    private List<String> getAllowed() {
        FileConfiguration config = plugin.getConfig();
        List<String> out = new ArrayList<>();

        // 新：列表
        List<?> raw = config.getList("puppet.allowed-players");
        if (raw != null) {
            for (Object o : raw) if (o != null) out.add(String.valueOf(o));
        }
        // 兼容旧单值配置，读取后迁移
        String legacy = config.getString("puppet.allowed_player", "");
        if (legacy != null && !legacy.isEmpty()) {
            boolean exists = out.stream().anyMatch(n -> n.equalsIgnoreCase(legacy));
            if (!exists) {
                out.add(legacy);
                config.set("puppet.allowed-players", out);
                config.set("puppet.allowed_player", null);
                plugin.saveConfig();
                plugin.getNotifier().console("\u5df2\u8fc1\u79fb\u65e7\u5355\u503c\u914d\u7f6e puppet.allowed_player -> allowed-players: " + legacy);
            }
        }
        return out;
    }

    private void setAllowed(List<String> names) {
        plugin.getConfig().set("puppet.allowed-players", names);
        plugin.getConfig().set("puppet.allowed_player", null);
        plugin.saveConfig();
    }
}

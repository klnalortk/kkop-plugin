package com.kkop.command;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class KkopmiaoCommand implements CommandExecutor {

    private final KkopPlugin plugin;

    public KkopmiaoCommand(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        try {
            if (!(sender instanceof Player)) {
                sender.sendMessage("\u00a7c\u6b64\u6307\u4ee4\u4ec5\u9650\u6e38\u620f\u5185\u4f7f\u7528\uff01");
                return true;
            }
            Player owner = (Player) sender;

            // v5.1.0：判据统一为 canManage（与其他命令一致，并带防死锁通道）
            if (!plugin.getAuthorizationService().canManage(sender)) {
                owner.sendMessage(plugin.getAuthorizationService().denyReason(owner));
                return true;
            }

            if (args.length < 2 || !args[0].equalsIgnoreCase("hh")) {
                owner.sendMessage("\u00a7e\u7528\u6cd5: /kkopmiao hh <\u7b28\u670d\u4e3b\u540d>");
                return true;
            }

            String targetName = args[1];
            Player target = com.kkop.util.PlayerLookup.getOnlinePlayer(targetName);
            if (target == null) {
                org.bukkit.OfflinePlayer off = com.kkop.util.PlayerLookup.resolve(targetName);
                if (off != null) owner.sendMessage("\u00a7e" + targetName + " \u5f53\u524d\u79bb\u7ebf\uff0c\u8c03\u620f\u9700\u8981\u5bf9\u65b9\u5728\u7ebf\u3002");
            }
            if (target == null) {
                owner.sendMessage("\u00a7c\u73a9\u5bb6\u4e0d\u5728\u7ebf\uff01");
                return true;
            }

            PlayerIdentity targetId = plugin.getIdentityService().resolve(target.getUniqueId());
            if (!targetId.isPuppetOwner()) {
                owner.sendMessage("\u00a7c\u76ee\u6807\u4e0d\u662f\u7b28\u670d\u4e3b\uff0c\u65e0\u6cd5\u8c03\u620f\uff01");
                return true;
            }

            boolean ok = plugin.getTeaseManager().tease(owner, target.getUniqueId());
            if (!ok) {
                // v5.1.0：原先这里是空块，失败时玩家得不到任何反馈。
                // 常见失败原因：目标已在被调戏中 / 自己正在被调戏。
                if (plugin.getTeaseManager().isBeingTeased(target.getUniqueId())) {
                    owner.sendMessage("\u00a7e" + target.getName() + " \u5df2\u7ecf\u5728\u88ab\u8c03\u620f\u4e86\u55b5\uff0c\u522b\u6025\u54e6~");
                } else if (plugin.getTeaseManager().isBeingTeased(owner.getUniqueId())) {
                    owner.sendMessage("\u00a7e\u4f60\u81ea\u5df1\u8fd8\u5728\u88ab\u8c03\u620f\u5462\uff0c\u5148\u628a\u81ea\u5df1\u7684\u4e8b\u513f\u5f04\u5b8c\u5427\uff01");
                } else {
                    owner.sendMessage("\u00a7c\u8c03\u620f\u5931\u8d25\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5\u3002");
                }
            }
            return true;
        } catch (Exception e) {
            plugin.getLogger().severe("[Kkop] /kkopmiao \u5f02\u5e38 by " + sender.getName());
            e.printStackTrace();
            sender.sendMessage("\u00a7c\u274c \u6307\u4ee4\u6267\u884c\u51fa\u9519\uff0c\u8bf7\u8054\u7cfb\u670d\u52a1\u5668\u7ba1\u7406\u5458\u3002");
            return true;
        }
    }
}

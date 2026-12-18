package com.kkop.util;

import com.kkop.KkopPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * 统一异常处理包装器：所有命令逻辑包一层 try-catch，
 * 确保任何 NPE/类转换/IO 异常都不会冒泡成 "An internal error occurred"，
 * 而是向玩家返回友好提示，并在服务端日志打印完整堆栈（不再静默吞掉）。
 *
 * 用法：
 *   getCommand("kkop").setExecutor(SafeCommandExecutor.wrap(plugin, new KkopCommand(plugin)));
 */
public abstract class SafeCommandExecutor implements CommandExecutor {

    private final KkopPlugin plugin;

    protected SafeCommandExecutor(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public final boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        try {
            return safeExecute(sender, cmd, label, args);
        } catch (Exception e) {
            // 1) 服务端日志打印完整堆栈（关键：不再静默吞掉）
            plugin.getLogger().severe("[Kkop] 指令 [" + cmd.getName() + "] 执行异常，执行者=" +
                (sender instanceof Player ? ((Player) sender).getName() : "CONSOLE"));
            e.printStackTrace();

            // 2) 审计日志
            try {
                plugin.getAuditService().log(
                    sender instanceof Player ? ((Player) sender).getUniqueId() : null,
                    "command_error", null, cmd.getName() + " -> " + e.getClass().getSimpleName());

                // 3) 玩家友好提示（控制台不需要）
                if (sender instanceof Player) {
                    sender.sendMessage("\u00a7c\u274c \u6307\u4ee4\u6267\u884c\u51fa\u9519\uff0c\u5df2\u8bb0\u5f55\u5230\u5ba1\u8ba1\u65e5\u5fd7\u3002\u8bf7\u8054\u7cfb\u670d\u52a1\u5668\u7ba1\u7406\u5458\u3002");
                } else {
                    sender.sendMessage("\u00a7c\u274c \u6307\u4ee4\u6267\u884c\u51fa\u9519\uff0c\u8be6\u89c1\u670d\u52a1\u7aef\u65e5\u5fd7\u3002");
                }
            } catch (Exception ignore) {
                // 连异常处理都失败了，至少保证不二次崩溃
            }
            return true;
        }
    }

    /** 子类实现真正的命令逻辑，允许抛出异常由基类捕获 */
    protected abstract boolean safeExecute(CommandSender sender, Command cmd, String label, String[] args);

    /** 便捷工厂方法 */
    public static SafeCommandExecutor wrap(KkopPlugin plugin, final CommandExecutor inner) {
        return new SafeCommandExecutor(plugin) {
            @Override
            protected boolean safeExecute(CommandSender sender, Command cmd, String label, String[] args) {
                return inner.onCommand(sender, cmd, label, args);
            }
        };
    }
}

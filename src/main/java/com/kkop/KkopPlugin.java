package com.kkop;

import com.kkop.command.*;
import com.kkop.listener.CommandListener;
import com.kkop.listener.PlayerListener;
import com.kkop.permission.PermissionManager;
import com.kkop.repository.PlayerRepository;
import com.kkop.service.*;
import com.kkop.task.PuppetEffectTask;
import com.kkop.task.StateMachineTask;
import com.kkop.util.DisplayUtil;
import com.kkop.util.Notifier;
import com.kkop.util.SafeCommandExecutor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.logging.Level;

public class KkopPlugin extends JavaPlugin {

    private static KkopPlugin instance;
    private PlayerRepository repository;
    private IdentityService identityService;
    private PermissionManager permissionManager;
    private AuditService auditService;
    private TakeoverService takeoverService;
    private VoteService voteService;
    private RoleService roleService;
    private AuthorizationService authorizationService;
    private com.kkop.command.KkopCommand kkopCommand;
    private CooldownManager cooldownManager;
    private TeaseManager teaseManager;
    private Notifier notifier;
    private DisplayUtil displayUtil;
    private StateMachineTask stateMachineTask;

    @Override
    public void onEnable() {
        instance = this;
        try {
            // 确保数据目录存在（saveDefaultConfig 需要）
            File dataFolder = getDataFolder();
            if (!dataFolder.exists() && !dataFolder.mkdirs()) {
                getLogger().severe("[Kkop] \u65e0\u6cd5\u521b\u5efa\u6570\u636e\u76ee\u5f55: " + dataFolder);
            }
            saveDefaultConfig();

            // 告警：offline-mode 下 UUID 不稳定，会导致身份数据串号
            if (getServer().getOnlineMode()) {
                getLogger().info("[Kkop] \u68c0\u6d4b\u5230\u6b63\u7248\u9a8c\u8bc1\u6a21\u5f0f\uff08online-mode=true\uff09\uff0cUUID \u7a33\u5b9a\u3002");
            } else {
                getLogger().warning("==============================================");
                getLogger().warning("[Kkop] \u8b66\u544a\uff1a\u670d\u52a1\u5668\u5904\u4e8e offline-mode\uff01");
                getLogger().warning("        \u79bb\u7ebf UUID \u4e0d\u7a33\u5b9a\uff0c\u53ef\u80fd\u5bfc\u81f4\u73a9\u5bb6\u8eab\u4efd/\u6743\u9650\u6570\u636e\u4e32\u53f7\u3002");
                getLogger().warning("        \u5f3a\u70c8\u5efa\u8bae\u5728 server.properties \u4e2d\u8bbe\u7f6e online-mode=true\u3002");
                getLogger().warning("==============================================");
            }

            // 初始化服务（顺序敏感：repository 必须先于 service）
            this.repository = new PlayerRepository(this);
            this.identityService = new IdentityService(this);
            this.permissionManager = new PermissionManager(this);
            this.auditService = new AuditService(this);
            this.cooldownManager = new CooldownManager(this);
            this.takeoverService = new TakeoverService(this);
            this.voteService = new VoteService(this);
            this.roleService = new RoleService(this);
            this.authorizationService = new AuthorizationService(this);
            this.teaseManager = new TeaseManager(this);
            this.notifier = new Notifier(this);
            this.displayUtil = new DisplayUtil(this);

            // 注册指令（全部用 SafeCommandExecutor 包装，统一异常捕获）
            registerCommands();

            // 注册监听器（延迟 1 tick，等世界完全加载，避免"Server is still starting"期间操作 Player）
            Bukkit.getScheduler().runTask(this, () -> {
                getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
                getServer().getPluginManager().registerEvents(new CommandListener(this), this);
                getLogger().info("[Kkop] \u76d1\u542c\u5668\u5df2\u6ce8\u518c\uff08\u5ef6\u8fdf 1 tick \u786e\u4fdd\u4e16\u754c\u5c31\u7eea\uff09");
            });

            // R4：身份数据周期落盘（默认每 5 秒一次），避免频繁全量重写 players.json
            long flushTicks = getConfig().getLong("storage.flush-interval-ticks", 100L);
            if (flushTicks < 20L) flushTicks = 20L;
            repository.startAutoFlush(this, flushTicks);

            // 状态机定时任务：每 60 秒一次（1200 tick），检查投票/任期
            this.stateMachineTask = new StateMachineTask(this);
            this.stateMachineTask.runTaskTimer(this, 1200L, 1200L);

            // v5.2.1：笨服主紫色气泡特效（每 10 tick 一圈，puppet.effect=false 可关闭）
            new PuppetEffectTask(this).runTaskTimer(this, 20L, 10L);

            getLogger().info("[Kkop] v" + getDescription().getVersion() + " \u5df2\u542f\u7528\uff01");
            getLogger().info("[Kkop] \u542f\u52a8\u5b8c\u6210\uff0c\u6240\u6709\u76d1\u542c\u5668\u4e0e\u6307\u4ee4\u5df2\u6ce8\u518c\u3002");
        } catch (Exception e) {
            // 关键：onEnable 抛异常会导致插件禁用但不打印完整堆栈到聊天，这里必须打出来
            getLogger().log(Level.SEVERE, "[Kkop] onEnable \u521d\u59cb\u5316\u5931\u8d25\uff01\u63d2\u4ef6\u5c06\u88ab\u7981\u7528\u3002", e);
            e.printStackTrace();
        }
    }

    @Override
    public void onDisable() {
        try {
            // R4：关闭时必须强制全量落盘，把后台批量写入的脏数据全部刷出
            if (repository != null) repository.saveAll();
        } catch (Exception e) {
            getLogger().log(Level.WARNING, "[Kkop] saveAll \u5931\u8d25", e);
        }
        getLogger().info("[Kkop] \u63d2\u4ef6\u5df2\u5173\u95ed\u3002");
    }

    /**
     * 注册所有指令。全部包一层 SafeCommandExecutor，
     * 确保任何命令内部的 NPE/类转换/IO 异常都被捕获并转为友好提示 + 服务端日志，
     * 不再冒泡成 "An internal error occurred while attempting to perform this command"。
     */
    private void registerCommands() {
        KkopPlugin self = this;

        setExecutor("kkop",     kkopCommand = new KkopCommand(self));
        setExecutor("kkopfet",     new KkopfetCommand(self));
        setExecutor("kkopvote",    new KkopvoteCommand(self));
        setExecutor("kkops",       new KkopsCommand(self));
        setExecutor("kkopddt",     new KkopddtCommand(self));
        setExecutor("kkopsdd",     new KkopsddCommand(self));
        setExecutor("kkopop",      new KkopopCommand(self));
        setExecutor("deop",        new DeopCommand(self));
        setExecutor("kkdeop",      new KkdeopCommand(self));
        setExecutor("kklctpop",    new KklctpopCommand(self));
        setExecutor("kkTBF",       new KktbfCommand(self));
        setExecutor("kktptcom",    new KktptcomCommand(self));
        setExecutor("kkhup",       new KkhupCommand(self));
        setExecutor("kkopmmmiao",  new KkopmmmiaoCommand(self));
        setExecutor("kkopmme",     new KkopmmeCommand(self));
        setExecutor("kkopmmmiaomiao", new KkopmmmiaomiaoCommand(self));
        setExecutor("kkopinfo",    new KkopinfoCommand(self));
        setExecutor("kkopaudit",   new KkopauditCommand(self));
        setExecutor("kkclear",     new KkclearCommand(self));   // v5.0.0 统一去权（支持离线）

        // v5.0.2：自检。若从未授予过有效服主，所有管理命令都会"消失"，
        // 这里在后台给出明确的恢复指引，避免用户无从下手。
        getServer().getScheduler().runTaskLater(self, () -> {
            if (!getAuthorizationService().hasAnyEffectiveOwner()) {
                getLogger().warning("==================================================");
                getLogger().warning("[KKOP] 尚未设置有效服主！所有管理命令将不可用。");
                getLogger().warning("[KKOP] 请在后台执行： kklctpop <你的游戏名>");
                getLogger().warning("==================================================");
            }
        }, 40L);
        setExecutor("kkopmiao",    new KkopmiaoCommand(self));   // v4.1 \u8c03\u620f\u7cfb\u7edf
    }

    /** 用 SafeCommandExecutor 包装后注册 */
    private void setExecutor(String name, CommandExecutor inner) {
        org.bukkit.command.PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().warning("[Kkop] \u6307\u4ee4\u672a\u6ce8\u518c\uff08plugin.yml \u7f3a\u5c11\uff09: " + name);
            return;
        }
        cmd.setExecutor(SafeCommandExecutor.wrap(this, inner));
        // v5.1.0：统一挂 Tab 补全（之前 24 条命令一条补全都没有）
        try {
            cmd.setTabCompleter(new com.kkop.util.KkopTabCompleter(this));
        } catch (Exception e) {
            getLogger().warning("[Kkop] Tab 补全注册失败: " + name + " -> " + e.getMessage());
        }
    }

    /* ========== getters ========== */

    public static KkopPlugin getInstance() { return instance; }
    public PlayerRepository getRepository() { return repository; }
    public IdentityService getIdentityService() { return identityService; }
    public PermissionManager getPermissionManager() { return permissionManager; }
    public AuditService getAuditService() { return auditService; }
    public TakeoverService getTakeoverService() { return takeoverService; }
    public VoteService getVoteService() { return voteService; }
    public RoleService getRoleService() { return roleService; }
    public com.kkop.command.KkopCommand getKkopCommand() { return kkopCommand; }

    public AuthorizationService getAuthorizationService() { return authorizationService; }
    public CooldownManager getCooldownManager() { return cooldownManager; }
    public TeaseManager getTeaseManager() { return teaseManager; }
    public Notifier getNotifier() { return notifier; }
    public DisplayUtil getDisplayUtil() { return displayUtil; }
    public StateMachineTask getStateMachineTask() { return stateMachineTask; }
}

# KKOP v5.2.1 更新日志

> 基于 v5.2.0 的小版本：为"被控制住的笨服主"加入成就与紫色气泡特效。版本号：5.2.1。

## 新增内容

### 1. 笨服主成就「被控制的笨服主」

服主被架空为笨服主（`OwnerState.PUPPET`）时，立即触发成就提示：

- 称号（sendTitle）：`★ 成就解锁 ★` / `被控制的笨服主～紫色气泡将随你而行`
- 聊天提示：`★ 成就解锁：被控制的笨服主！周围将冒出紫色气泡～`

触发入口统一收口在 `RoleService.puppetize()`，因此两条路径都会解锁成就：

- `/kkopmmmiaomiao <玩家>`（直接架空）
- 弹劾 `impeach.dethrone-action: puppet`（弹劾拉下台时架空）

### 2. 紫色气泡环绕特效

新增 `PuppetEffectTask`（BukkitRunnable，每 10 tick = 0.5 秒一圈）：

- 对所有在线的笨服主，在其周围螺旋生成紫色气泡粒子
- 粒子组合：`SPELL_WITCH`（紫色气泡，向上飘）+ `PORTAL`（头顶紫色光点）
- 无声音、无伤害、不修改任何游戏状态，性能开销极小（每次约 11 个粒子）

### 3. 配置开关

```yaml
puppet:
  effect: true   # false = 完全关闭成就与粒子
```

## 开发者说明

- 新增文件：`src/main/java/com/kkop/task/PuppetEffectTask.java`
- `KkopPlugin.onEnable` 注册特效任务（延迟 20 tick 启动，每 10 tick 执行）
- `RoleService.puppetize` 增加成就提示（受 `puppet.effect` 控制）
- 版本号 5.2.1：plugin.yml / 构建脚本 / kkop.js / README 已同步
- 字节码仍锁定 Java 17（`--release 17`），兼容 1.20.1 服务端

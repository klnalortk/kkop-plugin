# KKOP v4.2.4 更新说明

## 本次修复的三个问题

### 1. 广播改为只有后台可见

**问题**：服主权变更、弹劾公示、接管成功等消息全服广播，打扰玩家也容易被用来刷屏挑事。

**方案**：新增 `com.kkop.util.Notifier` 统一消息出口，把消息分成三类：

| 方法 | 可见范围 |
|---|---|
| `console()` | 只写服务端后台日志 |
| `tell()` | 只发给指定玩家 |
| `announce()` | 受配置控制（默认只进后台） |
| `alertStaff()` | 有效服主 + 后台（安全告警，普通玩家看不到） |

配置项：

```yaml
general:
  broadcast:
    enabled: false   # false=只进后台(默认)  true=同时全服广播
```

已替换全部 7 处 `Bukkit.broadcastMessage`：
`KkopfetCommand` / `KkopmmmiaoCommand` / `KkopmmmiaomiaoCommand` / `KkopsddCommand` /
`StateMachineTask` / `RoleService`（公示开始、公示结束）。

拦截告警也从"遍历所有玩家 notify"改为 `alertStaff()`，不再泄露给无关玩家。

---

### 2. 调戏（架空）没有废掉 /op —— 笨服主能一句 /op 自己夺权

**根因**：rank3 的配置是 `bukkit.command.*`，通配放行 `/op`。
架空时 `p.setOp(false)` 虽然执行了，但 attachment 仍持有 `bukkit.command.*`，
笨服主执行 `/op 自己` 就能把服主权抢回去，架空形同虚设。

**方案**（三层防护）：

1. **新增 `PermissionManager.applyPuppet()`**
   在 rank3 基础上显式 `setPermission(node, false)` 否定全部 OP 相关节点：
   `bukkit.command.op` / `bukkit.command.deop` / `minecraft.command.op` /
   `minecraft.command.deop` / `bukkit.command.op.give` / `bukkit.command.op.take` /
   `kkop.manage` / `kkop.server` / `kkop.puppet`
   （Bukkit 权限解析中具体节点优先于通配节点，false 能压住 `*` 的 true）

2. **配置 puppet-denied 补上 op 类**
   ```yaml
   puppet-denied:
     - "op"
     - "deop"
     - "kkopop"
     ...
   ```

3. **拦截器二次兜底 `block-op-commands`**
   只要指令名属于 op/deop/kkopop，非"有效服主"一律拦截，
   即使 puppet-denied 漏配也不会被利用。

4. **登录时强制收敛**：`enforceNoOp()` 检查非有效服主是否持有 OP，有则强制移除并告警。

---

### 3. /deop 废不掉 op 给予的权限

**根因**：Bukkit 中 `isOp()==true` 的玩家默认拥有**所有**权限，
且优先级**高于任何 PermissionAttachment**。
原 `/deop` 只调 `setRank()` 改 rank，从不 `setOp(false)`，
于是玩家表面 rank 降了、实际仍能执行全部 OP 指令 —— 这就是"没效果"的原因。

**方案**：新增 `PermissionManager.stripOp()`，且严格保证顺序：

```java
player.setOp(false);              // 先去掉 OP（同步更新 ops.json）
player.recalculatePermissions();  // 再刷新，让 attachment 真正生效
```

已在所有降权路径调用：

| 位置 | 说明 |
|---|---|
| `DeopCommand` | `/deop` 降级后显式剥离 |
| `KkdeopCommand` | 服务端剥夺后显式剥离 |
| `RoleService.setRank()` | 任何 rank 变更都先去 OP |
| `RoleService.revokeOwner()` | 撤销服主先去 OP 再 applyRank |
| `PlayerListener.onJoin()` | 登录时非服主强制去 OP |
| `PermissionManager.applyPuppet()` | 架空时强制去 OP |

关键：**必须先 setOp(false) 再 applyRank**，顺序反了则降级只是"表面降级"。

---

## 新增配置项

```yaml
general:
  broadcast:
    enabled: false          # 公告是否全服广播（默认只进后台）

security:
  force-strip-op-on-join: true   # 登录时强制收敛 OP
  block-op-commands: true        # 拦截一切 OP 类指令（仅有效服主可用）
```

`authorization.puppet-denied` 新增 `op` / `deop` / `kkopop`。

---

## 编译验证

- javac 17 编译 0 error
- 产物字节码 `major version 61`（Java 17）

---

## 仍未完成的功能（待确认优先级）

初步盘点，以下几处可能存在功能缺口，需要你确认哪些要做：

| 模块 | 疑似缺口 |
|---|---|
| `KkhupCommand` | 冷却管理，参数解析较简陋 |
| `KktbfCommand` | 自定义标签，remove 分支未回写 Tab 列表 |
| `KkopmmeCommand` | 仅 24 行，标记逻辑可能不完整 |
| `VoteService` | 投票资格表重启后的持久化/重建 |
| `TakeoverService` | 验证码有效期与 confirm 窗口的联动 |
| `KkopfetCommand` | confirm/cancel 分支的边界处理 |
| `AuditService` | 审计日志的轮转与查询命令 |
| 任期/公示 | 服主任期到期后的自动交接 |

# KKOP v5.2.0 更新日志

> 基于 v5.1.0 完善修订版的功能增强版本。版本号：5.2.0。

## 新增功能

### 1. 投票即时结算（不再干等 60 秒）

- 之前：投票达标后要等状态机下一次巡检（最多 60 秒）才生效。
- 现在：`/kkopvote yes/no` 投票成功的瞬间检查是否达标，达标立即结算并应用结果。
- 结算逻辑统一收敛到 `StateMachineTask.applyPassedOutcome()`，状态机巡检与即时触发共用同一入口，避免两套逻辑跑偏。

### 2. 离线结果补发

- 弹劾投票通过时若发起人离线：结果暂存（`VoteSession.outcomeApplied` 持久化到 votes.json），发起人上线时由 PlayerListener 自动补发弹劾结果，不再静默丢失。
- 投票接管（TAKEOVER）改为支持离线授予：发起人离线也能成为服主，上线时权限自动刷新。
- `outcomeApplied` 状态已纳入 votes.json 的保存与加载，重启服务端也不会重复补发。

### 3. 服主任期到期提醒

- 新增配置 `owner.expiry-warning-ms`（默认 600000 = 10 分钟，0 = 关闭）。
- 服主任期进入提醒窗口后，每 5 分钟给在线服主发一次称号（sendTitle）+ 聊天提示，告知剩余任期与到期处置方式。
- 重新授予服主时提醒状态自动重置；关闭插件/任期到期均会清理，不会内存泄漏。

### 4. `/kkop bc <消息>` —— 服主全服公告

- 仅有效服主（或控制台自救 OP）可用，写审计日志（action=owner_broadcast）。
- 前缀由 `general.broadcast.prefix` 配置，支持 `&` 颜色码，默认 `&6【服主公告】&r `。

### 5. `/kkop reload` —— 配置热重载

- 仅有效服主（或控制台自救 OP）可用，写审计日志（action=reload_config）。
- 重载 config.yml 后冷却 / 投票 / 广播等设置立即生效，无需重启服务器。
- 数据落盘间隔（`storage.flush-interval-ticks`）同步按新值重启后台落盘任务
  （`PlayerRepository.startAutoFlush` 支持可重复调用，旧任务自动取消）。

### 6. 交互细节

- `/kkopvote` 投票后若立即达标，显示「投票已达标，结果即刻生效」而不是空状态列表。
- Tab 补全：`/kkop` 候选新增 `bc`、`reload`。
- `/kkop` 帮助文本新增两条新指令说明。

## 配置文件变化（config.yml）

- 新增 `general.broadcast.prefix`：服主公告前缀。
- 新增 `owner.expiry-warning-ms`：任期到期提醒窗口。

旧配置可直接沿用；启动后新配置项会以默认值生效，删除 config.yml 可重新生成带注释的完整模板。

## 开发者说明

- `VoteSession` 新增 `outcomeApplied` 字段及持久化支持（votes.json）。
- `StateMachineTask.applyPassedOutcome()` 为投票达标后的统一结算入口。
- `PlayerRepository.startAutoFlush()` 支持重复调用（取消旧任务后重启）。
- `RoleService` 新增 `warnTermExpiry()`，提醒节流 5 分钟 / 次。
- 字节码仍锁定 Java 17（`--release 17`），兼容 1.20.1 服务端。

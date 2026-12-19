# KKOP v5.3.0 更新日志

> 弹劾系统专项增强版本。版本号：5.3.0。

## 新增功能

### 1. 弹劾理由

- `/kkop g <理由>`、`/kkop g kz <理由>`、`/kkop gz <理由>` 均可附加理由（可选，上限 100 字）。
- 理由会显示在：发起人回执、全服发起通知、`/kkopvote` 投票状态列表、服主 `/kkops` 确认提示中。
- 理由随投票会话持久化到 `votes.json`，重启服务端不丢失。
- 实现：`VoteSession.reason` 字段 + `VoteService.createVote(..., reason, ...)` 重载。

### 2. 服主被弹劾警告（dethrone 模式）

`impeach.mode: dethrone` 时，弹劾发起瞬间给所有在线有效服主发：

- 称号警告：`⚠ 你被弹劾了！`
- 聊天警告：发起人 + 理由 + 建议输入 `/kkopvote no` 反对

self_promote 模式不受影响（该模式下弹劾不针对服主本人）。

### 3. 公示期公开查询

`/kkopvote`（无参数）底部新增"公示期玩家"区块：列出所有处于公示期的玩家、剩余时间（含永久标记），所有玩家可见。

### 4. 催票名单

投票发起人执行 `/kkopvote` 时，额外显示"尚未投票"的在线玩家名单，方便催票。

### 5. 投票失败细节反馈

投票超时（EXPIRED）时，发起人会收到明确原因：

- 赞成票不足：`还差 X 张赞成票（当前 Y/Z）`
- 赞成票够但赞成率未达标：`赞成票数够但赞成率未达标`

不再是一句含糊的"投票已超时"。

## 开发者说明

- `VoteSession`：新增 `reason` 字段（构造器第 9 参数），votes.json 持久化兼容旧数据（缺字段时 reason=null）。
- `VoteService.createVote`：新增带 reason 的重载，旧签名保留（兼容 /kktptcom 投票接管）。
- `KkopvoteCommand.showStatus`：重排为"进行中投票 + 公示期玩家"两段式展示。
- `StateMachineTask`：超时分支给出差额反馈。
- 版本号 5.3.0：plugin.yml / 构建脚本 / kkop.js / README 已同步。
- 字节码仍锁定 Java 17（`--release 17`），兼容 1.20.1 服务端。

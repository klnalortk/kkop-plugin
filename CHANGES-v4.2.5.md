# KKOP v4.2.5 全量修复对照表

## 一、严重 Bug（🔴）

### B1 — 调戏「喵～」永远不生效 ✅ 已修

**位置**：`PlayerListener.onChat`

**根因**：`AsyncPlayerChatEvent` 中，若先 `setFormat()` 把消息拼死，
之后 `setMessage()` 的修改会被完全忽略。

**修法**：颠倒顺序，且 format 必须用占位符：

```java
// 1) 先算出最终消息并 setMessage
String message = event.getMessage();
if (meow) message = message + " 喵～";
event.setMessage(message);

// 2) 再 setFormat，用 %2$s 占位符（Bukkit 会代入 step1 的最终值）
event.setFormat(tag + " " + "%1$s" + ": " + "%2$s");
```

关键：`%2$s` 引用的是"处理后"的消息；旧代码直接拼 `event.getMessage()` 是字符串快照，追加内容必丢。

---

### B2 — 重启后投票资格表重建失败 ✅ 已修

**位置**：`VoteService.castVote`

**根因**：资格表为空时按"当前在线 rank≥1 玩家"重建，若此时无 rank1+ 在线则仍为空，
之后所有普通玩家 `containsKey` 检查失败 → 投不了票（假死）。

**修法**（三重）：

1. `eligibleVoters` 写入 `votes.json` 持久化（`saveVotes` / `loadVotes` 双向）
2. `castVote` 时空表按 `eligible-min-rank`（默认 0 = 所有在线玩家）重建，
   且投票人若当前在线且合格则直接补入
3. 新增 `refreshEligibilityFor(player)`，玩家上线时自动补进所有进行中的投票
   （`PlayerListener.onJoin` 调用）

---

### B3 — 公示期「永久」标记重启后丢失 ✅ 已修

**位置**：`PlayerRepository.saveAll / loadAll`

**修法**：`saveAllInternal` 写 `noticePermanent`，`loadAll` 读回。
`/kkop g kz`（永久弹劾）重启后仍为永久管理员，不会被 `admin_duration` 覆盖。

---

## 二、设计问题（🟡）

### D1 — 弹劾语义 ✅ 保持现状（按你的选择）

保持「发起人自己上位成 rank1」，但做成**可配置**，随时可切：

```yaml
impeach:
  mode: self_promote    # self_promote=自己上位(当前)  dethrone=拉现任下台
  dethrone-action: demote   # mode=dethrone 时：demote/revoke/puppet
  promote-requester: true
```

想改成传统弹劾，把 `mode` 改成 `dethrone` 即可，无需改代码。

---

### D2 — 任何玩家都能发起弹劾 ✅ 已修

原校验 `getRank() < 0` 恒为 false（rank 最小为 0），等于没校验。

现改为：
- 拦截「同一玩家已有进行中投票」
- 新增 `vote.min-rank-to-start`（默认 0 = 保持开放；改 1 可禁止新号发起）
- 配合 `cooldown.impeach_ms`（3 天）防刷屏

---

### D3 — min_votes:2 + 只有 rank1+ 可投 → 小服玩不动 ✅ 已修

- `vote.eligible-min-rank` 默认 **0**（所有在线玩家都能投票，不再限 rank1+）
- `vote.min_votes` 默认 **1**
- `vote.auto-adjust-min-votes: true` —— `checkPassed` 会把 min_votes
  自动下调到「不超过具备资格的人数」，只有 1 个可投玩家时按 1 处理
- 新增 `effectiveMinVotes()` 对外展示收敛后的实际票数

---

### D4 — /kkop gz 只能靠服主手动批 ✅ 已修

`StateMachineTask` 原来 `IMPEACH_CONFIRM` 直接 `continue` 跳过，服主不上线就永远挂着。

现新增超时自动裁定：

```yaml
vote:
  server-confirm-auto-action: reject   # reject=驳回(默认)  approve=通过  none=仅失效
```

超时后按配置自动处置，并通知发起人与后台日志。

---

### D5 — disabled-native 是死配置 ✅ 已修

原来代码从未读取，`CommandListener` 只用 `authorization.dangerous-commands`。

现已生效，支持**映射式**（原版命令 → 替代命令）：

```yaml
disabled-native:
  op: kkopop      # 玩家打 /op 时自动改用 kkopop
```

也兼容旧列表式 `[op, deop]`（无替代命令时直接拦截并提示）。

---

### D6 — 傀儡授权只能给一个人 ✅ 已修

`puppet.allowed_player` 是全局单值，只能记一个人，换人就顶掉旧的。

改为列表 `puppet.allowed-players`，并新增子命令：

```
/kkopmme <玩家>          添加
/kkopmme remove <玩家>   移除
/kkopmme list            查看
```

启动时自动把旧单值 `puppet.allowed_player` 迁移到列表并清空旧键（向后兼容）。

---

### D7 — revokeOwner 与 puppetize 的 rank 处理不一致 ✅ 已修

| 方法 | 修复前 | 修复后 |
|---|---|---|
| `revokeOwner` | 保留原 rank（可能留 rank3） | 保留原 rank（符合"撤销服主"语义），但**强制去 OP** |
| `puppetize` | 强制 rank3 | 记录 `originalRank`，架空时设为 rank3 |
| `restoreFromPuppet` | 无 | 新增：解除架空时**还原到 originalRank** |

关键差异：`puppetize` 是"临时夺权"故需记原始档位以便还原；
`revokeOwner` 是"撤销"故保留其既有管理档位。两者都强制 `stripOp()`。

---

## 三、权限判断不一致（🟡）

### P1 — CommandListener 与各命令内部判据不同 ✅ 已修（按你的选择）

原来 `kkop.manage / server / puppet` 的 `default: op`，
导致普通 OP 能 `/stop` `/op`（被拦截器放行）却用不了 `/kkops`。

**修法**：三者的 `default` 全部改为 **false**，
只有 KKOP 认定的有效服主（由 `/kklctpop` 授予）才持有。
普通 OP 不再拥有任何 KKOP 管理权限，也不能执行高危命令。

---

## 四、运行时限制（⚪，已知行为）

| 编号 | 限制 | 状态 |
|---|---|---|
| R1 | 验证码纯内存，重启后失效 | 已知，玩家重新 `/kkop cc` 即可 |
| R2 | `/kklctpop` 只支持在线玩家 | 已放宽：支持离线玩家（按名字查 OfflinePlayer） |
| R3 | 任期检查只对在线玩家 | 已修：`checkAllTerms` 改用 `getAllIdentities()` 遍历全部已知身份（含离线） |
| R4 | `setRank` 每次全量重写 players.json | 已修：改为脏标记 + 后台周期 flush（默认 30s），关键操作 `flushNow()` 立即落盘 |

---

## 五、rank 分级（已核对，与你的描述一致）

| rank | 能力 |
|---|---|
| rank0 | help / list / me / msg / tell / w + kkop.use |
| rank1 | rank0 + **tp / teleport** |
| rank2 | rank1 + time / weather / kill / say / title / particle / playsound / effect / enchant / scoreboard / whitelist |
| rank3 | `bukkit.command.*`（等同完整 OP） |

---

## 六、显示标签（含「高阶萌妹」）✅ 已实现并即时刷新

`DisplayUtil.buildTag()` 判定顺序：

```
customTag > 笨服主 > 服主 > rank3(高阶萌妹) > 无
```

实测输出：

```
rank3 非服主  -> [高阶萌妹]     ← 你要的这个
有效服主      -> [服主]
笨服主        -> [被控制住的笨服主喵]
```

**刷新时机**（修复前只有登录时刷新，改权限后必须重进才生效）：
`setRank` / `grantOwner` / `revokeOwner` / `puppetize` / `restoreFromPuppet` /
`/kkTBF` 改标签 / 任期到期 / 弹劾落定 —— 全部调用 `DisplayUtil.refresh()`。

---

## 编译验证

- javac 17 编译 **0 error**
- 产物字节码 `major version 61`（Java 17）
- 56 个插件类，含 `plugin.yml` / `config.yml`

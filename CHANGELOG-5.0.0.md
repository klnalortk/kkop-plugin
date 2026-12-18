# KKOP v5.0.0 完整变更日志

> 从 v3.0.0 → v4.2.2 → v5.0.0 的全量整合版。
> 版本号已在 `build.gradle` / `plugin.yml` / `config.yml` / `README.md` 四处统一为 5.0.0。

---

## 零、构建体系（Gradle → 零依赖 javac）

| 项 | 说明 |
|---|---|
| 原因 | 项目缺 `gradle/wrapper/gradle-wrapper.jar`，`gradlew.bat` 必然报 `Could not find or load main class` |
| 方案 | 新增三个等价构建脚本，直接用 JDK 自带 `javac` + `jar` |
| 脚本 | `build.bat`（CMD 双击）/ `build.ps1`（PowerShell）/ `build.sh`（Linux） |
| JDK 查找 | `JAVA_HOME` → PATH → 常见安装目录 → `.minecraft\runtime\java-runtime*`（启动器自带 JDK） |
| 字节码锁定 | `--release 17`，产物恒为 `major version 61` |
| 依赖 | Gson 合并进产物；paper-api 仅编译期，不打进 jar |

踩过的坑（已全部修掉）：

| 坑 | 修法 |
|---|---|
| PowerShell `@$` 展开运算符 | 参数改为数组传参 |
| `.bat` 加 BOM 被 cmd 按 GBK 读成「锘」 | `.bat` 纯 ASCII 无 BOM；`.ps1` 必须带 BOM |
| javac 版本号解析为空 | 改用 PowerShell 正则提取 |
| paper-api SNAPSHOT 下载失败 | 新增 `extract-api.bat/ps1` 从服务器提取，或从 `SERVER_DIR` 扫描 |
| 坏 jar 导致 571 个 `程序包 org.bukkit 不存在` | 编译前校验 PK 头 + 必须含 `org/bukkit/Bukkit.class`，坏文件自动删除并恢复 |

---

## 一、源码层面：编译错误（5 个）

| 位置 | 错误 | 修法 |
|---|---|---|
| `KkopPlugin.java:125` | 裸 `CommandExecutor` 未 import | 补 import |
| `VoteService.java:25` | 裸 `Bukkit` 未 import | 补 import |
| `KkopCommand.java:44` | `createVote(uuid,"impeach")` 类型不符 | 改传 `VoteType` |
| `KkopCommand.java:53` | `"impeach_confirm"` 枚举不存在 | 新增 `IMPEACH_CONFIRM` |
| `KktptcomCommand.java:21` | 同上 | 改传枚举 |

附带修掉 lambda 捕获问题（`cmd` 重复赋值导致 not effectively final）。

---

## 二、乱码（44 处受损文案）

**根因**：源码字符串字面量里每个非 ASCII 字符后插了 `0x20`，不是编码配置问题（已排除 UTF-8/GBK/UTF-16/UTF-32 全部常见链）。

典型：
```
期望: e4bb85 e99990 ...      仅限...
实际: e4bb85 20 e99990 20 ... 仅 限 ...
```

修复内容：
- 44 条文案清洗还原（含形近字 `弹勃` → `弹劾`）
- 颜色码被空格破坏（`"§ 6★"` → `"§6★"`），否则原样显示为 `§ 6`
- 全量扫描确认无 NUL/控制字符，所有文件 UTF-8 无 BOM

---

## 三、严重 Bug（🔴 3 个）

### B1 调戏「喵～」永远不生效
`AsyncPlayerChatEvent` 中先 `setFormat` 拼死消息，后 `setMessage` 被完全忽略。
**修法**：先 `setMessage` 追加内容，再 `setFormat`，且必须用 `%2$s` 占位符。

### B2 重启后投票资格表重建失败（投票假死）
资格表按"在线 rank≥1"重建，无人则仍空 → 之后所有人 `containsKey` 失败。
**修法**：资格表持久化进 `votes.json` + `castVote` 兜底补入 + 新增 `refreshEligibilityFor`（上线自动补）。

### B3 公示期「永久」标记重启后丢失
`/kkop g kz` 重启后变时效管理员。
**修法**：`saveAllInternal` 写 `noticePermanent`，`loadAll` 读回。

---

## 四、设计问题（🟡 7 个）

| 编号 | 问题 | 修法 |
|---|---|---|
| D1 | 弹劾语义 | 保持"自己上位"，改为可配置 `impeach.mode`（`self_promote` / `dethrone`） |
| D2 | rank0 也能发起弹劾（原 `getRank()<0` 恒 false） | 新增 `vote.min-rank-to-start` + 重复发起拦截 |
| D3 | min_votes:2 + 仅 rank1+ 可投 → 小服玩不动 | `eligible-min-rank:0`、`min_votes:1`、`auto-adjust-min-votes` 自动收敛 |
| D4 | `/kkop gz` 只能服主手动批 | 新增超时自动裁定 `server-confirm-auto-action: reject/approve/none` |
| D5 | `disabled-native` 是死配置 | 改为映射式生效（`op: kkopop`），兼容旧列表式 |
| D6 | 傀儡授权只能给一人 | 单值 → 列表 `puppet.allowed-players`，新增 `/kkopmme remove\|list`，自动迁移旧配置 |
| D7 | revokeOwner / puppetize 的 rank 处理不一致 | `puppetize` 记 `originalRank`，新增 `restoreFromPuppet` 还原档位 |

---

## 五、权限与 OP

### P1 权限判据不一致
`kkop.manage/server/puppet` 原 `default: op`，普通 OP 能 `/stop` `/op` 却用不了 `/kkops`。
**修法**：三者 `default` 全部改为 `false`，只有 `/kklctpop` 授予的有效服主持有。

### OP 权限优先级（`/deop` 没效果）
Bukkit 中 `isOp()==true` 拥有所有权限且**优先于任何 PermissionAttachment**。原 `/deop` 只改 rank 从不 `setOp(false)`。
**修法**：新增 `stripOp()`，严格顺序 `setOp(false)` → `recalculatePermissions()`，在 6 处降权路径调用。

### 架空后笨服主一句 `/op` 夺权
rank3 含 `bukkit.command.*` 通配放行 `/op`。
**修法** 四层防护：
1. `applyPuppet()` 在 rank3 基础上显式 `false` 否定 9 个 OP 节点
2. `puppet-denied` 补上 `op`/`deop`/`kkopop`
3. 拦截器兜底：凡 OP 类指令非有效服主一律拦截
4. 登录时 `enforceNoOp()` 强制收敛

---

## 六、rank 分级失效（本次重点）

**根因**：拦截器只放行"有效服主"，从未调用 `hasPermission(rank, cmd)`；而 `dangerous-commands` 黑名单恰好包含 rank1/2/3 的全部差异化能力 → 三档全被拦，表现完全一致。

**雪上加霜**：`hasPermission()` 末尾 `|| nodes.contains("kkop.use")`，而 `kkop.use` 每档都有 → 恒返回 true。

**修法**：
- 拦截器新增 `if (pm.hasPermission(rank, cmdName)) return;`
- `hasPermission` 去掉误判，兼容 `minecraft.command.*` 前缀
- `applyRank` 双前缀挂载（`bukkit.command.X` ⇄ `minecraft.command.X`）

**实测矩阵**：

```
命令         rank0  rank1  rank2  rank3
tp            ✗      ✓      ✓      ✓
time/weather  ✗      ✗      ✓      ✓
kill/effect   ✗      ✗      ✓      ✓
gamemode      ✗      ✗      ✗      ✓
fill/give     ✗      ✗      ✗      ✓

可用数：1/15 → 3/15 → 12/15 → 15/15
```

新增 `/kkop perm` 实时自检自己档位能执行哪些命令。

---

## 七、广播与消息可见性

新增 `Notifier` 统一出口，替换全部 7 处 `Bukkit.broadcastMessage`：

| 方法 | 可见范围 |
|---|---|
| `console()` | 只写后台日志 |
| `tell()` | 只发给指定玩家 |
| `announce()` | 受 `general.broadcast.enabled` 控制（默认 false = 只进后台） |
| `alertStaff()` | 有效服主 + 后台 |

安全告警从"遍历所有玩家"改为 `alertStaff()`，"谁被拦截"不再公开。

---

## 八、显示标签（含「高阶萌妹」）

`DisplayUtil.buildTag()` 判定顺序：

```
customTag > 笨服主 > 服主 > rank3(高阶萌妹) > 无
```

实测：
```
rank3 非服主 -> [高阶萌妹]
有效服主     -> [服主]
笨服主       -> [被控制住的笨服主喵]
```

**刷新时机**（旧版只有登录时刷新，改权限要重进才生效）：
`setRank` / `grantOwner` / `revokeOwner` / `puppetize` / `restoreFromPuppet` /
`/kkTBF` / 任期到期 / 弹劾落定 —— 全部调 `refresh()`。

---

## 九、运行时限制（R1–R4）

| 编号 | 状态 |
|---|---|
| R1 验证码重启失效 | 已知行为，重新 `/kkop cc` 即可 |
| R2 `/kklctpop` 只支持在线 | **已修**：支持离线玩家 |
| R3 任期检查只对在线 | **已修**：`checkAllTerms` 遍历全部已知身份 |
| R4 setRank 全量重写 json | **已修**：脏标记 + 后台 30s flush，关键操作 `flushNow()` |

---

## 编译验证

- javac 17 编译 **0 error**
- 产物字节码 `major version 61`（Java 17）
- 43 个源文件 / 约 3800 行

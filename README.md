# KKOP v5.3.0 - 权限 / 弹劾 / 接管插件

Minecraft 服务端（Bukkit / Spigot / Paper / Arclight 1.20.1）的治理插件：
分级权限（rank 0-3）、服主制度（正式服主 / 笨服主）、弹劾投票、验证码与投票接管、
审计日志与高危指令拦截。

## v5.1.0 完善修订（本仓库整理）

本次发布在 v5.1.0 源码基础上做了如下完善：

- **文案修正**：3 处「玩玩」笔误改为「恭喜」；投票状态与列表中的错别字「弹劧」改为「弹劾」
- **AuditService**：审计日志写入强制 UTF-8（原 `FileWriter` 在中文 Windows 上按 GBK 落盘，中文会乱码）
- **TeaseManager**：修复 `consumeTeaseChat` 在无计数时误返回 true 的原子计数 bug
- **/kktptcom mm**：补齐与 `/kkop g` 一致的冷却 + 重复发起检查，堵住绕过 `cooldown.takeover_ms` 刷投票的漏洞
- **security.force-strip-op-on-join**：配置真正生效（此前是死配置）
- **Tab 补全**：`/kkhup` 第二参数改为冷却项候选；`/kkopaudit`、`/kkopmme` 候选完善
- **KubeJS 脚本**：版本标注更新为 5.1.0
- **新增** `.gitignore`、`CHANGELOG-5.1.0.md`

## v5.2.0 功能增强（本仓库整理）

- **投票即时结算**：投票达标后立即应用结果（原实现要等下一次 60 秒状态机巡检）
- **离线结果补发**：弹劾投票通过时若发起人离线，结果暂存（`outcomeApplied` 持久化），上线时自动补发；投票接管改为支持离线授予
- **服主任期到期提醒**：进入 `owner.expiry-warning-ms`（默认 10 分钟）窗口后，每 5 分钟给服主发称号 + 聊天提醒
- **`/kkop bc <消息>`**：服主全服公告，前缀由 `general.broadcast.prefix` 配置（支持 & 颜色码）
- **`/kkop reload`**：配置热重载 —— 冷却 / 投票 / 广播等设置无需重启即可生效，落盘间隔（`storage.flush-interval-ticks`）同步调整
- **Tab 补全与帮助**：`/kkop` 候选补充 `bc` / `reload`，帮助文本与 `config.yml` 注释同步更新

## v5.2.1 笨服主特效（本仓库整理）

- **成就解锁**：服主被架空为笨服主（`/kkopmmmiaomiao` 或弹劾 dethrone-action=puppet）时，触发称号 + 聊天成就提示「被控制的笨服主」
- **紫色气泡**：笨服主周围持续冒出紫色气泡粒子（SPELL_WITCH + PORTAL），每 0.5 秒一圈，一眼就能认出谁被控制住了
- **配置开关**：`puppet.effect: false` 可完全关闭（成就与粒子都不显示）
- 特效由新增的 `PuppetEffectTask` 后台任务驱动，无声音、无伤害、不改游戏状态

## v5.3.0 弹劾系统增强（本仓库整理）

- **弹劾理由**：`/kkop g <理由>`、`/kkop g kz <理由>`、`/kkop gz <理由>`，理由（上限 100 字）会显示在发起通知、投票状态和服主确认提示里，并随 votes.json 持久化
- **服主被弹劾警告**：`impeach.mode: dethrone` 模式下，被弹劾的在线服主会收到称号 + 聊天醒目警告
- **公示期公开查询**：`/kkopvote` 底部显示所有公示期玩家及剩余时间，谁快上位一目了然
- **催票名单**：投票发起人执行 `/kkopvote` 可看到"尚未投票"的在线玩家名单
- **失败反馈**：投票超时会明确提示"还差 X 张赞成票"或"赞成率未达标"

## 架构
```
com.kkop
├── KkopPlugin                  # 主类，注册指令/监听器/定时任务
├── domain/                     # 统一领域模型（唯一身份真相源）
│   ├── PlayerIdentity          # rank/owner/ownerState/term/customTag/impeachment
│   ├── OwnerState              # NORMAL / PUPPET
│   ├── VoteSession             # 投票会话（含 votes + eligibleVoters + 状态机）
│   ├── VoteStatus              # PENDING/PASSED/REJECTED/EXPIRED/CANCELLED
│   ├── VoteType                # IMPEACH / TAKEOVER
│   └── TakeoverSession         # per-player 验证码接管会话
├── service/                    # 业务逻辑层（唯一修改入口）
│   ├── IdentityService         # 解析玩家身份
│   ├── AuthorizationService    # 统一权限判断（puppet-denied 配置化）
│   ├── RoleService             # rank/owner/puppet 变更统一入口
│   ├── TakeoverService         # 验证码接管（SecureRandom + 日志不打印码）
│   ├── VoteService             # 投票（min_votes/min_yes_ratio 生效+防重复+固定资格）
│   ├── AuditService            # 审计日志 audit.log
│   └── CooldownManager         # 冷却时间管理
├── repository/
│   └── PlayerRepository        # 数据持久化（players.json + votes.json，原子保存）
├── permission/
│   └── PermissionManager       # Bukkit PermissionAttachment 动态节点
├── listener/
│   ├── PlayerListener          # 合并：标签显示 + OP单向同步 + 任期检查
│   └── CommandListener         # 危险命令兜底拦截
├── task/
│   └── StateMachineTask        # extends BukkitRunnable，按 VoteType 分支
└── command/                    # 17 个指令执行器
```

## v4.0.1 相对 v4.0.0 的清理（仅架构迁移，不加新功能）
- P0 编译修复：StateMachineTask 改 extends BukkitRunnable；VoteSession 加 getCreatedAt()；VoteType 枚举化
- 删除旧世界残骸：data/DataManager、PermissionAttachmentManager、PermissionListener、TagListener、OpOverrideListener、ImpeachTask、PermissionSyncTask、RankPermissions
- P1 数据层修复：savePlayer() 真正持久化；impeachmentCount 正确加载（不再 increment 误用）；termStart 保存/加载；votes 原子保存
- P2 治理逻辑：min_votes/min_yes_ratio 真正生效；投票资格创建时锁定；防重复投票；StateMachine 按 VoteType 分支执行
- 配置化：笨服主拦截指令改读 authorization.puppet-denied

## 构建脚本 v2 修复说明（2026-10-04）

第一版脚本在 Windows 上跑不起来，两个根因完全不同：

### 1. build.ps1 —— PowerShell splatting 语法冲突

报错：
```
无法使用展开运算符"@"以在表达式中引用变量。只能将"@$"作为命令的参数。
```

原因：原脚本第 117 行写成
```powershell
& $javac ... "@$(Join-Path $BuildDir 'sources.txt')"
```
`@` 在 PowerShell 的参数位置是**展开运算符（splatting）**标记，
`@$(...)` 会触发解析歧义。

修复：改为数组传参，彻底不用 `@file`：
```powershell
$javacArgs = @('-encoding','UTF-8','-nowarn','-cp',$cp,'-d',$ClassesDir) + $sources
& $javac $javacArgs
```
39 个源文件路径合计约 3.9 KB，远低于 Windows 命令行 8192 上限，安全。

同时 `jar` 打包也改为数组传参，避免路径含空格时出错。

另外：build.ps1 **必须保留 UTF-8 BOM**，否则 Windows PowerShell 5.1
会按 ANSI(GBK) 读取，中文全部变乱码。文件已带 BOM（efbbbf）。

### 2. build.bat —— UTF-8 中文被 CMD 按 GBK 解码

报错：每一行中文注释都变成"命令不存在"，例如
```
'夈€傛湰鑴氭湰鐩存帴鐢?javac' 不是内部或外部命令
```

原因：Windows CMD 用代码页 936(GBK) 逐行读取 .bat。
UTF-8 中文注释被按 GBK 解码后，产生的是**合法 GBK 字符**，
它们出现在行首就会被当成命令执行，整份脚本结构被打散。
脚本里的 `chcp 65001` 也救不了——CMD 已经用 GBK 解析完了。

修复：**build.bat 改为纯 ASCII 英文注释**（已校验 0 个非 ASCII 字节）。
CMD 无论什么代码页都能正确执行。

> 结论：Windows 批处理脚本里不要写中文注释，这是 CMD 的硬限制。
> 中文说明统一放在 README.md。

### 适用版本
- Windows PowerShell 5.1 ✅（需 BOM，已加）
- PowerShell 7 ✅
- 都执行 `Set-ExecutionPolicy -Scope Process Bypass` 后再运行

## 构建（新：不依赖 Gradle）

gradlew.bat 无法使用的原因：项目里只有 `gradle/wrapper/gradle-wrapper.properties`，
缺少 `gradle-wrapper.jar`，所以会报
`Could not find or load main class org.gradle.wrapper.GradleWrapperMain`。

因此提供三个独立构建脚本，直接用 JDK 的 javac + jar 构建，**不需要下载 Gradle**：

| 脚本 | 环境 | 用法 |
|---|---|---|
| `build.ps1` | Windows PowerShell（推荐） | `Set-ExecutionPolicy -Scope Process Bypass` 后 `.\build.ps1` |
| `build.bat`  | Windows CMD | 双击即可 |
| `build.sh`   | Linux / macOS | `chmod +x build.sh && ./build.sh` |

三个脚本做的事完全相同：
1. 定位 JDK 17（JAVA_HOME → PATH → 常见安装目录）
2. 下载 `gson-2.10.1.jar` 与 `paper-api-1.20.1.jar` 到 `libs/`（已存在则跳过）
3. `javac -encoding UTF-8` 编译全部源码
4. 复制 `src/main/resources`，并把 Gson 合并进产物
5. 打包为 `build/libs/kkop-plugin.jar`

> paper-api 是 SNAPSHOT，官方仓库文件名带时间戳，自动下载可能失败。
> 失败时按脚本提示手动下载放进 `libs/paper-api-1.20.1.jar` 即可，
> 也可以直接复制服务端自带的 spigot-api / paper-api jar。

若你补齐了 `gradle-wrapper.jar`，仍可用原方式：`gradlew.bat build`（Gradle 7.6.4 + Java 17）。

## v4.2.3 修复内容

编译层面（原项目无法通过 javac）：
- `KkopPlugin` 补 `import org.bukkit.command.CommandExecutor`
- `VoteService` 补 `import org.bukkit.Bukkit`
- `VoteType` 增加 `IMPEACH_CONFIRM` 枚举
- 三处 `createVote` 改为传递 `VoteType` 枚举而非字符串
- `CommandListener` 中提取 `final cmdName` 修复 lambda 捕获

功能层面：
- 公示期真正生效（写入 noticeEnd，到期才授予 rank 1）
- `/kkop g kz` 永久弹劾的 permanent 参数真正传递并持久化
- `/kkops` 同意后走公示期授予 rank 1，不再错误地直接 grantOwner
- `authorization.puppet-denied` 配置真正被拦截器读取
- 重启后投票资格表自动重建（原会导致所有人无法投票）
- 同一玩家重复发起投票的拦截修复

## 重要：脚本必须保存为 UTF-8 with BOM

Windows PowerShell 5.1 与 cmd.exe 默认按系统 ANSI（简体中文系统是 GBK）读取脚本文件。
若脚本是无 BOM 的 UTF-8，中文会被错误解码，表现为：

- PowerShell：中文消息变成 `缂栬瘧澶辫触...` 这类乱码，并报 `UnexpectedToken / 展开运算符` 错误
- cmd.exe：`rem` 注释行被误当成命令执行，刷屏 `'xxx' 不是内部或外部命令`

颁发的三个脚本已带 BOM。若你用记事本/VSCode 另存过，**务必重新确认编码是 UTF-8 with BOM**。
VSCode：右下角编码按钮 -> "Save with Encoding" -> "UTF-8 with BOM"。

## 手动兜底方案（脚本都失败时）

若脚本始终跑不通，可直接在项目目录下手敲以下三条命令：

```bat
:: 1. 准备依赖：把 gson-2.10.1.jar 与 paper-api-1.20.1.jar 放进 libs\
::    （paper-api 可从服务端目录复制 spigot-api / paper-api 改名而来）

:: 2. 编译
mkdir build\classes
dir /s /b src\main\java\*.java > build\sources.txt
javac -encoding UTF-8 -nowarn -cp "libs\paper-api-1.20.1.jar;libs\gson-2.10.1.jar" -d build\classes "@build\sources.txt"

:: 3. 复制资源 + 合并 Gson + 打包
xcopy /e /y /q src\main\resources\* build\classes\
mkdir build\_gson && cd build\_gson && jar xf ..\..\libs\gson-2.10.1.jar && cd ..\..
rmdir /s /q build\_gson\META-INF
xcopy /e /y /q build\_gson\* build\classes\
cd build\classes && jar cf ..\libs\kkop-plugin.jar .
```

PowerShell 5.1 版本注意：`"@build\sources.txt"` 必须写成 `'@' + $sourcesFile` 再作为参数传入，
直接写 `"@$var"` 会被当作展开运算符而报 `UnexpectedToken`。

## paper-api 下载失败的解决办法（最常见卡点）

`paper-api` 是 SNAPSHOT 版本，官方仓库的文件名带时间戳，自动下载**经常失败**。
本仓库已随包附带 `libs/paper-api-1.20.1.jar`（真实的 Bukkit API 1.20.1-R0.1）与
`libs/gson-2.10.1.jar`，因此正常情况下你**不需要下载任何东西**，
解压后直接 `build.bat` 即可构建成功。

### 关于附带的依赖 jar

- `libs/paper-api-1.20.1.jar` 是真实的 Bukkit/Paper API（1.20.1-R0.1）
- `libs/adventure-api-4.14.0.jar`、`libs/adventure-key-4.14.0.jar`、`libs/bungeecord-chat-1.20-R0.1.jar`
  是 paper-api 的编译期传递依赖（方法签名解析需要），与 paper-api 一样不会打进产物
- `libs/gson-2.10.1.jar` 是运行时依赖，会被合并进 `kkop-plugin.jar`（无需服务器另行安装 Gson）
- 若你升级服务端版本（如 1.21.x），请按下一节替换成对应版本的 API jar

### 换成真实 jar（推荐）

最快的方式是从你的 Arclight 服务器里找。设一个环境变量指向服务器目录，脚本会自动扫描：

```bat
set SERVER_DIR=D:\errdzg\MSL\Server5
build.bat
```

```powershell
$env:SERVER_DIR = "D:\errdzg\MSL\Server5"
.\build.ps1
```

脚本会递归扫描该目录下所有 jar，找含 `org/bukkit/Bukkit.class` 的那个并自动复制为
`libs\paper-api-1.20.1.jar`。

想手动找是哪个 jar，执行：

```powershell
$env:SERVER_DIR = "D:\errdzg\MSL\Server5"
Add-Type -AssemblyName System.IO.Compression.FileSystem
Get-ChildItem -Path $env:SERVER_DIR -Recurse -Filter *.jar | ForEach-Object {
  try {
    $z = [System.IO.Compression.ZipFile]::OpenRead($_.FullName)
    $h = $z.Entries | Where-Object { $_.FullName -eq "org/bukkit/Bukkit.class" } | Select-Object -First 1
    $z.Dispose()
    if ($h) { Write-Host $_.FullName }
  } catch { }
}
```

把输出的路径复制为 `libs\paper-api-1.20.1.jar` 即可（脚本检测到已存在会跳过下载）。

## 更换 paper-api jar（版本升级时）

仓库附带的 `libs\paper-api-1.20.1.jar` 对应 Minecraft 1.20.1。若你升级了服务端
版本或需要其它 Bukkit API，可按本节方法替换成新的 jar。

### 为什么不能直接下载

paper-api 是 SNAPSHOT 版本，仓库里的真实文件名带时间戳
（`paper-api-1.20.1-R0.1-20230612.114412-xx.jar`），固定名
`paper-api-1.20.1-R0.1-SNAPSHOT.jar` 无法直接下载。
且 papermc.io / spigotmc.org / maven central 在国内常被拦截。

### 正确做法：从你自己的 Arclight 服务器提取

**你的服务器里本来就有完整的 Bukkit API** —— Arclight 就是为了提供它而存在的。
本包提供两个提取脚本，二选一：

```bat
:: CMD 版（推荐，不受 PowerShell 执行策略影响）
set SERVER_DIR=D:\errdzg\MSL\Server5
extract-api.bat
```

```powershell
:: PowerShell 版
$env:SERVER_DIR = "D:\errdzg\MSL\Server5"
.\extract-api.ps1
```

也可以直接把服务器目录作为参数传入：

```bat
extract-api.bat "D:\errdzg\MSL\Server5"
```

脚本做的事：

1. 递归扫描服务器目录下所有 `.jar`
2. 找到含 `org/bukkit/Bukkit.class` 的那一个（用 zip 索引查，不解压）
3. 提取其中 `org/bukkit/**` 的全部类与资源
4. 重新打包为 `libs\paper-api-1.20.1.jar`

产出的是**真实 API**（不是桩），体积通常几百 KB 到几 MB。

### 已知局限

- 只提取 `org/bukkit/**`。若 Bukkit API 的某些签名引用了外部包
  （如 `org/jetbrains/annotations`），编译时可能报 `cannot access XXX`。
  解决办法：把那个包也一起提取，或改为直接复制整个源 jar：

  ```bat
  copy "<脚本扫描到的那个 jar 路径>" libs\paper-api-1.20.1.jar
  ```

  作为编译期 classpath，直接用整个大 jar 也是可以的。

- 扫描大目录（几十 GB 的服务器）可能耗时较久，属正常现象。

### 验证

提取完成后运行 `build.bat`，若看到 `Skip (exists): libs\paper-api-1.20.1.jar`
并一路编译到底，即成功。

## 故障排查：编译报「程序包 org.bukkit 不存在」

这是最典型的失败现象，往往是**一次报几百个错误**：

```
错误: 程序包org.bukkit不存在
错误: 找不到符号  符号: 类 JavaPlugin / Player / CommandExecutor
```

### 根因

`libs\paper-api-1.20.1.jar` **文件存在，但里面没有 org/bukkit**。

常见来源：

| 原因 | 说明 |
|---|---|
| 下载到 HTML 错误页 | 仓库拒绝访问时返回网页，被当成 jar 存下 |
| 0 字节 / 截断文件 | 上一次下载中断，`build.bat` 只看文件存在就 Skip |
| 下错文件 | 例如存成了 `maven-metadata.xml` 改名而来 |
| 提取脚本失败 | 旧版 `extract-api.bat` 会把 PowerShell 报错文字当成 jar 路径 |

**关键点**：Bukkit API 是 `compileOnly` 依赖，classpath 里没有它时 javac 找不到任何
`org.bukkit.*`，于是每个引用处都报错 —— 所以错误数量会多达几百条，看着吓人但只有一个原因。

### 自查（一行命令）

```powershell
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z = [System.IO.Compression.ZipFile]::OpenRead("$PWD\libs\paper-api-1.20.1.jar")
$z.Entries | Where-Object { $_.FullName -eq "org/bukkit/Bukkit.class" } | Select-Object -First 1
$z.Dispose()
```

**没有任何输出 = 这个 jar 是坏的**，删掉重来。

也可以看文件大小：正常的 Bukkit API jar 通常几百 KB 到几 MB；
几 KB 或几十字节一定是坏的。

### 现在的自动防护

`build.bat` / `build.ps1` 都会在编译前做两层校验：

1. PK 头（`50 4B`）—— 排除 HTML 错误页和非 zip 文件
2. 必须含 `org/bukkit/Bukkit.class` —— 排除"下错文件"

校验不过会**自动删除坏文件**并尝试从 `SERVER_DIR` 重新扫描恢复，
不会再带着坏 classpath 冲进 javac 刷几百条错误。

### 手动修复（最可靠）

删掉坏文件，然后从你的 Arclight 服务器直接复制：

```powershell
# 1. 找出服务器里含 Bukkit API 的 jar
$env:SERVER_DIR = "D:\errdzg\MSL\Server5"
Add-Type -AssemblyName System.IO.Compression.FileSystem
Get-ChildItem -Path $env:SERVER_DIR -Recurse -Filter *.jar | ForEach-Object {
  try {
    $z = [System.IO.Compression.ZipFile]::OpenRead($_.FullName)
    $h = $z.Entries | Where-Object { $_.FullName -eq "org/bukkit/Bukkit.class" } | Select-Object -First 1
    $z.Dispose()
    if ($h) { Write-Host $_.FullName }
  } catch { }
}

# 2. 复制输出的那个路径（整包复制，不要只抽 org/bukkit）
Copy-Item "<上一步输出的路径>" "libs\paper-api-1.20.1.jar" -Force

# 3. 重新构建
.\build.bat
```

> 整包复制比只提取 `org/bukkit/**` 更稳：Bukkit API 的部分签名会引用
> `org/jetbrains/annotations` 等外部包，只抽子集可能报 `cannot access XXX`。
> 反正它只是编译期 classpath，不会被打进产物 jar。

## 构建（旧：Gradle 方式，需补齐 wrapper jar）
gradlew.bat build   （Gradle 7.6.4，Shadow 7.1.2，Java 17，UTF-8 编译）
产物：build/libs/kkop-plugin.jar

## 部署
1. kkop-plugin.jar -> plugins/
2. kkop.js -> kubejs/startup_scripts/
3. 首次启动后服务端窗口：kklctpop <你的名字>   （给自己首位服主权限）

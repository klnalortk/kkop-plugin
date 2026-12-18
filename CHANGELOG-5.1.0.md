# KKOP v5.1.0 变更日志

> 本文件记录 v5.1.0 发布时对源码做的完善与修复。

## 本次完善（2026-12-19）

### 文案与体验
- 修正 3 处「玩玩」笔误 → 「恭喜」（/kkopfet confirm、/kklctpop、/kkopsdd 的成功提示）
- 修正错别字「弹劧」→「弹劾」（/kkopvote 投票状态与 /kkops 列表标题）
- Tab 补全完善：/kkhup 第二参数改为冷却项候选；/kkopaudit、/kkopmme 候选补齐（add/clear）

### 缺陷修复
- AuditService：日志写入显式 UTF-8，修复中文 Windows（GBK 默认编码）下 audit.log 中文乱码
- TeaseManager.consumeTeaseChat：修复无计数时误返回 true 的原子计数逻辑
- /kktptcom mm：补齐冷却与重复发起检查，堵住绕过 cooldown.takeover_ms 刷投票的漏洞
- security.force-strip-op-on-join 配置正式生效（此前为死配置）

### 工程
- 新增 .gitignore（排除 build/、.gradle/、*.class、*.log 与 IDE 目录）
- kkop.js 联动脚本版本标注更新为 5.1.0
- libs/ 附带真实 paper-api-1.20.1.jar 与 gson-2.10.1.jar，解压即可离线构建

## v5.1.0 相对 5.0.0 的主要改进
- 24 条命令统一 Tab 补全（KkopTabCompleter）
- /kkclear 统一去权命令（支持离线玩家）
- /kkdeop 支持离线目标
- 服务端确认弹劾超时自动裁定（vote.server-confirm-auto-action）
- 调戏笨服主系统（/kkopmiao）及失败原因提示
- /kkop perm 权限矩阵展示

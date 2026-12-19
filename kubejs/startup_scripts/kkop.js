// ============================================================================
//  kkop.js —— KubeJS 联动脚本（KKOP v5.2.1）
//  适用：KubeJS Forge 2001.6.5 + Minecraft 1.20.1
//  放置位置：kubejs/startup_scripts/kkop.js
//
//  说明：本脚本只做「提示与氛围」，不参与权限判定。
//        真正的权限 / 弹劾 / 接管逻辑全部由 kkop 插件负责，
//        避免 KubeJS 与插件双写同一套状态造成冲突。
// ============================================================================

// 统一开关：不想用联动就把这里改成 false
const KKOP_ENABLED = true;

if (KKOP_ENABLED) {
  // ---------- 玩家登录 ----------
  PlayerEvents.loggedIn(event => {
    try {
      const player = event.player;
      if (!player) return;

      const name = player.name.getString();

      // 延迟 1 秒再提示，避免与插件的首登消息挤在一起
      player.server.scheduleInTicks(20, callback => {
        try {
          if (!player.isAlive()) return;
          player.tell(Text.aqua('[KKOP] ').append(Text.white('欢迎回来，' + name + '！')));
          player.tell(Text.gray('  输入 ').append(Text.yellow('/kkop')).append(Text.gray(' 查看弹劾 / 接管指令')));
          player.tell(Text.gray('  输入 ').append(Text.yellow('/kkop g')).append(Text.gray(' 发起弹劾，')).append(Text.yellow('/kkop cc')).append(Text.gray(' 验证码接管')));
        } catch (e) { /* 单次提示失败不影响登录 */ }
      });
    } catch (e) {
      console.error('[kkop.js] loggedIn 处理异常: ' + e);
    }
  });

  // ---------- 玩家进服公告（可被其他脚本复用的工具函数） ----------
  global.kkopNotice = function (message) {
    try {
      const server = Utils.server;
      if (!server) return;
      server.tell(Text.gold('[KKOP] ').append(Text.white(message)));
    } catch (e) {
      console.error('[kkop.js] 公告失败: ' + e);
    }
  };

  // ---------- 服务端启动完成 ----------
  ServerEvents.load(event => {
    try {
      console.info('[kkop.js] KKOP 联动脚本已加载（KubeJS 2001.6.5 / MC 1.20.1）');
    } catch (e) { }
  });
}

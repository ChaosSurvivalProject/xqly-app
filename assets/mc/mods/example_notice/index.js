// 【星穹旅驿 · 乱世生存】模组示例：星穹公告牌
// 本文件演示 StarRealm Mod API v1 的标准写法；所有文案均为中文。
// 可用权限见 mod.json；不要在此直接访问 window / document / fetch。

(function () {
  'use strict';

  // 1. 注册启动前钩子：可读取配置、显示公告
  StarRealmModAPI.hooks.on('beforeLaunch', function (ctx) {
    var seen = StarRealmModAPI.config.get('welcome_seen', false);
    StarRealmModAPI.ui.addBanner({
      id: 'starrealm-welcome',
      level: 'info',
      text: seen
        ? '欢迎回到星穹旅驿 · 乱世生存。当前引擎：' + (ctx.engine === 'wasm' ? '高性能（WASM-GC）' : '兼容（JavaScript）') + '。'
        : '欢迎来到星穹旅驿 · 乱世生存自研客户端！请选择服务器后点击「启动客户端」。'
    });
    StarRealmModAPI.config.set('welcome_seen', true);
  });

  // 2. 注册引擎选定钩子：根据引擎给出性能提示
  StarRealmModAPI.hooks.on('onEngineSelected', function (ctx) {
    if (ctx.engine === 'js') {
      StarRealmModAPI.ui.addBanner({
        id: 'starrealm-engine-tip',
        level: 'warn',
        text: '当前浏览器未提供 JSPI 或已选择兼容模式，已自动切换到 JavaScript 引擎；游戏内容与联机协议与高性能版一致。'
      });
    }
  });

  // 3. 添加启动页扩展面板
  StarRealmModAPI.ui.addPanel({
    id: 'starrealm-guide',
    title: '联机小贴士',
    bodyHtml: '<p>首次进入请确认服务器地址为 <code>wss://</code> 开头的加密地址。</p>'
      + '<p>低配设备建议在「性能档位」中选择「省电兼容」，可明显降低显卡与内存占用。</p>'
      + '<p>模组功能在启动页层运行，不会修改游戏内核，升级客户端时无需重装模组。</p>'
  });

  StarRealmModAPI.log('info', '星穹公告牌模组已加载');
})();

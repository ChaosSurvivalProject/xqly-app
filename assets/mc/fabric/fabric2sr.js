/*
 * fabric2sr：Fabric 模组 -> StarRealm Mod API v2 静态迁移分析器（全中文）
 * 输出可下载的 v2 适配骨架（starrealm.mod.json + index.js + 中文迁移说明）。
 * 说明：仅做静态分析与骨架生成，不反编译、不执行模组字节码。
 */
(function (global) {
  'use strict';

  // Fabric 概念 -> StarRealm v2 映射表（显式规则）
  var MAPPING = {
    'ModInitializer': { sr: "hooks.on('init', fn)", note: '启动页层对应 onReady；游戏内初始化需原生内核钩子' },
    'ClientModInitializer': { sr: "hooks.on('clientInit', fn)", note: '对应 onReady + onTouchLayout' },
    'FabricEvents.TICK': { sr: "hooks.on('tick', fn)", note: '游戏内每帧钩子需编译期内核支持' },
    'HudRenderCallback': { sr: 'ui.addPanel / ui.hud.draw', note: '启动页层为面板；游戏内 HUD 需原生内核钩子' },
    'KeyBindingHelper': { sr: 'input.registerKeyBind', note: '按键与手机触控按钮统一映射' },
    'Fabric API': { sr: 'StarRealmModAPI', note: '权限声明制，详见 docs/MOD-API-v2.md' },
    'fabric.mod.json': { sr: 'starrealm.mod.json', note: 'id/name/version/depends 语义对齐' },
    'mixins': { sr: '不支持启动页层', note: '需走 Fabric 兼容引擎（通道 3）' }
  };

  function escapeJson(s) { return String(s == null ? '' : s).replace(/[\\"]/g, '\\$&'); }

  /** 生成 v2 骨架 ZIP Blob */
  function generate(report) {
    if (!global.fflate) throw new Error('缺少 fflate.min.js');
    var id = report.id || 'my_fabric_port';
    var name = report.name || id;
    var safeId = String(id).replace(/[^a-zA-Z0-9_-]/g, '_');
    var manifest = {
      schemaVersion: 2,
      id: 'sr_' + safeId,
      name: name + '（星穹原生适配）',
      version: report.version || '1.0.0',
      description: '由 fabric2sr 从 Fabric 模组 ' + report.file + ' 生成的 StarRealm v2 骨架，请按迁移说明补全逻辑。',
      author: report.authors || '待补充',
      apiVersion: 2,
      compatibleWith: ['wasm', 'js'],
      sourceFabric: { id: report.id, version: report.version, level: report.level },
      permissions: ['ui.banner', 'ui.panel', 'config'],
      entry: 'index.js'
    };
    var entry = [
      '// StarRealm Mod API v2 适配骨架（由 fabric2sr 生成，全中文）',
      '(function () {',
      "  'use strict';",
      "  StarRealmModAPI.hooks.on('onReady', function (ctx) {",
      "    StarRealmModAPI.ui.addBanner({ id: '" + safeId + "-ready', level: 'info', text: '" + escapeJson(name) + " 原生适配已加载。' });",
      '  });',
      '})();',
      ''
    ].join('\n');
    var notes = [
      '# ' + name + ' → StarRealm Mod API v2 迁移说明',
      '',
      '- 原模组：' + report.file + '（' + report.id + ' ' + report.version + '，兼容级别 ' + report.level + '）',
      '- 原入口点：' + (report.entrypoints.map(function (e) { return e.env + ':' + e.cls; }).join('、') || '无'),
      '- 原 Mixin 配置：' + (report.mixins.length ? report.mixins.length + ' 个' : '无'),
      '- 资源条目：assets ' + report.assets.length + ' 个、data ' + report.data.length + ' 个',
      '',
      '## 已自动完成',
      '1. 生成语义对齐的 starrealm.mod.json（v2）。',
      '2. 生成 index.js 入口骨架与中文公告。',
      '',
      '## 需人工迁移',
      '1. 将 Java 逻辑按下方映射表改写为 JavaScript 原生扩展。',
      '2. 将 assets/ 与 data/ 按原目录放入本模组目录，可直接在现有双引擎使用。',
      '3. 若含 Mixin 或服务端注册逻辑，无法在启动页层等价实现，请改用 Fabric 兼容引擎或 Purpur 插件。',
      '',
      '## 概念映射',
      '| Fabric | StarRealm v2 | 说明 |',
      '|---|---|---|'
    ].concat(Object.keys(MAPPING).map(function (k) {
      return '| ' + k + ' | ' + MAPPING[k].sr + ' | ' + MAPPING[k].note + ' |';
    })).concat(['']);

    var files = {};
    files[safeId + '/starrealm.mod.json'] = new TextEncoder().encode(JSON.stringify(manifest, null, 2));
    files[safeId + '/index.js'] = new TextEncoder().encode(entry);
    files[safeId + '/迁移说明.md'] = new TextEncoder().encode(notes.join('\n'));
    var zipped = global.fflate.zipSync(files, { level: 6 });
    return { blob: new Blob([zipped], { type: 'application/zip' }), manifest: manifest, notes: notes.join('\n') };
  }

  global.StarRealmFabric2SR = { MAPPING: MAPPING, generate: generate };
})(window);

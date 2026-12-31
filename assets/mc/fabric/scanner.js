/*
 * StarRealm Fabric 模组静态扫描器（全中文）
 * 依赖同目录 fflate.min.js（浏览器端 ZIP 解压 / 打包）
 * 职责：解析 Fabric .jar -> 输出 A/B/C/D 兼容分级与中文报告；提取资源型模组内容
 * 纯前端运行，不上传文件、不执行模组任何代码。
 */
(function (global) {
  'use strict';

  var MC_VERSION = '1.21.11';
  var LEVELS = {
    A: 'A 资源型（现有双引擎可直接生效）',
    B: 'B 客户端逻辑型（需 Fabric 兼容引擎或 SDK 转译）',
    C: 'C 玩法内容型（需兼容引擎 + 服务端配套）',
    D: 'D 不可兼容（含浏览器不支持的原生能力或版本不匹配）'
  };

  function utf8(bytes) {
    if (typeof TextDecoder !== 'undefined') return new TextDecoder('utf-8').decode(bytes);
    var s = '';
    for (var i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
    return decodeURIComponent(escape(s));
  }

  function sha256Hex(buf) {
    if (!global.crypto || !global.crypto.subtle) return '';
    return global.crypto.subtle.digest('SHA-256', buf).then(function (d) {
      return Array.prototype.map.call(new Uint8Array(d), function (b) {
        return ('0' + b.toString(16)).slice(-2);
      }).join('');
    });
  }

  // 显式版本匹配规则（不做运行时猜测）
  function matchMCVersion(spec) {
    if (!spec || spec === '*') return true;
    var parts = Array.isArray(spec) ? spec : [spec];
    for (var i = 0; i < parts.length; i++) {
      var s = String(parts[i]).trim();
      if (s === '*' || s === MC_VERSION) return true;
      if (s.indexOf('~') === 0) { if (MC_VERSION.indexOf(s.slice(1)) === 0) return true; continue; }
      if (s.indexOf('>=') === 0) { if (cmp(MC_VERSION, s.slice(2)) >= 0) return true; continue; }
      if (s.indexOf('<=') === 0) { if (cmp(MC_VERSION, s.slice(2)) <= 0) return true; continue; }
      if (/^\d+\.21\.x$/.test(s) || /^\d+\.21\.\*$/.test(s)) return true;
      if (/^\d+\.x$/.test(s) && s.split('.')[0] === MC_VERSION.split('.')[0]) return true;
    }
    return false;
  }

  function cmp(a, b) {
    var x = String(a).split('.').map(Number), y = String(b).split('.').map(Number);
    for (var i = 0; i < Math.max(x.length, y.length); i++) {
      var d = (x[i] || 0) - (y[i] || 0);
      if (d !== 0) return d > 0 ? 1 : -1;
    }
    return 0;
  }

  function collectEntrypoints(eps) {
    var out = [];
    if (!eps || typeof eps !== 'object') return out;
    Object.keys(eps).forEach(function (k) {
      var v = eps[k];
      if (Array.isArray(v)) v.forEach(function (x) { out.push({ env: k, cls: String(x) }); });
    });
    return out;
  }

  function collectMixinTargets(files, mixinNames) {
    var targets = [];
    mixinNames.forEach(function (cfg) {
      var name = typeof cfg === 'string' ? cfg : cfg.config;
      if (!name) return;
      var raw = files[name];
      if (!raw) return;
      try {
        var j = JSON.parse(utf8(raw));
        (j.mixins || j.client || j.server || []).forEach(function (c) { targets.push(String(c)); });
      } catch (e) { /* 配置损坏交由后续校验提示 */ }
    });
    return targets;
  }

  /** 主入口：返回中文兼容报告 */
  function analyze(arrayBuffer, fileName) {
    if (!global.fflate || !global.fflate.unzipSync) {
      throw new Error('缺少 ZIP 解析库 fflate.min.js');
    }
    var files;
    try {
      files = global.fflate.unzipSync(new Uint8Array(arrayBuffer));
    } catch (e) {
      throw new Error('无法解析 JAR/ZIP 文件：' + e.message);
    }
    var names = Object.keys(files);
    var report = {
      file: fileName || '未命名.jar',
      size: arrayBuffer.byteLength,
      totalFiles: names.length,
      id: '', name: '', version: '', authors: '', description: '',
      level: 'D', levelLabel: LEVELS.D,
      reasons: [], suggestions: [],
      assets: [], data: [], mixins: [], entrypoints: [],
      depends: {}, environment: '*', schemaVersion: 0,
      versionMatch: true, sha256: '', resourceZip: null
    };

    var metaRaw = files['fabric.mod.json'];
    if (!metaRaw) {
      report.reasons.push('JAR 根目录缺少 fabric.mod.json，不是标准 Fabric 模组。');
      report.suggestions.push('请上传 Fabric 版模组（非 Forge / NeoForge / 原版资源包）。');
      return report;
    }
    var meta;
    try { meta = JSON.parse(utf8(metaRaw)); }
    catch (e) {
      report.reasons.push('fabric.mod.json 解析失败：' + e.message);
      return report;
    }
    report.schemaVersion = meta.schemaVersion || 0;
    report.id = meta.id || '';
    report.name = meta.name || meta.id || '未命名模组';
    report.version = meta.version || '';
    report.authors = Array.isArray(meta.authors) ? meta.authors.join('、') : (typeof meta.authors === 'string' ? meta.authors : '');
    report.description = meta.description || '';
    report.environment = meta.environment || '*';
    report.depends = meta.depends || {};
    report.entrypoints = collectEntrypoints(meta.entrypoints);
    report.mixins = Array.isArray(meta.mixins) ? meta.mixins : [];
    var mixinTargets = collectMixinTargets(files, report.mixins);

    if (report.schemaVersion !== 1) {
      report.reasons.push('fabric.mod.json 的 schemaVersion 不是 1，Fabric Loader 无法识别。');
    }
    var depKeys = Object.keys(report.depends);
    if (depKeys.some(function (k) { return /forge|neoforge/i.test(k); })) {
      report.reasons.push('模组声明依赖 Forge 或 NeoForge，与 Fabric 加载器不兼容。');
    }
    var mcSpec = report.depends.minecraft;
    if (mcSpec) {
      report.versionMatch = matchMCVersion(mcSpec);
      if (!report.versionMatch) {
        report.reasons.push('模组声明的 Minecraft 版本 ' + JSON.stringify(mcSpec) + ' 不包含当前 ' + MC_VERSION + '。');
        report.suggestions.push('请下载该模组针对 ' + MC_VERSION + ' 构建的版本。');
      }
    }

    // 扫描条目类型
    var natives = [], codeFiles = 0, hasRuntimeExec = false;
    names.forEach(function (n) {
      if (/\.(so|dll|dylib)$/i.test(n) || /^META-INF\/natives\//i.test(n)) natives.push(n);
      if (/\.class$/i.test(n)) codeFiles++;
      if (n.indexOf('assets/') === 0 && !n.endsWith('/')) report.assets.push(n);
      if (n.indexOf('data/') === 0 && !n.endsWith('/')) report.data.push(n);
    });
    if (Array.isArray(meta.jars) && meta.jars.length) {
      // 嵌套依赖 JAR 本身允许，但需检查其中是否含原生库
      meta.jars.forEach(function (j) {
        var p = j && j.file ? j.file : '';
        if (/\.(so|dll|dylib)$/i.test(p)) natives.push(p);
      });
    }
    names.forEach(function (n) {
      if (/\.(class|json|java)$/i.test(n) && files[n].length < 4000000) {
        if (utf8(files[n]).indexOf('Runtime.exec') >= 0) hasRuntimeExec = true;
      }
    });

    // 服务端逻辑迹象：data/ 下 JSON 属数据包资源（A 级），不能单独判为 C；
    // 只有存在 main/server 入口点或服务端 Mixin 时才需要服务端注册同步。
    var serverMixin = mixinTargets.some(function (c) { return /(^|\.)server\./.test(c); }) ||
      report.mixins.some(function (m) { return m && typeof m === 'object' && m.environment === 'server'; });
    var hasMainEntry = report.entrypoints.some(function (e) { return e.env === 'main' || e.env === 'server'; });
    var clientOnly = report.environment === 'client' ||
      (report.entrypoints.length > 0 && report.entrypoints.every(function (e) { return e.env === 'client'; }));

    // 从严到宽的分级判定
    if (report.schemaVersion !== 1 || natives.length || hasRuntimeExec || !report.versionMatch || depKeys.some(function (k) { return /forge|neoforge/i.test(k); })) {
      report.level = 'D';
      if (natives.length) report.reasons.push('包含浏览器无法执行的原生库：' + natives.slice(0, 3).join('、') + (natives.length > 3 ? ' 等' : ''));
      if (hasRuntimeExec) report.reasons.push('包含 Runtime.exec 调用，浏览器沙箱禁止启动外部进程。');
      if (report.schemaVersion !== 1) report.reasons.push('元数据格式版本不受支持。');
      report.suggestions.push('该模组无法在网页端运行；玩法效果可改由 Purpur 服务端插件实现。');
    } else if (serverMixin || (!clientOnly && hasMainEntry)) {
      report.level = 'C';
      report.reasons.push('模组包含主端入口点或服务端 Mixin，协议 774 的服务端需同步识别。');
      report.suggestions.push('需使用 Fabric 兼容引擎，并由子服同步安装同版本 Fabric 模组；仅装代理端时不可用。');
    } else if (report.entrypoints.length || report.mixins.length || codeFiles > 0) {
      report.level = 'B';
      report.reasons.push('属于客户端逻辑模组（入口点 ' + report.entrypoints.length + ' 个、Mixin 配置 ' + report.mixins.length + ' 个）。');
      report.suggestions.push('可在 Fabric 兼容引擎中加载；纯 HUD/按键类也可按 StarRealm Mod API v2 移植到原生双引擎。');
    } else if (report.assets.length || report.data.length) {
      report.level = 'A';
      report.reasons.push('仅包含资源文件（材质/模型/音效/语言 ' + report.assets.length + ' 个、数据 ' + report.data.length + ' 个），无字节码逻辑。');
      report.suggestions.push('可直接提取资源，在现有高性能与兼容双引擎中生效。');
    } else {
      report.level = 'D';
      report.reasons.push('未发现可执行的 Fabric 入口点或可用资源。');
      report.suggestions.push('请确认上传的是完整 Fabric 模组 JAR。');
    }
    report.levelLabel = LEVELS[report.level];
    return report;
  }

  /** 从 JAR 提取资源并打包成可叠加的 ZIP Blob（供 assetsURI 数组使用） */
  function extractResourceZip(arrayBuffer) {
    var files = global.fflate.unzipSync(new Uint8Array(arrayBuffer));
    var out = {};
    Object.keys(files).forEach(function (n) {
      if ((n.indexOf('assets/') === 0 || n.indexOf('data/') === 0) && !n.endsWith('/')) out[n] = files[n];
    });
    if (!Object.keys(out).length) return null;
    var zipped = global.fflate.zipSync(out, { level: 6 });
    var blob = new Blob([zipped], { type: 'application/zip' });
    return { blob: blob, blobUrl: URL.createObjectURL(blob), size: blob.size, entries: Object.keys(out).length };
  }

  global.StarRealmFabricScanner = {
    MC_VERSION: MC_VERSION,
    LEVELS: LEVELS,
    analyze: analyze,
    extractResourceZip: extractResourceZip,
    matchMCVersion: matchMCVersion,
    sha256Hex: sha256Hex,
    utf8: utf8
  };
})(window);

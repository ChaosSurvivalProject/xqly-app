/*
 * StarRealm Fabric 兼容引擎启动器（通道 3 · 实验性）
 * 基于 CheerpJ 5.1 + Java 21 + Fabric Loader 0.20.1 + LWJGL 3.3.2 Wasm 库。
 * 必须与额外部署的 fabric-runtime/ 资源配套使用；未部署时 checkRuntime() 返回 false，
 * 启动页不会尝试加载，避免影响默认双引擎体验。
 */
(function (global) {
  'use strict';

  var CDN = 'https://cjrtnc.leaningtech.com/5.1/loader.js';
  var LIBS = {
    'liblwjgl.so': '/app/fabric-runtime/wasm-libs/lwjgl-3.3.2/liblwjgl.so',
    'liblwjgl_opengl.so': '/app/fabric-runtime/wasm-libs/lwjgl-3.3.2/liblwjgl_opengl.so',
    'liblwjgl_stb.so': '/app/fabric-runtime/wasm-libs/lwjgl-3.3.2/liblwjgl_stb.so',
    'liblwjgl_tinyfd.so': '/app/fabric-runtime/wasm-libs/lwjgl-3.3.2/liblwjgl_tinyfd.so',
    'libglfw.so': '/app/fabric-runtime/wasm-libs/glfw/libglfw.so',
    'libopenal.so': '/app/fabric-runtime/wasm-libs/openal/libopenal.so',
    'libfreetype.so': '/app/fabric-runtime/wasm-libs/freetype/libfreetype.so',
    'libX11.so.6': '/app/fabric-runtime/wasm-libs/x11/libX11.so',
    'libGL.so.1': '/app/fabric-runtime/wasm-libs/gl3/libgl3.so'
  };

  function loadScript(url) {
    return new Promise(function (res, rej) {
      var s = document.createElement('script');
      s.src = url; s.onload = res; s.onerror = function () { rej(new Error('无法加载 CheerpJ 运行时：' + url)); };
      document.head.appendChild(s);
    });
  }

  function checkRuntime() {
    return fetch('fabric/runtime-ready.json', { cache: 'no-cache' })
      .then(function (r) { return r.ok ? r.json() : null; })
      .catch(function () { return null; });
  }

  function buildClassPath(config) {
    var base = config.classpath || [];
    var mods = (config.modUrls || []).map(function (u) { return u; });
    return base.concat(mods).join(':');
  }

  /**
   * 启动 Fabric 兼容引擎
   * @param {Object} cfg - { classpath, modUrls, display, wssUrl, username, onStatus }
   */
  async function launch(cfg) {
    var status = cfg.onStatus || function () {};
    if (!global.WebGL2RenderingContext) throw new Error('Fabric 兼容引擎需要 WebGL2 支持。');
    status('正在加载 CheerpJ 5.1 浏览器 JVM（Java 21）…');
    if (!global.cheerpjInit) await loadScript(cfg.loaderUrl || CDN);
    await global.cheerpjInit({
      version: 21,
      enableX11: true,
      wasmGC: !!cfg.wasmGC,
      libraries: LIBS,
      javaProperties: {
        'minecraft.launcher.brand': 'StarRealm Web Fabric',
        'minecraft.launcher.version': '1.21.11'
      }
    });
    status('正在创建显示窗口…');
    global.cheerpjCreateDisplay(-1, -1, cfg.display || document.getElementById('fabric_display'));
    var args = [
      '--version', '1.21.11',
      '--gameDir', '/files/starrealm-game',
      '--assetsDir', '/app/fabric-runtime/assets',
      '--assetIndex', '29',
      '--username', cfg.username || 'StarRealm'
    ];
    if (cfg.wssUrl) {
      // 联机需部署 WSS→Java Socket 网络后端，见 docs/FABRIC-RUNTIME-DEPLOY.md
      args.push('--server', String(cfg.wssUrl).replace(/^wss:\/\//, ''));
    }
    status('正在引导 Fabric Loader 与模组…');
    await global.cheerpjRunMain('net.fabricmc.loader.impl.launch.knot.KnotClient', buildClassPath(cfg), args);
    status('Fabric 兼容引擎已退出。');
  }

  global.StarRealmFabricEngine = {
    LIBS: LIBS,
    checkRuntime: checkRuntime,
    launch: launch,
    buildClassPath: buildClassPath
  };
})(window);

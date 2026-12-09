/*
 * 星穹旅驿 · 离线界面背景设置（零依赖，纯前端）
 *
 * - 预设 8 套渐变壁纸 + 自定义纯色 + 自定义图片 URL
 * - 通过 localStorage 持久化（键 xqly.backdrop.v1），页面刷新/重启后保留
 * - 只写 CSS 变量与 data 属性，不改设计令牌本身，亮/暗主题自适应（遮罩强度）
 * - 安全：自定义图片 URL 仅接受 https:/http:/data:image/，拒绝 javascript: 等危险协议
 * - 若所在环境提供 window.XQ 桥，则额外发一条 xqly.theme 事件（非必需，纯前端可独立运行）
 */
(function (root) {
  'use strict';
  var KEY = 'xqly.backdrop.v1';
  var doc = root.document;

  // 预设壁纸：a/b 为渐变色，accent 为光斑色
  var PRESETS = [
    { id:'nebula',  name:'星穹',   a:'#0a0e18', b:'#1a1140', accent:'#a87cff' },
    { id:'dawn',    name:'黎明',   a:'#1a1030', b:'#3a2350', accent:'#ffce86' },
    { id:'dusk',    name:'暮夜',   a:'#0b0a1f', b:'#241047', accent:'#8a5cff' },
    { id:'aurora',  name:'极光',   a:'#071a24', b:'#0d3b3a', accent:'#5fe0c0' },
    { id:'deepsea', name:'深空',   a:'#050a1a', b:'#0a1f3c', accent:'#5aa8ff' },
    { id:'ember',   name:'余烬',   a:'#1a0d0d', b:'#3a1810', accent:'#ff8a5c' },
    { id:'frost',   name:'霜白',   a:'#101828', b:'#28344a', accent:'#bcd2ff' },
    { id:'meadow',  name:'苔野',   a:'#0a1610', b:'#163a24', accent:'#8fe0a0' }
  ];

  function safeRead() {
    try { return JSON.parse(root.localStorage.getItem(KEY) || '{}') || {}; }
    catch (e) { return {}; }
  }
  function safeWrite(o) {
    try { root.localStorage.setItem(KEY, JSON.stringify(o)); } catch (e) { /* 隐私模式忽略 */ }
  }
  function preset(id) {
    for (var i = 0; i < PRESETS.length; i++) if (PRESETS[i].id === id) return PRESETS[i];
    return PRESETS[0];
  }
  /** 仅接受安全图片协议，杜绝 javascript:/vbscript: 注入 */
  function safeImageUrl(u) {
    if (!u) return '';
    var s = String(u).trim();
    if (/^https:\/\//i.test(s) || /^http:\/\//i.test(s) || /^data:image\//i.test(s)) return s;
    return '';
  }

  var state = safeRead();
  // 归一化：type = preset | solid | image
  if (!state.type) state.type = 'preset';
  if (!state.preset) state.preset = 'nebula';
  if (typeof state.veil !== 'number') state.veil = 0.30;

  function apply() {
    var style = doc.documentElement.style;
    var img = '';
    var a, b, accent;

    if (state.type === 'image') {
      img = safeImageUrl(state.image);
    }
    if (state.type === 'solid') {
      a = b = /^#[0-9a-f]{6}$/i.test(state.color || '') ? state.color : '#121826';
      accent = '#a87cff';
    } else {
      var p = preset(state.preset);
      a = p.a; b = p.b; accent = p.accent;
    }

    style.setProperty('--xqbd-a', a);
    style.setProperty('--xqbd-b', b);
    style.setProperty('--xqbd-accent', accent);
    style.setProperty('--xqbd-img', img ? 'url("' + img.replace(/"/g, '%22') + '")' : 'none');
    style.setProperty('--xqbd-veil', String(state.veil));
    doc.body.setAttribute('data-xqbd-img', img ? '1' : '0');

    // 通知桥（可选）：主题变体变化，便于原生同步底栏玻璃色
    try {
      if (root.XQ && typeof root.XQ.post === 'function') {
        root.XQ.post('xqly.theme.subscribe', { tokens: { backdrop: state.type === 'image' ? 'image' : state.type } });
      }
    } catch (e) { }

    safeWrite(state);
    refreshPressed();
  }

  function refreshPressed() {
    var nodes = doc.querySelectorAll('.xqbd-preset');
    for (var i = 0; i < nodes.length; i++) {
      nodes[i].setAttribute('aria-pressed',
        (state.type === 'preset' && nodes[i].getAttribute('data-id') === state.preset) ? 'true' : 'false');
    }
  }

  function buildUI() {
    if (doc.getElementById('xqbd-layer')) return;

    var layer = doc.createElement('div');
    layer.id = 'xqbd-layer';
    doc.body.insertBefore(layer, doc.body.firstChild);

    var fab = doc.createElement('button');
    fab.id = 'xqbd-fab';
    fab.type = 'button';
    fab.setAttribute('aria-label', '设置背景');
    fab.textContent = '✧';
    doc.body.appendChild(fab);

    var panel = doc.createElement('section');
    panel.id = 'xqbd-panel';
    panel.setAttribute('aria-label', '背景设置');

    var h = '<h2>背景与外观</h2><p class="sub">选择离线界面背景 · 设置自动保存</p>';
    h += '<div class="sec">预设壁纸</div><div id="xqbd-presets">';
    PRESETS.forEach(function (p) {
      h += '<button class="xqbd-preset" type="button" data-id="' + p.id + '" aria-pressed="false" ' +
           'title="' + p.name + '" style="background:linear-gradient(150deg,' + p.a + ',' + p.b + ' 60%,' + p.accent + ')">' +
           '<span>' + p.name + '</span></button>';
    });
    h += '</div>';

    h += '<div class="sec">自定义纯色</div><div class="xqbd-row">' +
         '<input type="color" id="xqbd-color" value="#121826" aria-label="选择颜色">' +
         '<input type="text" id="xqbd-color-hex" value="#121826" placeholder="#RRGGBB" aria-label="颜色值">' +
         '<button class="xqbd-btn" type="button" id="xqbd-apply-color">应用</button></div>';

    h += '<div class="sec">自定义图片</div><div class="xqbd-row">' +
         '<input type="text" id="xqbd-image" placeholder="https://… 或 data:image/…" aria-label="图片地址">' +
         '<button class="xqbd-btn" type="button" id="xqbd-apply-image">应用</button></div>';

    h += '<div class="sec">文字可读性（遮罩强度）</div><div class="xqbd-row">' +
         '<input type="range" id="xqbd-veil" min="0" max="80" value="' + Math.round(state.veil * 100) + '" aria-label="遮罩强度" style="flex:1">' +
         '</div>';

    h += '<div class="xqbd-actions">' +
         '<button class="xqbd-btn ghost" type="button" id="xqbd-reset">恢复默认</button>' +
         '<button class="xqbd-btn" type="button" id="xqbd-close">完成</button></div>' +
         '<div class="xqbd-hint">仅接受 https/http/data:image 图片地址；图片过大可能影响加载。设置保存在本机，不外传。</div>';

    panel.innerHTML = h;
    doc.body.appendChild(panel);

    // 事件绑定
    fab.addEventListener('click', function () { panel.classList.toggle('open'); });
    doc.getElementById('xqbd-close').addEventListener('click', function () { panel.classList.remove('open'); });
    doc.getElementById('xqbd-reset').addEventListener('click', function () {
      state = { type:'preset', preset:'nebula', veil:0.30 };
      apply();
    });

    doc.getElementById('xqbd-presets').addEventListener('click', function (e) {
      var btn = e.target.closest('.xqbd-preset');
      if (!btn) return;
      state.type = 'preset'; state.preset = btn.getAttribute('data-id');
      apply();
    });

    var color = doc.getElementById('xqbd-color');
    var hex = doc.getElementById('xqbd-color-hex');
    color.addEventListener('input', function () { hex.value = color.value; });
    doc.getElementById('xqbd-apply-color').addEventListener('click', function () {
      var v = /^#[0-9a-f]{6}$/i.test(hex.value.trim()) ? hex.value.trim() : color.value;
      state.type = 'solid'; state.color = v;
      apply();
    });

    doc.getElementById('xqbd-apply-image').addEventListener('click', function () {
      var u = safeImageUrl(doc.getElementById('xqbd-image').value);
      if (!u) { doc.getElementById('xqbd-image').value = ''; return; }
      state.type = 'image'; state.image = u;
      apply();
    });

    doc.getElementById('xqbd-veil').addEventListener('input', function (e) {
      state.veil = Math.max(0, Math.min(0.8, (parseInt(e.target.value, 10) || 0) / 100));
      apply();
    });

    // 点击面板外区域关闭
    doc.addEventListener('click', function (e) {
      if (!panel.classList.contains('open')) return;
      if (panel.contains(e.target) || fab.contains(e.target)) return;
      panel.classList.remove('open');
    });
  }

  function init() {
    if (doc.readyState === 'loading') doc.addEventListener('DOMContentLoaded', function () { buildUI(); apply(); });
    else { buildUI(); apply(); }
  }

  // 暴露只读快照，便于测试与自检
  root.XQBackdrop = {
    get state() { return JSON.parse(JSON.stringify(state)); },
    presets: function () { return PRESETS.slice(); },
    safeImageUrl: safeImageUrl,
    apply: apply
  };

  init();
})(window);

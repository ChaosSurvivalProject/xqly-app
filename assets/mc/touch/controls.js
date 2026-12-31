/* 星穹旅驿 · 自研触控输入层 v1（双引擎通用，不改游戏内核）
 * 将触控输入映射为浏览器键鼠事件，供 Eaglercraft 1.21.11 WASM / JS 双引擎共用。
 */
(function () {
  'use strict';

  const state = {
    mounted: false,
    enabled: true,
    opacity: 0.75,
    scale: 1,
    root: null,
    bar: null,
    toggleBtn: null,
    chatHidden: false,
    target: null,
    source: 'off',
    activeKeys: new Set(),
    autoButtons: []
  };

  const KEY_DEFS = {
    forward: ['KeyW', 'w'],
    left: ['KeyA', 'a'],
    back: ['KeyS', 's'],
    right: ['KeyD', 'd'],
    jump: ['Space', ' '],
    sneak: ['ShiftLeft', 'Shift'],
    sprint: ['ControlLeft', 'Control'],
    inventory: ['KeyE', 'e'],
    chat: ['KeyT', 't'],
    pause: ['Escape', 'Escape']
  };

  function eventTarget() {
    return document.activeElement && document.activeElement !== document.body
      ? document.activeElement : document;
  }

  function canvasTarget() {
    if (state.target && state.target.isConnected) return state.target;
    const c = state.container && state.container.querySelector('canvas');
    state.target = c || document.body;
    return state.target;
  }

  function setKey(code, keyName, down) {
    const id = code + '|' + keyName;
    if (down === state.activeKeys.has(id)) return;
    if (down) state.activeKeys.add(id); else state.activeKeys.delete(id);
    const t = eventTarget();
    t.dispatchEvent(new KeyboardEvent(down ? 'keydown' : 'keyup', {
      key: keyName, code: code, bubbles: true, cancelable: true, composed: true, view: window
    }));
  }

  function tapKey(code, keyName) {
    setKey(code, keyName, true);
    setTimeout(() => setKey(code, keyName, false), 60);
  }

  function mouseEvent(type, opts) {
    const ev = new MouseEvent(type, Object.assign({
      bubbles: true, cancelable: true, view: window, button: 0, buttons: 0
    }, opts || {}));
    if (opts && ('movementX' in opts) && !('movementX' in ev)) {
      Object.defineProperty(ev, 'movementX', { value: opts.movementX });
      Object.defineProperty(ev, 'movementY', { value: opts.movementY });
    }
    canvasTarget().dispatchEvent(ev);
  }

  function applyStyle() {
    if (!state.root) return;
    state.root.style.setProperty('--sr-opacity', String(state.opacity));
    state.root.style.setProperty('--sr-base-scale', String(state.scale));
    state.root.classList.toggle('sr-hidden', !state.enabled || state.chatHidden);
    if (state.bar) state.bar.style.setProperty('--sr-opacity', String(state.opacity));
    if (state.toggleBtn) state.toggleBtn.textContent = state.enabled ? '收起触控' : '显示触控';
  }

  function el(tag, cls, text) {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text !== undefined) e.textContent = text;
    return e;
  }

  function bindHold(btn, onDown, onUp) {
    btn.addEventListener('pointerdown', (e) => {
      e.preventDefault();
      e.stopPropagation();
      try { btn.setPointerCapture(e.pointerId); } catch (err) {}
      btn.classList.add('active');
      onDown(e);
    });
    const release = (e) => {
      if (!btn.classList.contains('active')) return;
      btn.classList.remove('active');
      onUp(e);
    };
    btn.addEventListener('pointerup', release);
    btn.addEventListener('pointercancel', release);
    btn.addEventListener('lostpointercapture', release);
  }

  function bindJoystick(pad, knob) {
    let pid = null, cx = 0, cy = 0, r = 1;
    const held = new Set();
    function update(dx, dy) {
      const len = Math.hypot(dx, dy) || 1;
      const lim = Math.min(len, r);
      const nx = dx / len * lim, ny = dy / len * lim;
      knob.style.transform = 'translate(' + nx.toFixed(1) + 'px,' + ny.toFixed(1) + 'px)';
      const sx = nx / r, sy = ny / r;
      const want = new Set();
      if (sy < -0.35) want.add('forward');
      if (sy > 0.35) want.add('back');
      if (sx < -0.35) want.add('left');
      if (sx > 0.35) want.add('right');
      for (const k of want) if (!held.has(k)) setKey(...KEY_DEFS[k], true);
      for (const k of held) if (!want.has(k)) setKey(...KEY_DEFS[k], false);
      held.clear();
      want.forEach(k => held.add(k));
    }
    function reset() {
      pid = null;
      knob.style.transform = 'translate(0,0)';
      pad.classList.remove('active');
      for (const k of held) setKey(...KEY_DEFS[k], false);
      held.clear();
    }
    pad.addEventListener('pointerdown', (e) => {
      if (pid !== null) return;
      e.preventDefault(); e.stopPropagation();
      pid = e.pointerId;
      try { pad.setPointerCapture(pid); } catch (err) {}
      const box = pad.getBoundingClientRect();
      cx = box.left + box.width / 2; cy = box.top + box.height / 2;
      r = box.width * 0.36;
      pad.classList.add('active');
      update(e.clientX - cx, e.clientY - cy);
    });
    pad.addEventListener('pointermove', (e) => {
      if (e.pointerId !== pid) return;
      e.preventDefault(); e.stopPropagation();
      update(e.clientX - cx, e.clientY - cy);
    });
    pad.addEventListener('pointerup', (e) => { if (e.pointerId === pid) reset(); });
    pad.addEventListener('pointercancel', (e) => { if (e.pointerId === pid) reset(); });
    pad.addEventListener('lostpointercapture', (e) => { if (e.pointerId === pid) reset(); });
  }

  function bindLook(area) {
    let pid = null, lx = 0, ly = 0;
    area.addEventListener('pointerdown', (e) => {
      if (pid !== null) return;
      e.preventDefault();
      pid = e.pointerId; lx = e.clientX; ly = e.clientY;
      try { area.setPointerCapture(pid); } catch (err) {}
    });
    area.addEventListener('pointermove', (e) => {
      if (e.pointerId !== pid) return;
      e.preventDefault();
      const dx = Math.max(-120, Math.min(120, e.clientX - lx));
      const dy = Math.max(-120, Math.min(120, e.clientY - ly));
      lx = e.clientX; ly = e.clientY;
      mouseEvent('mousemove', {
        clientX: lx, clientY: ly, movementX: dx, movementY: dy
      });
    });
    const end = (e) => { if (e.pointerId === pid) pid = null; };
    area.addEventListener('pointerup', end);
    area.addEventListener('pointercancel', end);
    area.addEventListener('lostpointercapture', end);
  }

  function bindMouseAction(btn, button) {
    let timer = null;
    function fire() {
      const cx = window.innerWidth / 2, cy = window.innerHeight / 2;
      mouseEvent('mousedown', { button, buttons: button === 2 ? 2 : 1, clientX: cx, clientY: cy });
      mouseEvent('mouseup', { button, buttons: 0, clientX: cx, clientY: cy });
    }
    bindHold(btn, () => {
      fire();
      timer = setInterval(fire, 260);
    }, () => {
      clearInterval(timer); timer = null;
    });
  }

  function detectNative(container) {
    // 原生触屏控件若以 DOM 形式渲染（含 touch / joystick / control 标识），则让位给原生
    if (!container) return false;
    let hits;
    try {
      hits = container.querySelectorAll('[class*="touch" i],[id*="touch" i],[class*="joystick" i],[class*="control" i]');
    } catch (e) { return false; }
    let visible = 0;
    for (const n of hits) {
      const cs = getComputedStyle(n);
      if (cs.display !== 'none' && cs.visibility !== 'hidden' && n.getBoundingClientRect().width > 10) visible++;
    }
    return visible >= 3;
  }

  function makeButton(label, style, action, hold) {
    const b = el('button', 'sr-btn', label);
    b.type = 'button';
    b.style.cssText = style;
    if (hold) hold(b);
    else b.addEventListener('pointerdown', (e) => { e.preventDefault(); e.stopPropagation(); action(); });
    return b;
  }

  function addButton(def) {
    if (!state.root || !def) return null;
    const code = def.code || ('Key' + String(def.key || '').toUpperCase());
    const keyName = def.key || code;
    const right = Number(def.right !== undefined ? def.right : 168);
    const bottom = Number(def.bottom !== undefined ? def.bottom : 182);
    const b = makeButton(def.label || '按键',
      'right:' + right + 'px;bottom:' + bottom + 'px;',
      () => {
        if (def.onClick) def.onClick();
        else tapKey(code, keyName);
      },
      !def.onClick ? (btn) => bindHold(btn,
        () => setKey(code, keyName, true),
        () => setKey(code, keyName, false)) : null);
    state.root.appendChild(b);
    state.autoButtons.push(b);
    return b;
  }

  function buildUI() {
    const root = el('div');
    root.id = 'sr_touch';

    const look = el('div', 'sr-look');
    bindLook(look);
    root.appendChild(look);

    const pad = el('div', 'sr-pad');
    const knob = el('div', 'sr-knob');
    pad.appendChild(knob);
    bindJoystick(pad, knob);
    root.appendChild(pad);

    const right = 16, step = 58, base = 160;
    const actions = [
      { label: '跳跃', def: KEY_DEFS.jump, bottom: base },
      { label: '潜行', def: KEY_DEFS.sneak, bottom: base + step },
      { label: '疾跑', def: KEY_DEFS.sprint, bottom: base + step * 2 }
    ];
    for (const a of actions) {
      const b = makeButton(a.label, 'right:' + right + 'px;bottom:' + a.bottom + 'px;', null,
        (btn) => bindHold(btn, () => setKey(...a.def, true), () => setKey(...a.def, false)));
      root.appendChild(b);
    }

    const attack = makeButton('破坏', 'right:82px;bottom:92px;', null, (b) => bindMouseAction(b, 0));
    const use = makeButton('放置', 'right:16px;bottom:92px;', null, (b) => bindMouseAction(b, 2));
    root.appendChild(attack); root.appendChild(use);

    const extras = [
      { label: '背包', def: KEY_DEFS.inventory, bottom: base },
      { label: '聊天', def: KEY_DEFS.chat, bottom: base + step },
      { label: '菜单', def: KEY_DEFS.pause, bottom: base + step * 2 }
    ];
    for (const x of extras) {
      const b = makeButton(x.label, 'right:82px;bottom:' + x.bottom + 'px;',
        () => tapKey(...x.def));
      root.appendChild(b);
    }

    const hotbar = el('div', 'sr-hotbar');
    for (let i = 1; i <= 9; i++) {
      const slot = el('div', 'sr-slot', String(i));
      slot.addEventListener('pointerdown', (e) => {
        e.preventDefault(); e.stopPropagation();
        tapKey('Digit' + i, String(i));
      });
      hotbar.appendChild(slot);
    }
    root.appendChild(hotbar);
    return root;
  }

  function buildBar() {
    const bar = el('div', 'sr-toolbar');
    bar.id = 'sr_touch_bar';
    const toggle = el('button', 'sr-tool', '收起触控');
    toggle.type = 'button';
    toggle.addEventListener('pointerdown', (e) => {
      e.preventDefault(); e.stopPropagation();
      state.enabled = !state.enabled;
      state.chatHidden = false;
      applyStyle();
    });
    state.toggleBtn = toggle;
    bar.appendChild(toggle);
    return bar;
  }

  window.StarRealmTouch = {
    mount(opts) {
      if (state.mounted) return this.source();
      state.mounted = true;
      state.container = opts && opts.container;
      state.enabled = !!(opts && opts.enabled);
      state.opacity = opts && opts.opacity !== undefined ? opts.opacity : state.opacity;
      state.scale = opts && opts.scale !== undefined ? opts.scale : state.scale;
      state.source = detectNative(state.container) ? 'native' : 'custom';
      if (state.source === 'native') state.enabled = false;
      state.root = buildUI();
      state.bar = buildBar();
      applyStyle();
      document.body.appendChild(state.root);
      document.body.appendChild(state.bar);
      document.addEventListener('contextmenu', (e) => {
        if (state.enabled && state.root.contains(e.target)) e.preventDefault();
      });
      document.addEventListener('focusin', (e) => {
        if (e.target && /^(INPUT|TEXTAREA)$/.test(e.target.tagName)) {
          state.chatHidden = true;
          applyStyle();
        }
      });
      document.addEventListener('focusout', () => {
        state.chatHidden = false;
        applyStyle();
      });
      return state.source;
    },
    configure(o) {
      if (!o) return;
      if (o.enabled !== undefined) state.enabled = !!o.enabled;
      if (o.opacity !== undefined) state.opacity = Number(o.opacity);
      if (o.scale !== undefined) state.scale = Number(o.scale);
      applyStyle();
    },
    addButton,
    setVisible(v) { state.enabled = !!v; applyStyle(); },
    setOpacity(v) { state.opacity = Number(v); applyStyle(); },
    source() { return state.source; }
  };
})();

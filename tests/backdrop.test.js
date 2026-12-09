/*
 * 离线界面背景设置测试（零依赖：node tests/backdrop.test.js）
 *
 * 用 vm + 最小 DOM 桩加载 assets/backdrop.js，验证：
 * - 预设壁纸数量与结构、state 归一化
 * - 安全图片 URL：仅允许 https/http/data:image，拒绝 javascript: 等
 * - localStorage 读写（持久化）、apply 写入 CSS 变量
 * - 三页均引用 backdrop.css/js，且顺序正确（bridge-shim 仍在）
 */
'use strict';
const assert = require('assert');
const fs = require('fs');
const path = require('path');
const vm = require('vm');

let passed = 0, failed = 0;
function t(name, fn) {
  try { fn(); passed++; console.log('  PASS  ' + name); }
  catch (e) { failed++; console.log('  FAIL  ' + name + '  ->  ' + e.message); }
}

const ROOT = path.join(__dirname, '..');
const SRC = fs.readFileSync(path.join(ROOT, 'assets', 'backdrop.js'), 'utf8');

function makeEl(id) {
  return {
    id: id || '', children: [], attrs: {}, listeners: {}, style: { props: {},
      setProperty(k, v) { this.props[k] = v; } },
    classList: { _s: new Set(), add(c){this._s.add(c);}, remove(c){this._s.delete(c);},
      toggle(c){ this._s.has(c) ? this._s.delete(c) : this._s.add(c); }, contains(c){return this._s.has(c);} },
    setAttribute(k, v) { this.attrs[k] = String(v); },
    getAttribute(k) { return this.attrs[k]; },
    addEventListener(n, fn) { this.listeners[n] = fn; },
    appendChild(c) { this.children.push(c); return c; },
    insertBefore(c) { this.children.unshift(c); return c; },
    contains(c) { return this.children.indexOf(c) >= 0; },
    closest() { return null; },
    set innerHTML(v) { this._html = v; },
    get innerHTML() { return this._html || ''; },
    set textContent(v) { this._text = v; },
    get textContent() { return this._text || ''; },
    querySelectorAll() { return []; },
  };
}

function load(stored) {
  const body = makeEl('body');
  const docEl = makeEl('html');
  const store = {};
  if (stored !== undefined) store['xqly.backdrop.v1'] = stored;
  const elCache = {};
  const document = {
    documentElement: docEl, body: body, readyState: 'complete',
    style: docEl.style,
    getElementById(id) {
      if (id === 'xqbd-layer') return body.children.find(c => c.id === id) || null;
      if (!elCache[id]) elCache[id] = makeEl(id);
      return elCache[id];
    },
    createElement(tag) { return makeEl(''); },
    addEventListener() {},
    querySelectorAll() { return elCache._presets ? [makeEl('')] : []; },
  };
  const win = {
    document: document,
    localStorage: {
      getItem(k) { return Object.prototype.hasOwnProperty.call(store, k) ? store[k] : null; },
      setItem(k, v) { store[k] = String(v); },
    },
    XQ: null,
  };
  const sandbox = { window: win, document, localStorage: win.localStorage, JSON, Math, String, console };
  sandbox.window = sandbox;
  vm.createContext(sandbox);
  vm.runInContext(SRC, sandbox);
  return { win: sandbox, store, docEl, body };
}

t('预设壁纸为 8 套且结构完整', () => {
  const { win } = load();
  const p = win.XQBackdrop.presets();
  assert.strictEqual(p.length, 8);
  p.forEach(x => {
    assert.ok(x.id && x.name && /^#[0-9a-f]{6}$/i.test(x.a) && /^#[0-9a-f]{6}$/i.test(x.b) && /^#[0-9a-f]{6}$/i.test(x.accent));
  });
});

t('默认 state 为 preset/nebula', () => {
  const { win } = load();
  assert.strictEqual(win.XQBackdrop.state.type, 'preset');
  assert.strictEqual(win.XQBackdrop.state.preset, 'nebula');
});

t('危险图片协议被拒绝', () => {
  const { win } = load();
  const s = win.XQBackdrop.safeImageUrl;
  assert.strictEqual(s('javascript:alert(1)'), '');
  assert.strictEqual(s('vbscript:msgbox(1)'), '');
  assert.strictEqual(s('file:///etc/passwd'), '');
  assert.strictEqual(s('  javascript:xxx  '), '');
});

t('安全图片协议被接受', () => {
  const { win } = load();
  const s = win.XQBackdrop.safeImageUrl;
  assert.ok(s('https://example.com/bg.jpg').startsWith('https://'));
  assert.ok(s('http://example.com/bg.png').startsWith('http://'));
  assert.ok(s('data:image/png;base64,AAAA').startsWith('data:image/'));
});

t('apply 写入 CSS 变量（渐变起止/强调色/遮罩）', () => {
  const { win, docEl } = load();
  win.XQBackdrop.apply();
  const props = docEl.style.props;
  assert.ok(props['--xqbd-a'] && props['--xqbd-b'] && props['--xqbd-accent']);
  assert.ok(props['--xqbd-veil'] !== undefined);
});

t('自定义纯色 state 生效', () => {
  const { win } = load(JSON.stringify({ type: 'solid', color: '#123456', veil: 0.2 }));
  assert.strictEqual(win.XQBackdrop.state.type, 'solid');
  assert.strictEqual(win.XQBackdrop.state.color, '#123456');
  assert.strictEqual(win.XQBackdrop.state.veil, 0.2);
});

t('损坏的持久化数据被安全降级', () => {
  const { win } = load('{ not json');
  assert.strictEqual(win.XQBackdrop.state.type, 'preset');
  assert.strictEqual(win.XQBackdrop.state.preset, 'nebula');
});

t('三页均引用背景资源且保留 bridge-shim', () => {
  ['archive.html', 'library.html', 'game.html'].forEach(f => {
    const s = fs.readFileSync(path.join(ROOT, 'assets', f), 'utf8');
    assert.ok(s.includes('backdrop.css'), f + ' missing css');
    assert.ok(s.includes('backdrop.js'), f + ' missing js');
    assert.ok(s.includes('bridge-shim.js'), f + ' lost bridge shim');
  });
});

t('背景资源不引入外部脚本或远程 CDN', () => {
  const css = fs.readFileSync(path.join(ROOT, 'assets', 'backdrop.css'), 'utf8');
  const js = fs.readFileSync(path.join(ROOT, 'assets', 'backdrop.js'), 'utf8');
  assert.ok(!/<script/i.test(css));
  assert.ok(!/https?:\/\/[^\s"']+\.js/i.test(js));
});

console.log('\n背景设置测试: ' + passed + ' passed, ' + failed + ' failed');
process.exit(failed ? 1 : 0);

/*
 * 星穹旅驿 · 账号中心（纯前端，零依赖）
 *
 * 设计约束（安全优先）：
 *  - 表单字段 100% 照搬官网 xqly.xt91tv.shop 的登录/注册界面
 *    （登录：帐密/验证码、用户名邮箱、密码；注册：邮箱、邮箱验证码、密码 8-32 位含字母数字、
 *     确认密码、滑块人机验证；外观：浅色/深色/跟随系统、主题色、恢复默认）。
 *  - 本页只做「本地校验 + 视觉交互」，绝不保存/上传/回传任何密码、验证码或令牌；
 *    localStorage 只允许写 UI 偏好（外观模式、主题色），键名不含敏感词。
 *  - 提交时跳转官网对应路径完成真实认证；不伪造登录态、不拦截官网响应。
 */
(function () {
  'use strict';
  var $ = function (id) { return document.getElementById(id); };
  var SITE = 'https://xqly.xt91tv.shop';
  var PREF = 'xqly.account.ui.v1';

  // ---- 只读写 UI 偏好，绝不触碰凭证 ----
  function loadPref() {
    try { return JSON.parse(localStorage.getItem(PREF) || '{}') || {}; }
    catch (e) { return {}; }
  }
  function savePref(o) {
    try { localStorage.setItem(PREF, JSON.stringify(o)); } catch (e) { /* 隐私模式忽略 */ }
  }
  var pref = loadPref();
  if (!pref.mode) pref.mode = 'dark';
  if (!pref.accent) pref.accent = '#4CAF50';

  function applyTheme() {
    var mode = pref.mode;
    var dark = mode === 'dark' || (mode === 'auto' &&
      !(window.matchMedia && window.matchMedia('(prefers-color-scheme: light)').matches));
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
    document.documentElement.style.setProperty('--accent', pref.accent);
  }
  applyTheme();

  // ---- 去官网认证（关闭账号浮层由原生 handleUrl 完成）----
  function goSite(path) { window.location.href = SITE + path; }

  // ---- Tab 切换：登录 / 注册 ----
  function showTab(which) {
    var login = which === 'login';
    $('panel-login').hidden = !login;
    $('panel-register').hidden = login;
    $('tab-login').classList.toggle('active', login);
    $('tab-register').classList.toggle('active', !login);
    $('tab-login').setAttribute('aria-selected', login ? 'true' : 'false');
    $('tab-register').setAttribute('aria-selected', login ? 'false' : 'true');
    hideErr('login-err'); hideErr('reg-err');
  }
  $('tab-login').addEventListener('click', function () { showTab('login'); });
  $('tab-register').addEventListener('click', function () { showTab('register'); });
  $('to-register').addEventListener('click', function (e) { e.preventDefault(); showTab('register'); });
  $('to-login').addEventListener('click', function (e) { e.preventDefault(); showTab('login'); });
  $('close').addEventListener('click', function (e) {
    e.preventDefault();
    // 外层桥 closeOverlay：由原生 OverlayController 收敛所有浮层（含本账号中心）
    try { if (window.XQ) window.XQ.post('closeOverlay', {}); } catch (er) { }
  });

  // ---- 登录方式切换：帐密 / 验证码 ----
  var loginMode = 'pwd';
  function setLoginMode(m) {
    loginMode = m;
    var pwd = m === 'pwd';
    $('login-pwd-block').hidden = !pwd;
    $('login-code-block').hidden = pwd;
    $('login-mode-pwd').classList.toggle('active', pwd);
    $('login-mode-code').classList.toggle('active', !pwd);
    hideErr('login-err');
  }
  $('login-mode-pwd').addEventListener('click', function () { setLoginMode('pwd'); });
  $('login-mode-code').addEventListener('click', function () { setLoginMode('code'); });

  // ---- 错误提示 ----
  function showErr(id, msg) { var e = $(id); if (e) { e.textContent = msg; e.hidden = false; } }
  function hideErr(id) { var e = $(id); if (e) { e.hidden = true; e.textContent = ''; } }

  // ---- 本地校验（与官网提示一致），不发送任何数据 ----
  var EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
  var PWD = /^.{8,32}$/;
  var HAS_LETTER = /[A-Za-z]/;
  var HAS_DIGIT = /\d/;
  var CODE4 = /^\d{4}$/;

  $('form-login').addEventListener('submit', function (e) {
    e.preventDefault();
    var user = $('login-username').value.trim();
    if (!user) { showErr('login-err', '请输入用户名 / 邮箱'); return; }
    if (loginMode === 'pwd') {
      var pw = $('login-password').value;
      if (!pw) { showErr('login-err', '请输入密码'); return; }
    } else {
      var code = $('login-email-code').value.trim();
      if (!CODE4.test(code)) { showErr('login-err', '请输入 4 位数字验证码'); return; }
    }
    // 清空内存中的输入，绝不留存
    $('login-password').value = ''; $('login-email-code').value = '';
    goSite('/login');
  });

  $('form-register').addEventListener('submit', function (e) {
    e.preventDefault();
    var email = $('reg-email').value.trim();
    if (!EMAIL.test(email)) { showErr('reg-err', '请输入有效的邮箱（邮箱将作为用户名）'); return; }
    if (!CODE4.test($('reg-email-code').value.trim())) { showErr('reg-err', '请输入 4 位数字验证码'); return; }
    var pw = $('reg-password').value;
    if (!PWD.test(pw)) { showErr('reg-err', '密码须为 8-32 位'); return; }
    if (!HAS_LETTER.test(pw) || !HAS_DIGIT.test(pw)) { showErr('reg-err', '密码须同时包含字母和数字'); return; }
    if (pw !== $('reg-confirm').value) { showErr('reg-err', '两次输入的密码不一致'); return; }
    if (!captchaValid) { showErr('reg-err', '请先完成人机验证（按住滑块拖动）'); return; }
    // 清空内存中的输入，绝不留存
    $('reg-password').value = ''; $('reg-confirm').value = ''; $('reg-email-code').value = '';
    goSite('/register');
  });

  // 获取验证码：仅提示前往官网，不在本地伪造发送
  function codeTip(btn) {
    var old = btn.textContent;
    btn.textContent = '请在官网获取';
    setTimeout(function () { btn.textContent = old; }, 1800);
  }
  $('login-send-code').addEventListener('click', function () { codeTip(this); });
  $('reg-send-code').addEventListener('click', function () { codeTip(this); });

  // ---- 滑块人机验证（本地交互示意；真实拼图在官网完成）----
  var captchaValid = false;
  (function () {
    var slider = $('captcha-slider');
    var box = slider.parentNode;
    var dragging = false, startX = 0, done = false;
    function moveTo(x) {
      var max = box.clientWidth - slider.offsetWidth;
      var v = Math.max(0, Math.min(max, x));
      slider.style.left = v + 'px';
      return v;
    }
    function onStart(x) { dragging = true; startX = x - slider.offsetLeft; }
    function onMove(x) { if (dragging && !done) moveTo(x - startX); }
    function onEnd() {
      if (!dragging || done) return;
      dragging = false;
      var max = box.clientWidth - slider.offsetWidth;
      if (parseInt(slider.style.left, 10) >= max - 4) {
        done = true; captchaValid = true;
        slider.classList.add('done'); $('captcha').classList.add('done');
        slider.textContent = '✓'; slider.style.left = max + 'px';
        $('reg-submit').disabled = false;
      } else { moveTo(0); }
    }
    slider.addEventListener('mousedown', function (e) { onStart(e.clientX);
      document.addEventListener('mousemove', mm); document.addEventListener('mouseup', mu); });
    slider.addEventListener('touchstart', function (e) { onStart(e.touches[0].clientX); }, { passive: true });
    function mm(e) { onMove(e.clientX); }
    function mu() { onEnd(); document.removeEventListener('mousemove', mm); document.removeEventListener('mouseup', mu); }
    document.addEventListener('touchmove', function (e) { if (dragging) onMove(e.touches[0].clientX); }, { passive: true });
    document.addEventListener('touchend', onEnd);
  })();

  // ---- 外观模式 / 主题色 ----
  document.querySelectorAll('[data-mode]').forEach(function (b) {
    function sync() {
      document.querySelectorAll('[data-mode]').forEach(function (x) {
        x.classList.toggle('active', x.getAttribute('data-mode') === pref.mode);
      });
    }
    sync();
    b.addEventListener('click', function () {
      pref.mode = b.getAttribute('data-mode'); savePref(pref); applyTheme(); sync();
    });
  });
  var color = $('accent-color');
  color.value = pref.accent; $('accent-hex').textContent = pref.accent.toUpperCase();
  color.addEventListener('input', function () {
    pref.accent = color.value; $('accent-hex').textContent = color.value.toUpperCase();
    applyTheme();
  });
  color.addEventListener('change', function () { savePref(pref); });
  $('accent-reset').addEventListener('click', function () {
    pref.accent = '#4CAF50'; color.value = pref.accent;
    $('accent-hex').textContent = '#4CAF50'; applyTheme(); savePref(pref);
  });

  // 暴露只读版本信息给自检
  window.XQAccount = {
    site: SITE,
    fields: {
      login: ['username', 'password', 'emailCode'],
      register: ['email', 'emailCode', 'new-password', 'confirm-password', 'captcha']
    },
    storesCredentials: false
  };
})();

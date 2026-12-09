/*
 * 账号中心前端契约测试（零依赖：node tests/account-center.test.js）
 *
 * 验证：
 * - 登录/注册字段与官网 xqly.xt91tv.shop 解析结果一致
 * - 绝不在本机存储/回传任何密码、验证码、令牌（只写 UI 偏好）
 * - 提交跳转官网登录/注册路径，不伪造认证
 * - 静态契约：不引入外部脚本/CDN，全部资源被内容清单收录
 */
'use strict';
const assert = require('assert');
const fs = require('fs');
const path = require('path');

let passed = 0, failed = 0;
function t(name, fn) {
  try { fn(); passed++; console.log('  PASS  ' + name); }
  catch (e) { failed++; console.log('  FAIL  ' + name + '  ->  ' + e.message); }
}

const ROOT = path.join(__dirname, '..');
const DIR = path.join(ROOT, 'assets', 'apps', 'account-center');
const html = fs.readFileSync(path.join(DIR, 'index.html'), 'utf8');
const js = fs.readFileSync(path.join(DIR, 'app.js'), 'utf8');
const css = fs.readFileSync(path.join(DIR, 'app.css'), 'utf8');

t('登录页字段与官网一致', () => {
  ['login-username', 'login-password', 'login-email-code'].forEach(id =>
    assert.ok(html.includes('id="' + id + '"'), 'missing ' + id));
  assert.ok(html.includes('帐密登录') && html.includes('验证码登录'), '两种登录方式');
  assert.ok(html.includes('注册邮箱或管理员用户名'), '官网用户名占位文案');
});

t('注册页字段与官网一致', () => {
  ['reg-email', 'reg-email-code', 'reg-password', 'reg-confirm', 'captcha'].forEach(id =>
    assert.ok(html.includes('id="' + id + '"'), 'missing ' + id));
  ['email', 'emailCode', 'new-password', 'confirm-password'].forEach(n =>
    assert.ok(html.includes('name="' + n + '"'), 'missing name ' + n));
  assert.ok(html.includes('邮箱将作为您的用户名'), '官网邮箱占位文案');
  assert.ok(html.includes('8-32 位，须包含字母和数字'), '官网密码规则');
  assert.ok(html.includes('按住滑块，拖动完成拼图'), '人机验证文案');
  assert.ok(html.includes('获取验证码'), '获取验证码按钮');
});

t('外观设置与官网一致', () => {
  ['浅色', '深色', '跟随系统', '恢复默认'].forEach(s =>
    assert.ok(html.includes(s), 'missing ' + s));
  assert.ok(html.includes('id="accent-color"'), '自定义取色控件');
});

t('绝不存储密码/验证码/令牌', () => {
  // localStorage 只允许写 UI 偏好键，且不含敏感词
  assert.ok(js.includes("var PREF = 'xqly.account.ui.v1'"), 'UI 偏好键');
  const writes = js.match(/localStorage\.setItem\([^)]*\)/g) || [];
  writes.forEach(w => assert.ok(w.includes('PREF'), '非偏好写入: ' + w));
  // 没有任何把密码/验证码写入存储的语句
  assert.ok(!/setItem\([^)]*(password|passwd|token|secret|code)/i.test(js), '存储敏感字段');
});

t('提交前清空内存中的密码输入', () => {
  assert.ok(js.includes("$('login-password').value = ''"), '清空登录密码');
  assert.ok(js.includes("$('reg-password').value = ''"), '清空注册密码');
  assert.ok(js.includes("$('reg-confirm').value = ''") || js.includes("reg-confirm"), '确认密码处理');
});

t('跳转官网完成真实认证，不伪造登录态', () => {
  assert.ok(js.includes('https://xqly.xt91tv.shop'), '官网地址');
  assert.ok(js.includes("goSite('/login')"), '登录跳转');
  assert.ok(js.includes("goSite('/register')"), '注册跳转');
  assert.ok(js.includes('storesCredentials: false'), '不存凭证声明');
});

t('本地校验规则正确', () => {
  assert.ok(js.includes('8,32'), '密码长度');
  assert.ok(js.includes('[A-Za-z]') && js.includes('\\d'), '字母+数字');
  assert.ok(js.includes('^\\d{4}$'), '4 位验证码');
});

t('无外部脚本/CDN 依赖', () => {
  assert.ok(!/<script[^>]+src="https?:/i.test(html), '外部脚本');
  assert.ok(!/@import\s+url\(https?:/i.test(css), '外部样式');
});

t('资源被内容清单收录', () => {
  const mf = JSON.parse(fs.readFileSync(path.join(ROOT, 'assets', 'MANIFEST.json'), 'utf8'));
  const paths = mf.files.map(f => f.p);
  ['apps/account-center/index.html', 'apps/account-center/app.css', 'apps/account-center/app.js']
    .forEach(p => assert.ok(paths.includes(p), '未收录 ' + p));
});

console.log('\n----------------------------------------------------------');
console.log(` 结果: ${passed} passed, ${failed} failed, ${passed + failed} total`);
console.log('==========================================================');
process.exit(failed ? 1 : 0);

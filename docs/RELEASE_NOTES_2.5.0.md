# 星穹旅驿 2.5.0 发布说明

> 版本：v2.5.0（Android `versionCode=12`）· 最低 Android 9（API 28）
> 仓库：https://github.com/ChaosSurvivalProject/xqly-app

本次更新带来**双框架液态玻璃**、**离线界面美化与自定义背景**、**账号中心**三大功能，并正式停止 iOS 更新。

## ✨ 新功能

### 1. 双框架星穹玻璃（API 34+ 满血）
- **满血框架 `GlassDrawableFull`**：在 Android 14+（API 34+）自动启用，通过 `RenderEffect` 施加真实背景模糊与饱和度增强，叠加色散折射与透镜边缘高光，质感接近 iOS Liquid Glass。
- **兼容框架 `GlassDrawable`**：API 28~33 继续使用原有纯 Canvas 绘制（半透明玻璃体 + 折射光斑 + 流动高光 + 描边 + 阴影），不依赖 RenderEffect。
- **运行时自动切换**：core 层 `GlassTier` 按 `Build.VERSION.SDK_INT` 选档（阈值 34），所有 11 处玻璃组件经 `GlassFactory` 创建；设置里可强制兼容档位以省电。
- **零依赖**：视觉参数参考 Kyant0/AndroidLiquidGlass 等开源实现思路，但运行时不引入任何第三方库、无 Compose/Kotlin/Gradle，全部纯 Java。
- 新增 6 个 JVM 用例覆盖档位边界（33/34）与降级。

### 2. 离线界面美化 + 自定义背景
- 档案 / 资料 / 小游戏三页统一注入背景层与「背景与外观」设置面板。
- **8 套预设壁纸**：星穹、黎明、暮夜、极光、深空、余烬、霜白、苔野。
- **自定义纯色 / 自定义图片**，图片仅接受 https/http/data:image 协议（拒绝 javascript 等危险协议）。
- **文字可读性遮罩强度**可调，明暗主题自适应，设置本机持久化（localStorage）。
- 新增 9 个前端用例覆盖安全 URL 校验与资源契约。

### 3. 账号中心（照搬官网字段）
- 新增 `account-center` 应用，纳入互斥浮层、Dock「账号」入口、独立 `account:*` 桥作用域与存储分区。
- **登录**：帐密登录 / 验证码登录双模式，字段「用户名/邮箱」「密码」「邮箱验证码」，与官网一致。
- **注册**：邮箱、邮箱验证码（获取验证码）、密码（8-32 位须含字母与数字）、确认密码、滑块人机验证。
- **外观设置**：浅色 / 深色 / 跟随系统、主题色自定义取色（默认 #4CAF50）、恢复默认。
- **安全**：密码只做本地校验，**不记录、不上传、不落盘**；认证跳转官网 `xqly.xt91tv.shop` 完成，不伪造登录态。localStorage 只写 UI 偏好，键名不含敏感词。

## 📢 公告

- **自 v2.5.0 起不再提供 iOS 更新与安装包**。iOS 无法内置可公开分发的免费签名证书，正规分发需付费开发者账号，与本项目零依赖、免费开源的目标不符；历史 iOS 工程与 OTA 代码仅作归档。
- Windows 安装包自 v2.4.0 起已停止提供；本项目从此只发布 Android APK。

## ✅ 验证

- `build.sh` 12 步门禁全部通过。
- 测试合计 **433 用例**：Dart 190 + JVM 150（含新增 6 个玻璃档位）+ Node 游戏规则 19 + dev-portal 15 + 工作台 7 + 背景 9 + 账号中心 9 + C++ 34。
- APK 由仓库外正式发布密钥签名，证书指纹与钉扎一致，可覆盖升级。
- 从 Release 下载后 `sha256sum -c` 校验通过。

## 📦 安装

到 [Releases](https://github.com/ChaosSurvivalProject/xqly-app/releases/latest) 下载 `xqly-app-v2.5.0.apk`，用文件管理器打开安装（首次需允许「未知来源」）。校验：

```bash
apksigner verify --print-certs xqly-app-v2.5.0.apk | grep SHA-256
```

# 星穹旅驿 2.6.0 发布说明

> 版本：v2.6.0（Android `versionCode=13`）· 最低 Android 9（API 28）
> 仓库：https://github.com/ChaosSurvivalProject/xqly-app

本次更新借鉴开源项目 [yinzige/liquid-glass](https://github.com/yinzige/liquid-glass)（0BSD 许可）的液态玻璃光学思想，为底栏带来**跟手折射镜片**：按下时镜片随手指滑动、松手吸附落点并连续淡退，带边缘放大、RGB 色散与日夜双调光。全部以自研纯 Java 内核实现，运行时零第三方依赖。

## ✨ 新功能

### 1. 液态折射光学内核 `core/RefractionOptics`
- **纯数学、零 Android 依赖**：可在 JVM 上单元测试，不触发低版本 `VerifyError`。
- **胶囊有符号深度场**：端点圆角、内部为正、边界为零，支撑镜头单调采样映射（边缘放大且无重复采样）。
- **RGB 通道色散**：仅在边缘显著处对红 / 蓝通道反向偏移采样，模拟透镜色差。
- **唇边轨道高光**：高光峰随镜片深度单调偏移，保证横截面只有一个峰。
- **日夜双调光曲线**：`daylight`（透明水感 + 冷白唇边）与 `night`（暗底唇边提亮）两套，随主题切换。
- **两遍盒式模糊**：水平 + 垂直分离，供磨砂底扩展使用。

### 2. 折射镜片底栏 `GlassLens` + `GlassDock`
- **跟手 / 吸附**：按下镜片抬起至满折射并跟手滑动，松手吸附到落点、连续淡退（对应原实现的 lift / settle 时间线）。
- **隐私边界**：镜片只采样底栏**自身绘制**的图标与文字（离屏 Canvas），不读取 WebView、其他应用或系统界面。
- **主题联动**：随浅色 / 深色主题切换日夜调光；ECO / 增强可读档可关闭镜片，退回静态玻璃。
- **与双框架叠加**：API 34+ 满血档下，镜片光学与 `RenderEffect` 真实背景模糊叠加；低版本兼容档同样可用（纯位图运算，API 28 起支持）。

## 📢 公告

- Windows 安装包自 v2.4.0 起、iOS 更新自 v2.5.0 起已停止提供；本项目只发布 Android APK。

## ✅ 验证

- `build.sh` 12 步门禁全部通过。
- 测试合计 **448 用例**：Dart 190 + JVM 159（含新增 15 个折射光学用例）+ Node 游戏规则 19 + dev-portal 15 + 工作台 7 + 背景 9 + 账号中心 9 + C++ 34。
- APK 由仓库外正式发布密钥签名，证书指纹与钉扎一致，可覆盖升级。
- 从 Release 下载后 `sha256sum -c` 校验通过。

## 📦 安装

到 [Releases](https://github.com/ChaosSurvivalProject/xqly-app/releases/latest) 下载 `xqly-app-v2.6.0.apk`，用文件管理器打开安装（首次需允许「未知来源」）。校验：

```bash
apksigner verify --print-certs xqly-app-v2.6.0.apk | grep SHA-256
```

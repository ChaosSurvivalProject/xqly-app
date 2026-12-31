# 变更日志

所有版本均通过 `build.sh` 12 步构建门禁，Android 产物为同一发布证书签名。

## v2.7.0（本次发布）· 离线内置网页版 Minecraft

- **完整内置网页版 MC**：将微云选定的 `starrealm-web-client-1.21.11-fabric-site.zip` 解压内置到 `assets/mc/`（约 111 MiB），底栏新增第 8 项「MC」与游戏页入口卡片，`McActivity` 全屏横屏承载。
- **虚拟安全来源本地供流**：`McLocalSite` 定义 `https://mc.local/mc/...` 并默认拒绝外链/穿越/端口/编码绕过；`shouldInterceptRequest` 从 APK `assets/` 直接供出，无本机端口、无外网依赖；启动页内置四大核心 SHA-256 校验。
- **手机触控适配**：修复纯触屏设备卡在「press any key to enable sound」音频门槛（启动页派发等价 `Enter` + 宿主注入可信 `KEYCODE_ENTER` 双重兜底）；加载虚拟摇杆/动作键/快捷栏；引擎与画质切换、双击返回退出、低配 `simulationDistance=5`。
- **构建与门禁**：新增 `tools/check_mc_bundle.py`（14 必备文件 + SHA-256 + 零外链）与 APK 内 MC 入口字节比对；三大 30MB+ 运行时包 store + `zipalign -p 4` 页对齐并补 `Content-Length`；`MANIFEST.json` 排除 `mc/`，流式哈希覆盖 241 个可更新文件；`CoreTestSuite` 新增 `McLocalSite` 5 个 JVM 用例，core 合计 164 用例，全套 413 用例通过。
- **版本提升**：Android `versionCode=14` / `versionName=2.7.0`，版本真源与测试断言一致；正式签名产物约 117 MiB，在 OTA 120 MiB 上限内。
- 详见 [docs/RELEASE_NOTES_2.7.0.md](docs/RELEASE_NOTES_2.7.0.md)（含沙箱无 KVM、未能启动真实 Android Emulator 的如实说明与第三方授权边界）。

## v2.6.0 · 液态折射镜片底栏

- **借鉴 yinzige/liquid-glass（0BSD）的光学思想**，以自研纯 Java 内核 `core/RefractionOptics` 实现：胶囊有符号深度场、单调光线弯曲放大、RGB 通道色散、唇边轨道高光、日间/夜间双调光曲线、两遍盒式模糊。内核零 Android 依赖、可 JVM 测试，运行时零第三方库。
- **新增 `GlassLens` 折射镜片层**：`GlassDock` 底栏按下时镜片跟手滑动、松手吸附落点并连续淡退；镜片只采样底栏自身绘制的图标与文字（离屏 Canvas），不读取 WebView / 其他应用 / 系统界面。随主题切换日夜调光，ECO/低性能档可关闭退回静态玻璃。
- **测试**：新增 15 个 `RefractionOptics` JVM 用例（深度场/高光/调光字节域/模糊/渲染稳健性），core 合计 159 用例全部通过。
- **版本提升**：Android `versionCode=13` / `versionName=2.6.0`，六处真源与测试断言一致。
- 详见 [docs/RELEASE_NOTES_2.6.0.md](docs/RELEASE_NOTES_2.6.0.md)。

## v2.5.0 · 双框架液态玻璃 · 离线美化 · 账号中心

- **双框架星穹玻璃**：新增 core 层 `GlassTier` 档位选择器（JVM 可测）；**API 34+（Android 14+）自动开启满血框架** `GlassDrawableFull`（RenderEffect 真实背景模糊 + 饱和度 + 色散折射 + 透镜高光），**API 28~33 保留兼容框架** `GlassDrawable`（纯 Canvas）。11 处玻璃创建点统一走 `GlassFactory`，设置可强制兼容。视觉参数参考 Kyant0/AndroidLiquidGlass 等开源实现，运行时零第三方依赖。
- **离线界面美化 + 背景设置**：档案/资料/小游戏三页注入 `backdrop.css`/`backdrop.js`，8 套预设壁纸 + 自定义纯色 + 自定义图片（白名单协议）+ 遮罩强度，localStorage 持久化，安全 URL 校验。
- **账号中心**：新增 `account-center` 应用（互斥浮层 + Dock「账号」入口 + 独立 `account:*` 作用域/存储分区）。字段照搬官网登录（帐密/验证码）、注册（邮箱/验证码/密码规则/确认密码/滑块验证）与主题设置；密码仅本地校验、不落盘、认证跳官网。
- **明确公告：自 v2.5.0 起不再提供 iOS 更新与安装包**，iOS 工程归档保留。
- **版本提升**：Android `versionCode=12` / `versionName=2.5.0`，六处真源与测试断言一致。
- 详见 [docs/RELEASE_NOTES_2.5.0.md](docs/RELEASE_NOTES_2.5.0.md)。

## v2.4.0 · Android 9 基线 · 停止 Windows 安装包

- **Android 最低系统提升至 Android 9（API 28）**：`minSdkVersion` 24→28，`aapt2 link --min-sdk-version` 与 `d8 --min-api` 同步 28；Android 7/8 设备不再支持安装。
- **明确公告：自 v2.4.0 起不再提供 Windows 安装包**（MSIX 安装版 / ZIP 便携版 / xqly.exe）。发布流水线移除 Windows job 与 Windows 资产；Win32 源码作为归档保留在 `windows/`，不再构建、上传或发布。历史版本 Windows 产物仍在旧 Release 中。
- **离线内容更新**：全站档案与离线页脚加入 GitHub 仓库链接 `https://github.com/ChaosSurvivalProject/xqly-app`，并记录本次平台变更公告。
- **版本提升**：Android `versionCode=11` / `versionName=2.4.0`，六处真源与测试断言一致。
- 详见 [docs/RELEASE_NOTES_2.4.0.md](docs/RELEASE_NOTES_2.4.0.md)。

## v2.3.0 · AI 工作台（零依赖功能对标）

- 按用户选定方向，以零依赖架构重写 harness 的会话/供应商/插件/投递区/自检/诊断交互，**不引入 AGPL/GPL 代码**。
- 新增应用 `ai-workbench`：互斥浮层、Dock + 侧栏双入口、独立 `workbench:*` 作用域与存储分区。
- 桥协议新增 15 条 `xqly.workbench.*` 本地方法（共 31 条），appId 作用域按注册表动态匹配。
- 修复 Dart `workbenchRedact` 内联 `(?i)` 运行时崩溃与裸 key/sk- 密钥脱敏缺口。
- 测试：Dart 190 + JVM 144 + Node 19 + 15 + 7 + C++ 34 = **409 用例**，全部通过。
- 详见 [docs/RELEASE_NOTES_2.3.0.md](docs/RELEASE_NOTES_2.3.0.md)、[docs/AI_WORKBENCH_MODULE.md](docs/AI_WORKBENCH_MODULE.md)。

## v2.2.0 · 开发者平台模组与统一 UI 契约

- **新增应用类模组 `dev-portal`**：应用注册表、单一 WebView 池路由、`OverlayController` 互斥浮层、
  独立沙箱、底部 Dock 与侧边药丸双入口、离线只读外壳。
- **新增 `xqly-bridge/1`**：16 条方法的 schema / 权限 / 超时 / 幂等 / 审批 / 网络约束，
  外层 `BridgeProtocol` + 内层 `BridgeV1` 双层校验，越权 100% 拒绝。
- **新增端点策略**：WSS/SSE/HTTPS、端口与私网白名单、allowlist、Deep Link 白名单、证书 pin 格式；
  零密钥落盘、默认零遥测。
- **统一 UI 单源 token 扩展**：`designContract()` 契约 v2（四层 token / 组件状态 / 断点 / 动效 /
  三平台映射），生成器一次产出 5 份字节一致的产物，`--check` 接入门禁。
- **修复** `normalizePath` 折叠 scheme `//` 导致 Deep Link 全被误拒；端点校验私网拒绝原因不可达；
  `approveTool` 的 `scope` / `grant` 字段用反；Dart `redact` 的 raw 字符串与 `$1` 插值两处编译错误。
- **测试**：Dart 178 + JVM 136 + Node 19 + 15 + C++ 34 = **382 用例**，全部通过。
- 详见 [docs/RELEASE_NOTES_2.2.0.md](docs/RELEASE_NOTES_2.2.0.md)、
  [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md)、[docs/DEV_PORTAL_MODULE.md](docs/DEV_PORTAL_MODULE.md)。

## v2.1.1 · 紧急修复 UI 层叠 / 无法关闭 / 性能优化

- 抽出零依赖 `OverlayController`，浮层可见性收敛为唯一真源；200 步 fuzz 验证「可见浮层数 ≤ 1」。
- 浮层不透明背景、首页逃生出口、启动页 8s 兜底、加载超时 20s→12s。
- 动画重绘节流、隐藏 WebView 不唤醒、桥接广播只投可见页、资料库搜索防抖与收藏内存覆盖层。
- 详见 [docs/RELEASE_NOTES_2.1.1.md](docs/RELEASE_NOTES_2.1.1.md)。

## v2.1.0 · 双端更新 / 资料库原生化 / 本地优先同步

- 资料库改为纯原生「星穹玻璃」组件；`SyncEngine` 本地 `.xqlypack` 导出/导入，云端默认关闭。
- 三端版本真源统一。详见 [docs/RELEASE_NOTES_2.1.0.md](docs/RELEASE_NOTES_2.1.0.md)。

## v2.0.1 · 双平台基线

- Android 零 Gradle 构建链 + Windows 原生 Win32 外壳 + GitHub Actions CI/Release。
- 详见 [docs/RELEASE_NOTES_2.0.1.md](docs/RELEASE_NOTES_2.0.1.md)。

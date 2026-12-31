# 星穹旅驿 2.7.0 发布说明

> 版本：v2.7.0（Android `versionCode=14`）· 最低 Android 9（API 28）· 仅提供 Android APK

本次发布将**网页版 Minecraft 客户端完整内置进 APK**，以虚拟安全来源从本地 `assets` 供流，无需外网、无需本机端口、无需额外下载，打开底栏「MC」即可在手机上横屏离线游玩。

## 核心功能：离线内置 MC

- **来源与完整性**：采用用户从微云选定并提供的 `starrealm-web-client-1.21.11-fabric-site.zip`（115,450,050 字节，SHA-256 `87616cbeb7c1af428b493fe70e3461d58318c7c143a6ada94c01bc7de4c13dc2`）。解压 19 个文件后整体内置到 `assets/mc/`（约 111 MiB），包含 `game.epw`、`js-runtime/assets.epk`、`js-runtime/classes.js`、`js-runtime/lang/en_us.json`、`touch/controls.js|css`、`fabric/`、`mods/`、`wss/` 模板。
- **启动页内置四大核心 SHA-256**：`assets/mc/index.html` 在加载前逐项校验 `game.epw`、`classes.js`、`assets.epk`、`lang/en_us.json`，任一哈希不符立即中止启动，防止资源被替换。
- **虚拟安全来源 `https://mc.local/mc/...`**：WebAssembly、WebGL、Shader、`localStorage`、`IndexedDB` 均要求安全上下文。由 `McLocalSite` 定义虚拟 HTTPS 来源，`McActivity` 的 `shouldInterceptRequest` 直接从 APK `assets/` 供流，**不监听任何本机端口、不访问外部网络**。
- **默认拒绝的 URL 边界**：`McLocalSite.assetPath()` 只接受 `https://mc.local/mc/...`，拒绝非 HTTPS、非白名单主机、显式端口、userInfo、`..` 路径穿越、反斜杠、`%2e` / `%5c` 编码绕过与超长 URL；`allowedOption()` 仅放行 `engine` / `perf` / `compact` / `control`。
- **双引擎与画质切换**：启动页自动检测 WebGL2 / WASM-GC / JSPI，可切换高性能 WASM 引擎与兼容 JavaScript 引擎；工具栏提供引擎（auto/WASM/JS）、画质（低/中/高）、重载与收起入口，适配低性能手机。

## 手机适配修复

1. **纯触屏音频解锁**：游戏内核等待一次键盘事件才初始化 `AudioContext`，纯触屏设备会卡在「press any key to enable sound...(required)」。采用双重兜底：启动页在真实 `pointerdown` / `touchstart` 捕获阶段派发一次等价 `Enter` 键；`McActivity.dispatchTouchEvent` 在启动后 8~30 秒内首次 `ACTION_DOWN` 注入可信 `KEYCODE_ENTER`。实测触摸虚拟摇杆后成功越过门槛，进入中文主菜单与触控层。
2. **低配参数与模拟距离**：启动参数白名单加入 `simulationDistance`，低画质档设为合法下限 `5`，并收敛 `devicePixelRatio`、单线程与 XHR 模式以省电。
3. **触控层与布局**：加载 MC 自带 `touch/controls.js` 虚拟摇杆、动作键与 9 格快捷栏；844×390 移动横屏视口实测无横向溢出。
4. **大文件加载优化**：`game.epw`、`assets.epk`、`classes.js` 以 `zip -0` store 打包并 `zipalign -p 4` 页对齐，便于 `AssetManager` 直接 mmap；`McActivity` 为可打开 fd 的条目补充 `Content-Length`，启动进度条可读。
5. **防误触退出**：`McActivity` 采用双击返回退出，避免游玩时误触丢存档。

## 构建与门禁

- `tools/check_mc_bundle.py` 校验 14 个必备文件、四大核心 SHA-256 与启动页零外链资源，已接入 `build.sh` 步骤 2。
- `tools/gen_manifest.py` 改为 64KB 分块流式 SHA-256 并排除 `assets/mc/`（运行时大文件不参与 32MB 单文件上限的可更新内容包清单）；`MANIFEST.json` 覆盖 241 个可更新文件 / 10.13 MB。
- `build.sh` 步骤 10 对三个 30MB+ 运行时包做 store + 页对齐；步骤 11 新增 APK 内 `assets/mc/index.html` 字节一致性比对。
- `AndroidManifest.xml` 为 `McActivity` 开启 `android:largeHeap="true"`；底栏 `GlassDock` 新增第 8 项「MC」，游戏页新增离线 MC 入口卡片，返回主界面后恢复原高亮项。
- `tests/CoreTestSuite.java` 新增 `McLocalSite` 5 个 JVM 用例（入口与默认文档、子目录与查询串、默认拒绝、MIME/字符集、启动参数白名单），core 合计 **164 用例**。

## 测试结论与边界

- `bash build.sh` **12 步门禁全过**：Dart 190 + JVM 164 + Node 19 / 15 / 7 / 9 / 9，共 **413 用例**通过；正式发布证书签名（`e1e8edc5...3c21c05`）与客户端钉扎一致；`zipalign -c -p 4` 通过；APK 约 117 MiB（116.5 MiB），在 OTA 120 MiB 资产上限内。
- **移动端等价实测**：通过 Xvfb + Chromium（844×390、Android UA、触控模拟、WebGL2 开启）加载真实 `assets/mc/` 本地供流，分别验证 JS 兼容引擎与 WASM 高性能引擎，确认中文界面、虚拟摇杆、动作键、快捷栏与触屏音频解锁生效。
- **如实说明的测试限制**：当前构建沙箱**没有 `/dev/kvm`，CPU 也不支持 vmx/svm 硬件虚拟化**，新版 Android Emulator 在 x86_64 / x86 镜像下要求硬件加速、arm64 镜像又不被 x86_64 宿主的 QEMU2 支持，因此**未能启动真实安卓模拟器**，也未取得真机运行截图。上述验证为同源 Chromium 移动横屏等价实测；建议在具备 KVM 的环境补做一次真实模拟器/真机回归。
- **已知非致命日志**：WASM 引擎首次写入 `options.txt` 前，上游内核会用默认值 `4` 触发一次 `Error saving option 模拟距离: Value 4 outside of range [5:17]`；我们的 `opts.simulationDistance = 5` 已将最终落盘值修正为合法 `5`（从 `_eaglercraft_1.21.g` 解码确认），不影响主菜单与游玩。

## 授权与使用边界

内置 MC 客户端来自用户提供的微云分发包，属于 Eaglercraft / StarRealm 网页客户端衍生版本。**Minecraft 名称、美术、音乐与游戏内容归 Mojang Studios / Microsoft 所有**，本项目只做本地离线托管与手机适配封装，不主张相关权利；请先确认您对该分发包的使用与再分发授权。`wss/` 目录中的服务器配置为示例模板，默认服务器地址含「你的域名」占位且启动页已过滤，开箱即为离线单机体验，不连接任何外部服务器、不包含任何账号凭据。

## 安装

到 [Releases](https://github.com/ChaosSurvivalProject/xqly-app/releases/latest) 下载 `xqly-app-v2.7.0-android-universal-release.apk`（或 OTA 命名的 `xqly-app-v2.7.0.apk`），用文件管理器打开安装（首次需允许「未知来源」）。校验：

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --print-certs xqly-app-v2.7.0.apk | grep SHA-256
```

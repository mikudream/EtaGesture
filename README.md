# Eta 手势（EtaGesture）

HyperOS 4 手势条增强的 LSPosed 模块：**双击**手势条唤出 **Eta 助手浮窗**，**长按**手势条唤出
**Google 一圈即搜**（Circle to Search）。全部复用系统手势逻辑，不监听、不消费触摸事件。

## 功能

- **双击手势提示线 → Eta 助手浮窗**（与长按电源键唤出同一个界面）
- **长按手势提示线 → Google 识屏**（一圈即搜）
- 两种手势成功后都有可选震动反馈（设置页开关，默认开）
- 设置页可隐藏/恢复桌面图标；隐藏后仍可从 LSPosed 管理器「打开」进入
- 开关实时生效；日志标签 `[EtaGesture]`

## 原理（全部复用系统逻辑）

系统把「双击 / 长按手势提示线」交给超级小爱的 VoiceService 时，桌面会通过
`ActivityManagerService.startService` 发出一个带固定签名的 `ACTION_ASSIST` 请求——
**即使小爱未安装也会发**。模块只在 system_server 拦截这两类请求并改道：

```
桌面判定手势
  → ActivityManagerService.startService(
       action = android.intent.action.ASSIST,
       component = com.miui.voiceassist/com.xiaomi.voiceassistant.VoiceService,
       voice_assist_function_key = wake_up_voice_assist  |  start_screen_recognition,
       triggerType = NavDoubleClick  |  NavLongPress,
       voice_assist_start_from_key = ..._gesture_line)
  → 模块命中签名，取消原启动
       NavDoubleClick → 取消原启动，改为通过 voiceinteraction 唤起 Eta 助手浮窗
       NavLongPress   → 取消原启动，改为调用 contextual_search 唤起 Google 识屏
```

要点：

- **不监听输入**：没有 `InputEventReceiver` Hook，触摸热路径零开销；
- **不 hook 小爱**：只认 system_server 里的启动请求，小爱装不装都行；
- **不需要自己判断全屏**：手势条隐藏时系统不会产生这些请求（实测游戏全屏下双击/长按均无请求）；
- **不误伤普通请求**：三个字段必须同时命中才接管；
- **失败回退**：触发失败时保留原请求，不影响系统原有行为；
- 两条路径与长按识屏共用 500ms 冷却，同一次手势只唤醒一次。

## 使用前提

1. 系统设置 → 系统导航方式：
   - **双击手势提示线** 设为「语音助手」（`NavDoubleClick=VoiceAssistant`）
   - **长按手势提示线** 设为「超级小爱识屏」（`NavLongPress=VoiceAssistantScreenRecognizer`）
   - 两者都**不需要安装小爱同学**，它只是桌面发请求的目标包名
2. 已安装 Eta（双击唤出用），建议设为默认数字助理
3. 长按识屏需已安装 Google App
4. LSPosed 作用域：`system` + `com.google.android.googlequicksearchbox`

## 安装

1. 安装 APK：`io.github.mangi.etagesture`
2. 在 LSPosed 中启用模块 **Eta 手势**（`staticScope=true`，作用域按 APK 内 scope.list 自动应用）
3. 重启手机
4. 打开「Eta 手势」确认「LSPosed 已连接」，按需开关双击、长按识屏、震动与桌面图标

### 隐藏桌面图标

设置页开启后桌面图标立即消失。恢复方式：

1. LSPosed 管理器 → 模块 → Eta 手势 →「打开」→ 关闭「隐藏桌面图标」
2. `adb shell am start -n io.github.mangi.etagesture/.SettingsActivity`

隐藏只禁用桌面入口 alias（`MAIN + CATEGORY_LAUNCHER`）；模块另有一个常驻的
`MAIN + CATEGORY_INFO` 入口（`.SettingsInfoAlias`），桌面看不到，但
`getLaunchIntentForPackage()` 会优先解析它，所以 LSPosed 的「打开」在图标隐藏后依然可用。

## 设置页开关

| 开关 | 默认 | 说明 |
| --- | --- | --- |
| 启用手势条双击 | 开 | 关闭后不再拦截 NavDoubleClick 请求 |
| 长按手势条唤出 Google 识屏 | 开 | 关闭后恢复系统原行为 |
| 唤醒后震动反馈 | 开 | 双击/长按成功后各短震一次 |
| 隐藏桌面图标 | 关 | 见上 |

## 实机验证

Redmi K90 Pro Max（HyperOS 4 / OS4.0.6.0.XPMCNXM，Android 17），未安装小爱同学：

| 操作 | 结果 |
| --- | --- |
| 桌面双击手势条 | 焦点 → `EtaAssistantOverlay`，小爱未被唤起 |
| 桌面长按手势条 | 焦点 → `com.google.android.googlequicksearchbox/...ContextualSearchEntrypoint` |
| 震动反馈 | `dumpsys vibrator_manager` 每次触发都出现 `uid=1000 … Prebaked=CLICK` |
| 游戏全屏双击/长按 | 焦点保持游戏，无任何请求、不触发 |
| 双击开关关闭 | 双击无反应（请求放行，系统原逻辑执行） |
| 单元测试 | `ScreenSearchRequestTest` / `EtaDoubleTapRequestTest` 共 12 项通过 |

## 排障

```text
adb logcat -s "[EtaGesture]"
```

正常启动应看到：

```text
模块载入 process=system
系统识屏服务 Hook 已安装
已挂钩 ActivityManagerService 双击唤醒请求
已挂钩 ActivityManagerService 识屏请求（长按手势条）
```

- 双击/长按无反应：确认系统里对应手势已按上面「使用前提」设置，且模块已重启生效。
- 长按唤出的是小爱而不是 Google：日志里没有「已挂钩 ActivityManagerService 识屏请求」。
- 触发失败时诊断信息写入 `/data/system/etagesture-debug.log`（仅失败时写入）。

## 构建

```text
set JAVA_HOME=C:\Program Files\Java\jdk-17
set ANDROID_HOME=D:\DSH\Tools\toolchains\android-sdk
gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

- libxposed API 102：`app/libs/libxposed/*.jar`
- `module.prop`：minApi/targetApi 102、staticScope=true、exceptionMode=protective
- 产物：`app/build/outputs/apk/debug/app-debug.apk`

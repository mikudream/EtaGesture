# Eta 手势（EtaGesture）

在 HyperOS 4（Android 17，含国行小米）上，为手势导航条增加：

- **双击小白条** → 唤出 **Eta 助手浮窗**（与长按电源键唤出同一个界面）

这是一个**独立**的 libxposed API 102 模块，不修改 Eta 本体；Eta 保持官方版本即可。首选路径通过系统助理会话直接唤出浮窗，不依赖 Eta 的 Activity；只有会话不可用时才回退启动 Eta 的 ASSIST 桥接 Activity。

![设置页](docs/screenshot.png)

## 功能

- 在 system_server 进程旁路观察输入事件，只在底部手势条区域识别双击，不消费触摸、不改变系统手势。
- 判定条件：单指、按下与抬起都在手势条区域、位移不超过触摸阈值、时长不超过长按阈值；第二下与第一下抬手的间隔、两次落点距离受系统双击阈值约束。
- 三键/双键导航、锁屏、开关关闭时不触发；多指、滑动、取消都会作废当前按压。
- 识别后先通过 `voiceinteraction` Binder 调 `showSessionForActiveService`，由系统直接显示 Eta 助理会话（与长按电源键一致）；失败时回退向 `io.github.mangi.eta/io.github.mangi.eta.agent.voice.EtaVoiceAssistActivity` 发送 `ACTION_ASSIST`。
- **唤醒后震动反馈**：会话成功显示或 Activity 启动成功后短震一次，可在设置页关闭。
- **隐藏桌面图标**：设置页可隐藏/恢复桌面图标，隐藏后双击与模块功能不受影响。
- **长按手势条唤出 Google 识屏**：桌面长按手势提示线时会向超级小爱发识屏请求（**即使小爱未安装也会发**），模块在 `system_server` 拦截这次启动请求，改为调用系统 `contextual_search` 唤起 Google 的一圈即搜（Circle to Search）。不依赖也不 hook 小爱。
- **全屏/沉浸式不再误触发**：手势条被系统隐藏时（`DisplayPolicy` 中的导航条窗口不可见），双击手势条位置也不会唤出 Eta；手势条重新可见后自动恢复。只认默认显示（display 0）的策略，并通过 `DisplayContent` 读取实时 `DisplayPolicy`，避免 Eta 虚拟屏或过期实例导致判断失效。
- 设置页开关实时生效（RemotePreferences），无需重启；日志标签 `[EtaGesture]`。

## 为什么在 system_server 里做

HyperOS 4 起手势条触摸由桌面原生手势运行时分发：`dumpsys input` 中
`[Gesture Monitor] swipe-up` 属于 `com.miui.home`，SystemUI 的 `NavigationBar0` 窗口
touchable region 为空，桌面 Java 导航视图收不到事件，模块也无法注入桌面进程。

本模块只注入 `system`（system_server），挂钩
`android.view.InputEventReceiver.dispatchInputEvent` 旁路观察 system_server 自己那两个
常驻全屏 SPY 手势监视器（`miui-gesture`、`vibrator-input`）。命中双击后直接通过
`voiceinteraction` Binder 调 `showSessionForActiveService` 显示 Eta 助理会话——与长按电源键
同一条路径，既不受 SystemUI 输入通道生命周期影响，也不会被第三方应用的后台启动 Activity
限制拦截。会话调用失败时才回退启动 Eta 的 ASSIST 桥接 Activity。

同一物理触摸会同时投递给多个 receiver，桌面的手势识别还可能只向其中一路插入 `CANCEL`。
因此每个 receiver 维护独立的状态：任一干净事件流识别出双击即可；未移动且时长在阈值内的
`CANCEL` 当作这次点击的释放，避免只有 `DOWN+CANCEL` 的流被吞掉。触发后统一做 500ms 冷却，
避免多路重复唤起。

参考项目 [Gemini-For-HyperOS4](https://github.com/fulu2778/Gemini-For-HyperOS4) 同样在
system_server 内完成电源键与系统入口接管。

## 性能设计

`InputEventReceiver.dispatchInputEvent` 是全系统最热的输入路径，模块回调按下面的顺序逐级收敛，
目标是不给输入分发增加可观测的负担：

1. **常量级预筛**：来源（触摸屏）与动作类型先过滤，非触摸、非按下/移动/抬起/取消事件立即返回。
2. **无锁快路径**：用 volatile 缓存的手势条上边界比较坐标，屏幕中部的事件不进入同步块，
   因此滚动、输入法等高频 `MOVE` 不会争抢模块锁。几何在每次 `ACTION_DOWN` 时按窗口高度校准，
   旋转/分屏后自动刷新。
3. **缓存反射**：导航条 `isVisible()`、`KeyguardManager.isKeyguardLocked()`、
   `DisplayContent.getDisplayId()`、`voiceinteraction` 的 `showSessionForActiveService`
   等句柄首次解析后缓存，热路径不再做方法查找。
4. **零分配**：判定全程只用基本类型与预先分配的小环数组，不构造对象、不加延迟任务、不建线程。
5. **去重逻辑独立**：乱序/重复副本过滤拆到 `EventDeduplicator`，纯数值实现并有单元测试。

日志只在状态变化（可见/隐藏切换）与真正触发时输出，不参与热路径判断。

## 适用范围

- HyperOS 4 / Android 17（在 Redmi K90 Pro Max，OS4.0.6.0.XPMCNXM 上实测）
- LSPosed（支持 libxposed API 102）
- 已安装 Eta，并建议将 Eta 设为默认数字助理
- 长按识屏另需：已安装 Google App，且系统「长按手势提示线」设为「超级小爱识屏」（无需安装小爱同学）

## 安装

1. 安装 APK：`io.github.mangi.etagesture`
2. 在 LSPosed 中启用模块 **Eta 手势**
3. 作用域只需勾选：

   | 包名 | 用途 |
   |---|---|
   | `system` | 观察 system_server 手势监视器输入并唤出 Eta 助理会话 |
   | `com.google.android.googlequicksearchbox` | 让 Google 认为本机具备一圈即搜资格 |

4. 重启手机
5. 打开「Eta 手势」确认状态为「LSPosed 已连接」，按需开关双击、震动与桌面图标

### 长按手势条唤出 Google 识屏

前置条件：

1. 系统设置 → 系统导航方式 → **长按手势提示线** 选择 **超级小爱识屏**
   （`settings get secure NavLongPress` 应为 `VoiceAssistantScreenRecognizer`；
   **不需要安装小爱同学**，它只是桌面发请求的目标包名）
2. 已安装 Google App
3. LSPosed 作用域已勾选 `com.google.android.googlequicksearchbox`，并已重启手机
4. 设置页「长按手势条唤出 Google 识屏」开关已打开（默认开启）

实现路径：

```
桌面（Flutter）判定长按
  → ActivityManagerService.startService(
       action=android.intent.action.ASSIST,
       comp=com.miui.voiceassist/com.xiaomi.voiceassistant.VoiceService,
       voice_assist_function_key=start_screen_recognition,
       triggerType=NavLongPress,
       voice_assist_start_from_key=long_press_fullscreen_gesture_line)
  → 模块在 system_server 命中签名：取消原启动
  → contextual_search Binder（识屏包由模块指向 Google App）
  → Google App 一圈即搜浮层（Google 进程内补齐机型/特性资格）
```

说明：

- 只有在桌面发出上述固定签名的识屏请求时才接管，普通助理请求不受影响；
- 长按手势本身由桌面判定，全屏/沉浸式（手势条隐藏）时桌面不会发请求，因此不会误触发；
- 触发失败（Google 未装、识屏服务不可用）时保留原请求，不影响系统原有行为；
- 与双击共用 800ms 冷却，避免同一次长按被多次投递时重复唤起；
- 修改开关后建议重启手机（Google App 进程内的机型伪装只在进程启动时生效）。

### 验证长按识屏

```text
adb logcat -s "[EtaGesture]"                      # 应看到：
  模块载入 process=com.google.android.googlequicksearchbox
  Google App 资格补齐已安装
  已挂钩 ActivityManagerService 识屏请求（长按手势条）
  长按手势条识屏已交给 Google（Circle to Search）

# 在桌面上模拟长按手势条（900ms 按住不动）
adb shell input swipe 600 2580 600 2580 900
adb shell dumpsys window | grep -i mCurrentFocus  # 应出现 Google App 的识屏界面
```

若日志没有「已挂钩 ActivityManagerService 识屏请求」，说明该 ROM 的请求路径不同；
若出现「触发 Google 识屏失败」，可查看 `/data/system/etagesture-debug.log` 里的失败原因
（诊断日志只在失败时写入）。

### 隐藏桌面图标

设置页打开「隐藏桌面图标」并确认后，桌面图标立即消失（双击手势条与模块功能不受影响）。

隐藏只禁用桌面入口 alias（`MAIN + CATEGORY_LAUNCHER`）。模块另有一个**常驻**的
`MAIN + CATEGORY_INFO` 入口（`.SettingsInfoAlias`）：

- 桌面启动器只查询 `CATEGORY_LAUNCHER`，所以它不会出现在桌面；
- `PackageManager.getLaunchIntentForPackage()` 会**优先**解析 `CATEGORY_INFO`，
  因此 LSPosed 管理器的「打开」在图标隐藏后依然可用。

恢复图标的两种方式：

1. LSPosed 管理器 → 模块 → Eta 手势 →「打开」→ 关闭「隐藏桌面图标」
2. `adb shell am start -n io.github.mangi.etagesture/.SettingsActivity`

隐藏状态会保存在本机，应用升级后保持。

## 实机验证

Redmi K90 Pro Max（HyperOS 4 / OS4.0.6.0.XPMCNXM，Android 17）：

| 操作 | 结果 |
| --- | --- |
| 单击手势条 | 不触发 |
| 双击手势条 | 触发一次，Eta 助手浮窗覆盖当前应用（不切换任务） |
| 连续多次双击 | 每次双击各触发一次 |
| 会话路径日志 | `已通过助理会话唤出 Eta` |
| 全屏手势条隐藏 | 游戏全屏下日志出现 `手势条当前隐藏，忽略双击`，不触发；退出全屏后恢复 `手势条当前可见` 并正常触发 |
| 震动反馈 | `dumpsys vibrator_manager` 的 Recent vibrations 中每次唤醒都出现 `android (uid=1000) | usage: TOUCH | Prebaked=CLICK` |
| 隐藏桌面图标 | 隐藏后 `CATEGORY_LAUNCHER` 查询不再返回本应用（桌面无图标），`CATEGORY_INFO` 查询仍返回 `.SettingsInfoAlias` 且可正常启动设置页（LSPosed「打开」可用）；关闭开关后图标恢复 |

![双击唤出 Eta 助手浮窗](docs/overlay.png)

对应日志：`[EtaGesture] 手势条输入监听已生效`、`[EtaGesture] 手势条双击，唤出 Eta 助手浮窗`、
`[EtaGesture] 已通过助理会话唤出 Eta`。

## 排障

日志统一带 `[EtaGesture]` 前缀：

```text
adb logcat -s "[EtaGesture]"
```

正常启动应看到：

```text
模块载入 process=system
已挂钩 InputEventReceiver.dispatchInputEvent
已挂钩 DisplayPolicy 构造器（全屏手势条隐藏判定）
已挂钩 DisplayContent 构造器
已捕获显示 0 的 DisplayPolicy
已捕获显示 0 的 DisplayContent
手势条输入监听已生效          （第一次在底部横条上触摸后）
手势条当前隐藏，忽略双击      （进入全屏/沉浸式时）
手势条当前可见                （退出全屏后）
手势条双击，唤出 Eta 助手浮窗
已通过助理会话唤出 Eta        （无此条时看下一行）
已启动 Eta ASSIST 桥接 Activity
```

常见问题：

- 双击无反应：确认 LSPosed 作用域勾选 `system` 且已重启；日志没有「已挂钩」说明模块未注入 system_server。
- 有触发日志但没有界面：把 Eta 设为默认数字助理（首选会话路径），或确认 Eta 已安装且悬浮窗权限可用（回退路径）。
- 单击就触发/触发两次：本模块已按事件时间去重并做 500ms 触发冷却；若仍复现，请附日志。
- 三键导航下不生效：双击判定只在手势导航模式启用。
- 全屏下仍触发：日志里没有「已挂钩 DisplayPolicy 构造器」说明该 ROM 的 DisplayPolicy 结构不同，请附日志；正常模式被误判为隐藏时同样看这两行状态日志。

## 构建

要求 JDK 17 + Android SDK 36；libxposed API 102 的 jar 已放在 `app/libs/libxposed/`。

```text
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

## 已知限制

- 依赖 system_server 的手势监视器能收到手势条这一路输入；若某些 ROM 把它完全交给其它进程，模块不会生效（日志可区分）。
- 首选会话路径要求 Eta 是默认数字助理；否则回退启动 Eta 的 ASSIST 桥接 Activity。
- 长按手势条只接管「桌面 → 小爱 VoiceService」的识屏请求，不拦截普通助理请求。
- Google/厂商 ROM 升级后若方法签名变化，需要按新版本适配。

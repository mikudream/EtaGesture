修复长按识屏：改为拦截桌面发出的识屏请求，不依赖小爱。

## 问题

v1.2.0 / v1.3.0 的长按识屏沿用了「hook 超级小爱」的思路（或试图从 system_server 输入监视器识别长按），
但：

1. 卸载小爱后，小爱侧 Hook 不会触发；
2. 手势条按下后桌面手势运行时会**立刻抢占输入流**，system_server 的旁路监视器只能看到
   `DOWN + CANCEL`，测不到按住时长。

## 修复

实机抓到的真实链路（卸载小爱后依然发生）：

```
桌面（Flutter）判定长按
  → ActivityManagerService.startService(
       action=android.intent.action.ASSIST,
       component=com.miui.voiceassist/com.xiaomi.voiceassistant.VoiceService,
       voice_assist_function_key=start_screen_recognition,
       triggerType=NavLongPress,
       voice_assist_start_from_key=long_press_fullscreen_gesture_line)
```

现在模块在 system_server 挂钩 `ActivityManagerService.startService` / `startForegroundService`，
命中上述固定签名时取消原启动，改为调用系统 `contextual_search` 唤起 Google 的一圈即搜。

- 不 hook 小爱，也不需要安装小爱；
- 普通助理请求不受影响（三个字段必须同时命中）；
- 触发失败时保留原请求，不影响系统原有行为；
- 800ms 冷却，避免同一次长按重复投递导致多次唤起。

## 使用前提

1. 系统导航设置里「长按手势提示线」设为 **超级小爱识屏**
   （`settings get secure NavLongPress` = `VoiceAssistantScreenRecognizer`，无需安装小爱）
2. 已安装 Google App
3. LSPosed 作用域：`system` + `com.google.android.googlequicksearchbox`
4. 设置页「长按手势条唤出 Google 识屏」开关打开（默认开启）

## 实机验证（Redmi K90 Pro Max / HyperOS 4 / Android 17，未安装小爱）

| 操作 | 结果 |
| --- | --- |
| 长按手势条 900ms | 焦点变为 `com.google.android.googlequicksearchbox/...LensientActivity`（Google 识屏） |
| 再次长按 | 焦点变为 `...apps.lens.ContextualSearchEntrypoint`，未重复唤起 |
| 双击手势条（回归） | 正常唤出 `EtaAssistantOverlay` |
| 返回键 | 识屏界面正常退出 |

## 其它

- 双击唤出 Eta、全屏不误触发、震动反馈、隐藏图标等行为保持不变。
- 诊断：失败原因写入 `/data/system/etagesture-debug.log`（仅失败时写入）。

## 安装

覆盖安装后**重启手机**。

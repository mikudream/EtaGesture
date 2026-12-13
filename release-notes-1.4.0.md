全面改为「拦截系统请求」实现，删除自己监听输入与全屏判定的全部代码。

## 变化

之前双击靠 hook `InputEventReceiver` 观察触摸、自己判定手势条区域与全屏隐藏。
现在两条手势都复用系统逻辑：

```
桌面判定手势 → ActivityManagerService.startService(固定签名的 ACTION_ASSIST 请求)
  → 模块命中签名，取消原启动
       NavDoubleClick → 唤起 Eta 助手浮窗（voiceinteraction，同原来）
       NavLongPress   → 唤起 Google 一圈即搜（contextual_search）
```

因此删除了 `GestureBarHook`、`DoubleTapDetector`、`EventDeduplicator`、
`DisplayPolicy`/`DisplayContent` 探测等全部输入观察代码：

- 触摸热路径 **零开销**（不再有 `dispatchInputEvent` Hook）；
- 全屏隐藏判定交给系统：手势条隐藏时系统不会产生这两类请求（实测游戏全屏下双击/长按均无请求）；
- 代码量与风险大幅下降。

## 新增

- **长按识屏震动反馈**：长按识屏成功后与双击一样短震一次，受「唤醒后震动反馈」开关控制。
- 两条路径共用 500ms 冷却，同一次手势只唤醒一次。

## 使用前提（有变化）

系统导航设置：

- **双击手势提示线** =「语音助手」（`NavDoubleClick=VoiceAssistant`）
- **长按手势提示线** =「超级小爱识屏」（`NavLongPress=VoiceAssistantScreenRecognizer`）
- 都**不需要安装小爱同学**

作用域：`system` + `com.google.android.googlequicksearchbox`。

## 实机验证（Redmi K90 Pro Max / HyperOS 4 / Android 17，未安装小爱）

| 操作 | 结果 |
| --- | --- |
| 桌面双击手势条 | 焦点 → `EtaAssistantOverlay`，小爱未被拉起，震动一次 |
| 桌面长按手势条 | 焦点 → `com.google.android.googlequicksearchbox/...ContextualSearchEntrypoint`，震动一次 |
| 游戏全屏双击/长按 | 焦点保持游戏，无请求、不触发 |
| 单元测试 | 12 项通过 |

## 安装

覆盖安装后**重启手机**。

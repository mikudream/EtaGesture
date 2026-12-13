新增：长按手势条唤出 Google 识屏（Circle to Search）。

## 新功能

长按手势条时，把 HyperOS 的「超级小爱识屏」请求转交给 Google 的一圈即搜。

实现链路与系统识屏一致：

```
长按手势条
  → HyperOS 生成 ACTION_ASSIST + start_screen_recognition + NavLongPress
  → 小爱 VoiceService.onStartCommand（模块拦截，com.miui.voiceassist）
  → contextual_search Binder（system_server 放行小爱 UID、识屏包指向 Google App）
  → Google App 一圈即搜浮层（Google 进程内补齐机型/特性资格）
```

任一环节失败都会继续执行小爱原本的识屏逻辑，不会出现长按无反应。

## 新的作用域

| 包名 | 用途 |
| --- | --- |
| `system` | 双击手势条 + 系统识屏服务配置 |
| `com.miui.voiceassist` | 拦截导航长按识屏请求并转交 Google |
| `com.google.android.googlequicksearchbox` | 让 Google 认为本机具备一圈即搜资格 |

`staticScope=true`，升级后 LSPosed 会按 APK 内的 scope.list 自动应用，重启手机即可。

## 使用前提

1. 系统设置 → 系统导航方式 → **长按手势提示线** 选 **超级小爱识屏**（`NavLongPress=VoiceAssistantScreenRecognizer`）
2. 已安装 Google App
3. 设置页「长按手势条唤出 Google 识屏」开关打开（默认开启）

## 其它

- 设置页新增对应开关；关闭后恢复小爱识屏。
- 修改该开关后需重启手机（Google 进程内的机型伪装只在进程启动时生效）。
- 双击手势条唤出 Eta、全屏不误触发、震动反馈、隐藏图标的行为保持不变。

## 安装

覆盖安装后**重启手机**。

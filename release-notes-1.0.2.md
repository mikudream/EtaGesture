修复全屏状态仍触发的问题。

## 修复

- v1.0.1 在部分情况下读到的是非默认显示（或已过期）的 `DisplayPolicy`，导致全屏时仍判定手势条可见。
- 现在只捕获 **display 0** 的 `DisplayPolicy`，并通过 `DisplayContent` 的实时 `mDisplayPolicy` 读取；Eta 虚拟屏或过期实例不会再影响判断。
- 实测：游戏全屏（手势条隐藏）下双击不再触发；退出全屏后自动恢复。

## 新增日志

- `已捕获显示 0 的 DisplayPolicy`
- `已捕获显示 0 的 DisplayContent`
- `手势条当前隐藏，忽略双击` / `手势条当前可见`

## 安装

- 覆盖安装本 APK 后**重启手机**（system_server 注入生效）。
- 其余配置与 v1.0.0 相同：LSPosed 作用域 `system`，Eta 为默认数字助理（或授予悬浮窗权限）。

校验：debug 签名，直接 sideload 安装。

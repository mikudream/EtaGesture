修复「隐藏桌面图标后，LSPosed 管理器的『打开』也无法进入设置页」的问题。

## 原因

LSPosed 的「打开」按钮通过 `PackageManager.getLaunchIntentForPackage()` 解析入口。
隐藏图标是靠禁用 `MAIN + CATEGORY_LAUNCHER` 的 alias 实现的，入口一禁用，这个方法就返回 null，
LSPosed 于是无法打开应用界面。

## 修复

新增一个**常驻启用**的 `MAIN + CATEGORY_INFO` 入口（`.SettingsInfoAlias`）：

- 桌面启动器只查询 `CATEGORY_LAUNCHER`，因此它不会出现在桌面上；
- `getLaunchIntentForPackage()` 会先找 `CATEGORY_INFO` 入口、再退回 `CATEGORY_LAUNCHER`，
  所以 LSPosed 在图标隐藏后依然能打开设置页。

隐藏图标开关现在只禁用桌面 alias（`.SettingsAlias`），不再影响 `.SettingsInfoAlias`。

## 恢复图标的两种方式

1. LSPosed 管理器 → 模块 → Eta 手势 →「打开」→ 关闭「隐藏桌面图标」
2. `adb shell am start -n io.github.mangi.etagesture/.SettingsActivity`

## 实机验证（Redmi K90 Pro Max / OS4.0.6.0.XPMCNXM）

| 场景 | `CATEGORY_LAUNCHER` | `CATEGORY_INFO` |
| --- | --- | --- |
| 图标显示 | 返回 `.SettingsAlias` | 返回 `.SettingsInfoAlias` |
| 图标隐藏 | 无返回（桌面无图标） | 仍返回 `.SettingsInfoAlias`，可正常启动设置页 |

## 安装

覆盖安装本 APK 后**重启手机**（system_server 注入生效）。作用域仍只需 `system`。

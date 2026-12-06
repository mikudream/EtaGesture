性能与代码质量优化，功能行为不变。

## 优化

- **无锁快路径**：用 volatile 缓存的手势条上边界先过滤坐标，屏幕中部的 `MOVE`/`UP` 不再进入同步块；几何在每次按下时按窗口高度校准，旋转与分屏后自动刷新。
- **缓存反射**：导航条 `isVisible()`、`KeyguardManager.isKeyguardLocked()`、`DisplayContent.getDisplayId()`、`voiceinteraction.showSessionForActiveService` 等句柄首次解析后复用，热路径不再做方法查找。
- **抽出 `EventDeduplicator`**：乱序/重复副本过滤改为独立纯数值类，新增 6 个单元测试覆盖同签名去重、乱序副本、非相邻副本、环形淘汰与重置。
- **零分配**：判定链路只用基本类型与预分配数组，不构造对象、不建线程、不加延迟任务。
- 清理：设置页改用标准 `CompoundButton.OnCheckedChangeListener`，去掉自定义接口。

## 行为

- 功能与 v1.0.2 完全一致：双击唤出、震动反馈、隐藏图标、全屏不触发。

## 实机验证

- 桌面双击：`手势条当前可见` → `手势条双击` → `已通过助理会话唤出 Eta`。
- 游戏全屏：`手势条当前隐藏，忽略双击`，焦点保持游戏不变。
- 退出全屏后再次双击：正常唤出。

## 安装

覆盖安装后**重启手机**（system_server 注入生效）。作用域仍只需 `system`。

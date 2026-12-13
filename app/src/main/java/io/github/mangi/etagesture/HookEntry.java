package io.github.mangi.etagesture;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam;

/**
 * libxposed API 102 模块入口。
 *
 * 全部复用系统手势逻辑：不监听输入事件。
 *
 * 系统把「双击/长按手势提示线」交给超级小爱的 VoiceService 时，
 * 桌面会向 system_server 发 startService 请求（即使小爱未安装也会发）。
 * 模块只在 ActivityManagerService 上拦截这两类固定签名的请求：
 * - NavDoubleClick  → 改为唤起 Eta 助手浮窗；
 * - NavLongPress    → 改为唤起 Google 一圈即搜。
 *
 * 全屏/沉浸式下手势条隐藏时，系统本身不会产生这些请求，因此无需模块再判定。
 *
 * 作用域：
 * - system（system_server）：请求拦截与系统识屏服务配置；
 * - com.google.android.googlequicksearchbox：一圈即搜资格补齐。
 */
public final class HookEntry extends XposedModule {
    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        Prefs.attach(this);
        Logs.info(this, "模块载入 process=" + param.getProcessName());
    }

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        ClassLoader classLoader = param.getClassLoader();
        try {
            SystemServerSearchHooks.install(this, classLoader);
        } catch (Throwable t) {
            Logs.warn(this, "安装系统识屏服务 Hook 失败", t);
        }
        try {
            EtaDoubleTapHook.install(this, classLoader);
        } catch (Throwable t) {
            Logs.warn(this, "安装双击唤醒改道 Hook 失败", t);
        }
        try {
            ScreenSearchTriggerHook.install(this, classLoader);
        } catch (Throwable t) {
            Logs.warn(this, "安装长按识屏接管 Hook 失败", t);
        }
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (Constants.GOOGLE_PACKAGE.equals(param.getPackageName())) {
            try {
                GoogleSpoofHook.install(this, param.getClassLoader());
            } catch (Throwable t) {
                Logs.warn(this, "安装 Google 资格 Hook 失败", t);
            }
        }
    }
}

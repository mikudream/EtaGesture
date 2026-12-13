package io.github.mangi.etagesture;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam;

/**
 * libxposed API 102 模块入口。
 *
 * 作用域：
 * - system（system_server）：双击手势条的输入观察、全屏判定、系统识屏服务配置；
 * - com.miui.voiceassist：把「长按手势条识屏」从小爱转交给 Google 识屏；
 * - com.google.android.googlequicksearchbox：让 Google 认为本机具备一圈即搜资格。
 */
public final class HookEntry extends XposedModule {
    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        Prefs.attach(this);
        Logs.info(this, "模块载入 process=" + param.getProcessName());
    }

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        try {
            GestureBarHook.install(this, param.getClassLoader());
        } catch (Throwable t) {
            Logs.warn(this, "安装手势条 Hook 失败", t);
        }
        try {
            SystemServerSearchHooks.install(this, param.getClassLoader());
        } catch (Throwable t) {
            Logs.warn(this, "安装系统识屏服务 Hook 失败", t);
        }
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        String packageName = param.getPackageName();
        if (Constants.VOICEASSIST_PACKAGE.equals(packageName)) {
            try {
                ScreenSearchHook.install(this, param.getClassLoader());
            } catch (Throwable t) {
                Logs.warn(this, "安装小爱识屏 Hook 失败", t);
            }
        } else if (Constants.GOOGLE_PACKAGE.equals(packageName)) {
            try {
                GoogleSpoofHook.install(this, param.getClassLoader());
            } catch (Throwable t) {
                Logs.warn(this, "安装 Google 资格 Hook 失败", t);
            }
        }
    }
}

package io.github.mangi.etagesture;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam;

/**
 * libxposed API 102 模块入口。
 *
 * 作用域：
 * - system（system_server）：手势条双击识别、全屏判定、系统识屏服务配置，
 *   以及把「长按手势条识屏」的启动请求转交给 Google 识屏；
 * - com.google.android.googlequicksearchbox：让 Google 认为本机具备一圈即搜资格。
 *
 * 长按识屏不依赖也不 hook 超级小爱（com.miui.voiceassist）：
 * 桌面的长按请求本来就会经过 system_server 的 ActivityManagerService。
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
        try {
            ScreenSearchTriggerHook.install(this, param.getClassLoader());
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

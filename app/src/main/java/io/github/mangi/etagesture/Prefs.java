package io.github.mangi.etagesture;

import android.content.SharedPreferences;

import io.github.libxposed.api.XposedModule;

/**
 * Hook 进程侧的只读配置。
 *
 * 框架在模块加载时下发 RemotePreferences，各进程缓存同一份只读视图；
 * 个别进程在 onModuleLoaded 阶段服务尚未就绪，因此读取时还会惰性重试。
 */
final class Prefs {
    private static volatile XposedModule module;
    private static volatile SharedPreferences preferences;

    private Prefs() {
    }

    static void attach(XposedModule xposedModule) {
        module = xposedModule;
        resolve();
    }

    static boolean getBoolean(String key, boolean fallback) {
        SharedPreferences current = preferences;
        if (current == null) {
            current = resolve();
        }
        if (current == null) {
            return fallback;
        }
        try {
            return current.getBoolean(key, fallback);
        } catch (Throwable t) {
            return fallback;
        }
    }

    /** 桌面手势条双击开关。 */
    static boolean gestureEnabled() {
        return getBoolean(Constants.KEY_ENABLED, true);
    }

    /** 长按手势条唤出 Google 识屏开关。 */
    static boolean screenSearchEnabled() {
        return getBoolean(Constants.KEY_SCREEN_SEARCH, true);
    }

    private static synchronized SharedPreferences resolve() {
        if (preferences != null) {
            return preferences;
        }
        XposedModule current = module;
        if (current == null) {
            return null;
        }
        try {
            preferences = current.getRemotePreferences(Constants.PREFS_GROUP);
        } catch (Throwable ignored) {
            // 服务尚未就绪，下次读取时再试。
        }
        return preferences;
    }
}

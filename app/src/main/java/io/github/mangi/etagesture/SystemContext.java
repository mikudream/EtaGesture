package io.github.mangi.etagesture;

import android.content.Context;

import java.lang.reflect.Method;

/** system_server 的 System Context（用于启动 Eta / 震动）。 */
final class SystemContext {
    private static volatile Context cached;

    private SystemContext() {
    }

    static Context get() {
        Context current = cached;
        if (current != null) {
            return current;
        }
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method currentThread = activityThread.getDeclaredMethod("currentActivityThread");
            currentThread.setAccessible(true);
            Object thread = currentThread.invoke(null);
            if (thread == null) {
                return null;
            }
            Method systemContext = activityThread.getDeclaredMethod("getSystemContext");
            systemContext.setAccessible(true);
            Object value = systemContext.invoke(thread);
            if (value instanceof Context) {
                cached = (Context) value;
                return cached;
            }
        } catch (Throwable ignored) {
            // 取不到时返回 null，由调用方决定回退。
        }
        return null;
    }
}

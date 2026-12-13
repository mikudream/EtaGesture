package io.github.mangi.etagesture;

import android.content.ComponentName;
import android.content.Intent;
import android.os.SystemClock;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * system_server 侧：把「长按手势条识屏」的启动请求转交给 Google 识屏。
 *
 * HyperOS 4 的桌面是 Flutter 应用，长按判定在 native 层；它在长按后仍会通过
 * `ActivityManagerService.startService` 向超级小爱的 VoiceService 发起识屏请求。
 * 这里直接拦截这次启动：命中识屏签名就唤起 Google 的 contextual_search，
 * 并取消原请求（小爱没装时原请求本来也会失败）。
 *
 * 不 hook 小爱自身，也不要求安装小爱。
 */
final class ScreenSearchTriggerHook {
    private static final String AMS_CLASS = "com.android.server.am.ActivityManagerService";
    private static final long TRIGGER_COOLDOWN_MS = 800L;

    private static long lastTriggerUptime;

    private ScreenSearchTriggerHook() {
    }

    static void install(XposedModule module, ClassLoader classLoader) {
        Class<?> service = Reflect.findClass(classLoader, AMS_CLASS);
        if (service == null) {
            Logs.warn(module, "未找到 ActivityManagerService，跳过长按识屏接管", null);
            return;
        }
        int index = 0;
        for (Method method : service.getDeclaredMethods()) {
            String name = method.getName();
            if (!"startService".equals(name) && !"startForegroundService".equals(name)) {
                continue;
            }
            if (method.getReturnType() != ComponentName.class) {
                continue;
            }
            int intentIndex = indexOfIntent(method);
            if (intentIndex < 0) {
                continue;
            }
            try {
                method.setAccessible(true);
                int id = index++;
                module.hook(method)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .setId("eta.screen-search-" + name + "-" + id)
                        .intercept(chain -> {
                            Object argument = chain.getArg(intentIndex);
                            if (argument instanceof Intent
                                    && handleIntent(module, (Intent) argument)) {
                                // 已经交给 Google 识屏，取消原来的小爱启动请求。
                                return null;
                            }
                            return chain.proceed();
                        });
            } catch (Throwable ignored) {
                // 单个重载不可 Hook 时继续尝试其它重载。
            }
        }
        Logs.info(module, "已挂钩 ActivityManagerService 识屏请求（长按手势条）");
    }

    private static int indexOfIntent(Method method) {
        Class<?>[] parameterTypes = method.getParameterTypes();
        for (int i = 0; i < parameterTypes.length; i++) {
            if (parameterTypes[i] == Intent.class) {
                return i;
            }
        }
        return -1;
    }

    private static boolean handleIntent(XposedModule module, Intent intent) {
        if (!Prefs.screenSearchEnabled()) {
            return false;
        }
        if (!ScreenSearchRequest.matches(intent)) {
            return false;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastTriggerUptime < TRIGGER_COOLDOWN_MS) {
            return true;
        }
        lastTriggerUptime = now;
        boolean triggered = CircleToSearchInvoker.trigger();
        if (triggered) {
            Logs.info(module, "长按手势条识屏已交给 Google（Circle to Search）");
            Feedback.click(SystemContext.get(), module);
        } else {
            Logs.warn(module, "触发 Google 识屏失败，保留原启动请求", null);
            DebugLog.write("screen search trigger failed");
        }
        return triggered;
    }
}

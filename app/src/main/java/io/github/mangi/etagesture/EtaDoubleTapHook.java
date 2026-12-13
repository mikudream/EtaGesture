package io.github.mangi.etagesture;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * system_server 侧：把「双击手势条 → 唤醒语音助手」的启动请求改道为唤醒 Eta。
 *
 * 系统把「双击手势提示线」绑到语音助手后，桌面会向超级小爱的 VoiceService 发
 * ACTION_ASSIST 请求（即使小爱没装也会发）。这里在 ActivityManagerService 拦截它：
 * 命中双击签名就取消原启动，改为和原来一样通过 voiceinteraction 唤起 Eta 助手浮窗。
 *
 * 与输入观察（GestureBarHook）共用 {@link TriggerGate}，同一次手势只会唤醒一次。
 */
final class EtaDoubleTapHook {
    private static final String AMS_CLASS = "com.android.server.am.ActivityManagerService";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private EtaDoubleTapHook() {
    }

    static void install(XposedModule module, ClassLoader classLoader) {
        Class<?> service = Reflect.findClass(classLoader, AMS_CLASS);
        if (service == null) {
            Logs.warn(module, "未找到 ActivityManagerService，跳双击改道", null);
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
                        .setId("eta.double-tap-" + name + "-" + id)
                        .intercept(chain -> {
                            Object argument = chain.getArg(intentIndex);
                            if (argument instanceof Intent && handle(module, (Intent) argument)) {
                                // 已改道到 Eta，取消原来的小爱启动请求。
                                return null;
                            }
                            return chain.proceed();
                        });
            } catch (Throwable ignored) {
                // 单个重载不可 Hook 时继续。
            }
        }
        Logs.info(module, "已挂钩 ActivityManagerService 双击唤醒请求");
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

    private static boolean handle(XposedModule module, Intent intent) {
        if (!Prefs.gestureEnabled() || !EtaDoubleTapRequest.matches(intent)) {
            return false;
        }
        Context context = SystemContext.get();
        if (context == null) {
            return false;
        }
        if (!TriggerGate.tryAcquire()) {
            // 同一次手势已被输入观察路径处理过，仍然取消原请求，避免小爱被唤起。
            return true;
        }
        boolean vibrate = Prefs.getBoolean(Constants.KEY_VIBRATE, true);
        Logs.info(module, "双击手势条（拦截改道），唤出 Eta 助手浮窗");
        MAIN.post(() -> EtaWake.launch(context, module, vibrate));
        return true;
    }
}

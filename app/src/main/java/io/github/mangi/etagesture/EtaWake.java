package io.github.mangi.etagesture;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.service.voice.VoiceInteractionSession;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

/**
 * 从 system_server 唤出 Eta 助手。
 *
 * 首选与长按电源键完全相同的路径：通过 `voiceinteraction` Binder 调
 * `showSessionForActiveService`，由系统直接显示 Eta 的助理会话；
 * 失败时回退为启动 Eta 的 ASSIST 桥接 Activity。system_server 的启动不受
 * 第三方应用后台启动限制影响。唤醒成功后按开关短震一次作为反馈。
 *
 * 反射句柄在首次使用时解析并缓存，避免每次唤醒都做方法查找。
 */
final class EtaWake {
    private EtaWake() {
    }

    private static volatile Method getServiceMethod;
    private static volatile Method asInterfaceMethod;
    private static volatile Method showSessionMethod;

    static void launch(Context context, XposedModule module, boolean vibrate) {
        boolean shown = showAssistantSession(module);
        if (!shown) {
            shown = startAssistActivity(context, module);
        }
        if (shown && vibrate) {
            vibrate(context, module);
        }
    }

    private static boolean showAssistantSession(XposedModule module) {
        try {
            Method getService = getServiceMethod;
            if (getService == null) {
                getService = Class.forName("android.os.ServiceManager")
                        .getMethod("getService", String.class);
                getServiceMethod = getService;
            }
            IBinder binder = (IBinder) getService.invoke(null, "voiceinteraction");
            if (binder == null) {
                log(module, "voiceinteraction 服务不可用", null);
                return false;
            }
            Method asInterface = asInterfaceMethod;
            if (asInterface == null) {
                asInterface = Class.forName(
                                "com.android.internal.app.IVoiceInteractionManagerService$Stub")
                        .getMethod("asInterface", IBinder.class);
                asInterfaceMethod = asInterface;
            }
            Object service = asInterface.invoke(null, binder);
            Method show = showSessionMethod;
            if (show == null) {
                for (Method method : service.getClass().getMethods()) {
                    if ("showSessionForActiveService".equals(method.getName())
                            && method.getParameterTypes().length == 5) {
                        method.setAccessible(true);
                        show = method;
                        break;
                    }
                }
                if (show == null) {
                    log(module, "voiceinteraction 缺少 showSessionForActiveService/5", null);
                    return false;
                }
                showSessionMethod = show;
            }
            Object result = show.invoke(service, new Bundle(), showFlags(), null, null, null);
            if (Boolean.TRUE.equals(result)) {
                log(module, "已通过助理会话唤出 Eta", null);
                return true;
            }
            log(module, "助理会话拒绝显示，回退 ASSIST Activity", null);
            return false;
        } catch (Throwable t) {
            log(module, "助理会话调用失败", t);
            return false;
        }
    }

    /** 与 Eta 电源键入口一致的展示标志：带屏截图 + 结构化屏幕内容。 */
    private static int showFlags() {
        int flags = 1 << 5; // SHOW_SOURCE_PUSH_TO_TALK
        flags |= constant("SHOW_WITH_ASSIST", 1);
        flags |= constant("SHOW_WITH_SCREENSHOT", 2);
        flags |= constant("SHOW_WITH_ASSIST_STRUCTURE_SCREEN_CONTENT", 0);
        return flags;
    }

    private static int constant(String name, int fallback) {
        try {
            Field field = VoiceInteractionSession.class.getField(name);
            return field.getInt(null);
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static boolean startAssistActivity(Context context, XposedModule module) {
        try {
            Intent intent = new Intent(Intent.ACTION_ASSIST)
                    .setClassName(Constants.ETA_PACKAGE, Constants.ETA_ASSIST_ACTIVITY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            context.startActivity(intent);
            log(module, "已启动 Eta ASSIST 桥接 Activity", null);
            return true;
        } catch (Throwable t) {
            log(module, "启动 Eta 助手失败（确认 Eta 已安装）", t);
            return false;
        }
    }

    /** 唤醒成功后的轻触反馈；震动不可用时只记录日志。 */
    private static void vibrate(Context context, XposedModule module) {
        try {
            VibratorManager manager = context.getSystemService(VibratorManager.class);
            Vibrator vibrator = manager != null
                    ? manager.getDefaultVibrator()
                    : context.getSystemService(Vibrator.class);
            if (vibrator == null || !vibrator.hasVibrator()) {
                return;
            }
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
        } catch (Throwable t) {
            log(module, "震动反馈失败", t);
        }
    }

    private static void log(XposedModule module, String message, Throwable throwable) {
        if (module == null) {
            return;
        }
        try {
            if (throwable == null) {
                module.log(Log.INFO, Constants.TAG, message);
            } else {
                module.log(Log.WARN, Constants.TAG, message + ": " + throwable);
            }
        } catch (Throwable ignored) {
            // 忽略日志失败。
        }
    }
}

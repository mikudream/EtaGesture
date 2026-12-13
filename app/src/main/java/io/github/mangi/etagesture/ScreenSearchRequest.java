package io.github.mangi.etagesture;

import android.content.Intent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 判断一个 Intent 是不是「长按手势条 → 识屏」请求。
 *
 * HyperOS 4 的桌面（Flutter）会在长按手势提示线后，向超级小爱的
 * VoiceService 发一个 ACTION_ASSIST 请求。即使小爱未安装，这个请求仍会走到
 * system_server 的 `ActivityManagerService.startService`，且携带固定的 extras：
 *
 *   voice_assist_function_key = start_screen_recognition
 *   triggerType               = NavLongPress
 *   voice_assist_start_from_key = long_press_fullscreen_gesture_line
 *
 * 只有三者同时命中才接管，避免劫持普通助理请求。
 */
final class ScreenSearchRequest {
    static final String FUNCTION_SCREEN_RECOGNITION = "start_screen_recognition";
    static final String TRIGGER_NAV_LONG_PRESS = "NavLongPress";

    private static final Set<String> NAVIGATION_SOURCES = new HashSet<>(Arrays.asList(
            "long_press_fullscreen_gesture_line",
            "long_press_home_key",
            "two_gesture_long_press"));

    private ScreenSearchRequest() {
    }

    static boolean matches(Intent intent) {
        if (intent == null) {
            return false;
        }
        return matches(
                intent.getAction(),
                intent.getStringExtra("voice_assist_function_key"),
                intent.getStringExtra("triggerType"),
                intent.getStringExtra("voice_assist_start_from_key"));
    }

    static boolean matches(String action, String functionKey, String triggerType, String startFrom) {
        return Intent.ACTION_ASSIST.equals(action)
                && FUNCTION_SCREEN_RECOGNITION.equals(functionKey)
                && TRIGGER_NAV_LONG_PRESS.equals(triggerType)
                && NAVIGATION_SOURCES.contains(startFrom);
    }
}

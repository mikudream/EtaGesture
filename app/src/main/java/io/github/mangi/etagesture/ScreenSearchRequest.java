package io.github.mangi.etagesture;

import android.content.Intent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 判断一次「超级小爱」启动请求是不是「导航手势条长按识屏」。
 *
 * HyperOS 把长按手势条转换成 ACTION_ASSIST + 若干 extra 交给超级小爱的
 * VoiceService。只有同时命中「识屏功能 + 导航长按触发 + 导航来源」才算，
 * 避免把普通助理请求也劫持掉。
 *
 * 判定逻辑是纯字符串比较，便于单元测试。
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

package io.github.mangi.etagesture;

import android.content.Intent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 判断一个 Intent 是不是「双击手势条 → 唤醒语音助手」请求。
 *
 * 实机抓到的桌面请求（NavDoubleClick = 语音助手）：
 *
 *   action = android.intent.action.ASSIST
 *   component = com.miui.voiceassist/com.xiaomi.voiceassistant.VoiceService
 *   voice_assist_function_key = wake_up_voice_assist
 *   triggerType = NavDoubleClick
 *   voice_assist_start_from_key = double_click_full_screen_gesture_line
 *
 * 命中后模块会取消原启动并改为唤醒 Eta。
 */
final class EtaDoubleTapRequest {
    static final String FUNCTION_WAKE_VOICE_ASSIST = "wake_up_voice_assist";
    static final String TRIGGER_NAV_DOUBLE_CLICK = "NavDoubleClick";

    private static final Set<String> SOURCES = new HashSet<>(Arrays.asList(
            "double_click_full_screen_gesture_line",
            "double_click_home_key",
            "two_gesture_double_click"));

    private EtaDoubleTapRequest() {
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
                && FUNCTION_WAKE_VOICE_ASSIST.equals(functionKey)
                && TRIGGER_NAV_DOUBLE_CLICK.equals(triggerType)
                && SOURCES.contains(startFrom);
    }
}

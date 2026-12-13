package io.github.mangi.etagesture;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EtaDoubleTapRequestTest {
    private static final String ACTION_ASSIST = "android.intent.action.ASSIST";

    @Test
    public void matchesNavigationDoubleClick() {
        assertTrue(EtaDoubleTapRequest.matches(
                ACTION_ASSIST, "wake_up_voice_assist", "NavDoubleClick",
                "double_click_full_screen_gesture_line"));
        assertTrue(EtaDoubleTapRequest.matches(
                ACTION_ASSIST, "wake_up_voice_assist", "NavDoubleClick",
                "double_click_home_key"));
    }

    @Test
    public void rejectsScreenRecognitionRequest() {
        assertFalse(EtaDoubleTapRequest.matches(
                ACTION_ASSIST, "start_screen_recognition", "NavLongPress",
                "long_press_fullscreen_gesture_line"));
    }

    @Test
    public void rejectsWrongTrigger() {
        assertFalse(EtaDoubleTapRequest.matches(
                ACTION_ASSIST, "wake_up_voice_assist", "NavLongPress",
                "double_click_full_screen_gesture_line"));
    }

    @Test
    public void rejectsUnknownSource() {
        assertFalse(EtaDoubleTapRequest.matches(
                ACTION_ASSIST, "wake_up_voice_assist", "NavDoubleClick",
                "some_other_source"));
    }

    @Test
    public void rejectsWrongAction() {
        assertFalse(EtaDoubleTapRequest.matches(
                "android.intent.action.VOICE_COMMAND", "wake_up_voice_assist",
                "NavDoubleClick", "double_click_full_screen_gesture_line"));
    }

    @Test
    public void rejectsMissingExtras() {
        assertFalse(EtaDoubleTapRequest.matches(null, null, null, null));
    }
}

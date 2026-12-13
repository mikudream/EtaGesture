package io.github.mangi.etagesture;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ScreenSearchRequestTest {
    private static final String ACTION_ASSIST = "android.intent.action.ASSIST";

    @Test
    public void matchesNavigationLongPressRecognition() {
        assertTrue(ScreenSearchRequest.matches(
                ACTION_ASSIST, "start_screen_recognition", "NavLongPress",
                "long_press_fullscreen_gesture_line"));
        assertTrue(ScreenSearchRequest.matches(
                ACTION_ASSIST, "start_screen_recognition", "NavLongPress",
                "long_press_home_key"));
        assertTrue(ScreenSearchRequest.matches(
                ACTION_ASSIST, "start_screen_recognition", "NavLongPress",
                "two_gesture_long_press"));
    }

    @Test
    public void rejectsWrongAction() {
        assertFalse(ScreenSearchRequest.matches(
                "android.intent.action.VOICE_COMMAND", "start_screen_recognition",
                "NavLongPress", "long_press_fullscreen_gesture_line"));
    }

    @Test
    public void rejectsNonRecognitionFunction() {
        assertFalse(ScreenSearchRequest.matches(
                ACTION_ASSIST, "start_voice_assistant", "NavLongPress",
                "long_press_fullscreen_gesture_line"));
    }

    @Test
    public void rejectsNonNavigationTrigger() {
        assertFalse(ScreenSearchRequest.matches(
                ACTION_ASSIST, "start_screen_recognition", "PowerKeyLongPress",
                "long_press_fullscreen_gesture_line"));
    }

    @Test
    public void rejectsUnknownSource() {
        assertFalse(ScreenSearchRequest.matches(
                ACTION_ASSIST, "start_screen_recognition", "NavLongPress",
                "some_other_source"));
    }

    @Test
    public void rejectsMissingExtras() {
        assertFalse(ScreenSearchRequest.matches(null, null, null, null));
    }
}

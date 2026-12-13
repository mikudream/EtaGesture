package io.github.mangi.etagesture;

import android.content.Context;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

import io.github.libxposed.api.XposedModule;

/** 手势触发后的轻触反馈（系统默认马达 CLICK）。 */
final class Feedback {
    private Feedback() {
    }

    static void click(Context context, XposedModule module) {
        if (context == null || !Prefs.getBoolean(Constants.KEY_VIBRATE, true)) {
            return;
        }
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
            Logs.warn(module, "震动反馈失败", t);
        }
    }
}

package io.github.mangi.etagesture;

import android.os.SystemClock;

/**
 * 唤醒冷却闸门：双击（输入观察/请求拦截两条路径）与长按共享，
 * 保证同一次手势只会唤醒一次。
 */
final class TriggerGate {
    private static final long COOLDOWN_MS = 500L;

    private static long lastUptime;

    private TriggerGate() {
    }

    static synchronized boolean tryAcquire() {
        long now = SystemClock.uptimeMillis();
        if (now - lastUptime < COOLDOWN_MS) {
            return false;
        }
        lastUptime = now;
        return true;
    }
}

package io.github.mangi.etagesture;

import java.util.Arrays;

/**
 * 单路输入事件的乱序与重复过滤。
 *
 * system_server 的多个手势监视器会把同一次触摸各投递一份，副本之间还可能乱序到达，
 * 因此每一路接收通道都需要独立过滤：
 * - 事件时间早于已见过的最大时间（水位线）时，视为滞后副本丢弃；
 * - 同一毫秒内动作与坐标完全一致的事件视为重复副本；
 * - 用一个小环记录最近事件，避免只比对相邻事件时漏掉乱序副本。
 *
 * 纯数值实现，不依赖 MotionEvent，便于单元测试。
 */
final class EventDeduplicator {
    private static final int CAPACITY = 12;

    private final long[] times = new long[CAPACITY];
    private final int[] actions = new int[CAPACITY];
    private final int[] xBits = new int[CAPACITY];
    private final int[] yBits = new int[CAPACITY];

    private int index;
    private int count;
    private long watermark = Long.MIN_VALUE;

    EventDeduplicator() {
        Arrays.fill(times, Long.MIN_VALUE);
    }

    /** 返回 true 表示这次事件是滞后或重复的副本，应当忽略。 */
    boolean isDuplicate(long eventTime, int action, float x, float y) {
        if (eventTime < watermark) {
            return true;
        }
        int xb = Float.floatToRawIntBits(x);
        int yb = Float.floatToRawIntBits(y);
        for (int i = 0; i < count; i++) {
            if (times[i] == eventTime && actions[i] == action
                    && xBits[i] == xb && yBits[i] == yb) {
                return true;
            }
        }
        times[index] = eventTime;
        actions[index] = action;
        xBits[index] = xb;
        yBits[index] = yb;
        index = (index + 1) % CAPACITY;
        if (count < CAPACITY) {
            count++;
        }
        watermark = eventTime;
        return false;
    }

    /** 清空历史；用于视图/通道重建后重新开始判定。 */
    void reset() {
        Arrays.fill(times, Long.MIN_VALUE);
        index = 0;
        count = 0;
        watermark = Long.MIN_VALUE;
    }
}

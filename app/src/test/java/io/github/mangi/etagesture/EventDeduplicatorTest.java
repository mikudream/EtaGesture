package io.github.mangi.etagesture;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EventDeduplicatorTest {
    @Test
    public void identicalEventIsRejected() {
        EventDeduplicator dedup = new EventDeduplicator();
        assertFalse(dedup.isDuplicate(1000L, 0, 600f, 2540f));
        assertTrue(dedup.isDuplicate(1000L, 0, 600f, 2540f));
    }

    @Test
    public void sameTimeDifferentActionOrPositionIsAccepted() {
        EventDeduplicator dedup = new EventDeduplicator();
        assertFalse(dedup.isDuplicate(1000L, 0, 600f, 2540f));
        assertFalse(dedup.isDuplicate(1000L, 1, 600f, 2540f));
        assertFalse(dedup.isDuplicate(1000L, 0, 601f, 2540f));
    }

    @Test
    public void outOfOrderCopyIsRejected() {
        EventDeduplicator dedup = new EventDeduplicator();
        assertFalse(dedup.isDuplicate(1000L, 0, 600f, 2540f));
        assertFalse(dedup.isDuplicate(1010L, 2, 600f, 2540f));
        // 乱序到达的旧事件（水位线之下）直接丢弃。
        assertTrue(dedup.isDuplicate(1005L, 2, 600f, 2540f));
    }

    @Test
    public void recentRingCatchesCopiesThatAreNotAdjacent() {
        EventDeduplicator dedup = new EventDeduplicator();
        assertFalse(dedup.isDuplicate(1000L, 0, 600f, 2540f));
        for (int i = 1; i <= 5; i++) {
            assertFalse(dedup.isDuplicate(1000L + i, 2, 600f + i, 2540f));
        }
        // 第一份副本隔了几个事件才到，仍在环内。
        assertTrue(dedup.isDuplicate(1000L, 0, 600f, 2540f));
    }

    @Test
    public void ringEvictsOldestEntries() {
        EventDeduplicator dedup = new EventDeduplicator();
        // 同一毫秒内的多份副本（不同坐标）填满环。
        for (int i = 0; i < 12; i++) {
            assertFalse(dedup.isDuplicate(2000L, 2, 600f + i, 2540f));
        }
        assertTrue(dedup.isDuplicate(2000L, 2, 600f, 2540f));
        // 再填 12 份，最早那批被淘汰。
        for (int i = 0; i < 12; i++) {
            assertFalse(dedup.isDuplicate(2000L, 2, 900f + i, 2540f));
        }
        assertFalse(dedup.isDuplicate(2000L, 2, 600f, 2540f));
    }

    @Test
    public void resetClearsWatermark() {
        EventDeduplicator dedup = new EventDeduplicator();
        assertFalse(dedup.isDuplicate(5000L, 0, 600f, 2540f));
        dedup.reset();
        assertFalse(dedup.isDuplicate(1000L, 0, 600f, 2540f));
    }
}

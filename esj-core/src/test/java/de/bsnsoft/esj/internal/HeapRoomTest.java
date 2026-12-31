package de.bsnsoft.esj.internal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.bsnsoft.esj.EsjLimitException;
import org.junit.jupiter.api.Test;

/** The look at the heap before a step a run can do without. */
class HeapRoomTest {

    private static final long MEBIBYTE = 1L << 20;

    private long free;
    private long garbage;
    private int collected;

    private final HeapRoom room = new HeapRoom("this step", () -> free, () -> {
        collected++;
        free += garbage;
        garbage = 0;
    });

    @Test
    void whereThereIsRoomNobodyCollects() {
        free = 100 * MEBIBYTE;
        room.require(50 * MEBIBYTE);
        assertEquals(0, collected);
    }

    @Test
    void whatNobodyRefersToIsCollectedFirst() {
        free = 10 * MEBIBYTE;
        garbage = 90 * MEBIBYTE;
        room.require(50 * MEBIBYTE);
        assertEquals(1, collected);
    }

    @Test
    void whatIsNotThereIsRefused() {
        free = 60 * MEBIBYTE;
        EsjLimitException refused = assertThrows(EsjLimitException.class,
                () -> room.require(50 * MEBIBYTE),
                "some of the heap stays free for what the run has still to do");
        assertEquals("this step takes more memory than this run has left",
                refused.getMessage());
    }

    /** It stops the whole application, so a step has it run once. */
    @Test
    void theCollectorIsAskedOnce() {
        for (int i = 0; i < 100; i++) {
            assertThrows(EsjLimitException.class, () -> room.require(MEBIBYTE));
        }
        assertEquals(1, collected);
    }

    @Test
    void aLittleFitsIntoTheHeapOfThisBuild() {
        assertDoesNotThrow(() -> new HeapRoom("this step").require(0));
    }
}

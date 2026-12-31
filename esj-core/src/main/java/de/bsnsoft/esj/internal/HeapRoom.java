package de.bsnsoft.esj.internal;

import de.bsnsoft.esj.EsjLimitException;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Looks for room on the heap before a step that a run can do without.
 *
 * <p>A process that runs out of memory ends, and what it had found out until then ends with
 * it. For what a run is about that is the last line of defence. A step beside it, such as
 * the comparison of the pages with the invoice, must not come to that: it says what it is
 * about to build, and where there is no room for it, it stops and the run goes on.
 *
 * <p>What nobody refers to any more still counts as taken, so where room seems to be short
 * the collector is asked to run first. It is asked a bounded number of times, because each
 * time stops everything else the process does.
 */
public final class HeapRoom {

    /**
     * What stays free in any case, for the step itself and for what the run has still to do:
     * the comparison of the pages takes up to 20 MiB beside the objects of the file.
     */
    private static final long RESERVE = 24L << 20;

    /** How often the collector is asked to run for one step. */
    private static final int MOST_COLLECTIONS = 10;

    private final String step;
    private final LongSupplier free;
    private final Runnable collector;
    private int collections;

    /**
     * Creates a watch over the heap of this process.
     *
     * @param step what is about to be done, as the subject of a sentence in the singular
     */
    public HeapRoom(String step) {
        this(step, HeapRoom::free, System::gc);
    }

    /**
     * Creates a watch over memory somebody else measures.
     *
     * @param step      what is about to be done, as the subject of a sentence in the singular
     * @param free      how many bytes are free
     * @param collector what frees those nobody refers to any more
     */
    public HeapRoom(String step, LongSupplier free, Runnable collector) {
        this.step = Objects.requireNonNull(step, "step");
        this.free = Objects.requireNonNull(free, "free");
        this.collector = Objects.requireNonNull(collector, "collector");
    }

    /**
     * Makes sure that there is room.
     *
     * @param bytes how many bytes are about to be taken, at most
     * @throws EsjLimitException if there are not that many
     */
    public void require(long bytes) {
        long need = RESERVE + bytes;
        if (free.getAsLong() >= need) {
            return;
        }
        if (collections < MOST_COLLECTIONS) {
            collections++;
            collector.run();
            if (free.getAsLong() >= need) {
                return;
            }
        }
        throw new EsjLimitException(step + " takes more memory than this run has left");
    }

    private static long free() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory());
    }
}

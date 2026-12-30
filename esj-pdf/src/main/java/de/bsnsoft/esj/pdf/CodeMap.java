package de.bsnsoft.esj.pdf;

import java.util.Arrays;

/**
 * Ranges of character codes and the number each of them leads to.
 *
 * <p>A font of a PDF writes its tables as ranges: codes to widths, codes to characters,
 * codes to character identifiers. A range is kept as the range it is and never spread
 * over the codes it covers, because one line of a file can cover all sixty-five thousand
 * of them and a file has room for a hundred thousand lines.
 */
final class CodeMap {

    /** How many ranges a lookup steps back over before it gives up. */
    private static final int OVERLAP = 16;

    /** The bits that hold the position of an entry in a sort key. */
    private static final int INDEX_BITS = 20;

    /** The most entries one map holds, which is what the sort key has room for. */
    static final int MAX_ENTRIES = 1 << INDEX_BITS;

    private int[] low = new int[16];
    private int[] high = new int[16];
    private int[] value = new int[16];
    private int size;
    private boolean sorted = true;

    /** Adds a range; both ends are unsigned and belong to it. */
    void add(int from, int to, int leadsTo) {
        if (Integer.compareUnsigned(to, from) < 0 || size >= MAX_ENTRIES) {
            return;
        }
        if (size == low.length) {
            int grown = Math.min(MAX_ENTRIES, size * 2);
            low = Arrays.copyOf(low, grown);
            high = Arrays.copyOf(high, grown);
            value = Arrays.copyOf(value, grown);
        }
        if (size > 0 && Integer.compareUnsigned(low[size - 1], from) > 0) {
            sorted = false;
        }
        low[size] = from;
        high[size] = to;
        value[size] = leadsTo;
        size++;
    }

    int size() {
        return size;
    }

    /** Returns the position of the range that holds a code, or {@code -1}. */
    int find(int code) {
        sort();
        int from = 0;
        int to = size;
        while (from < to) {
            int middle = (from + to) >>> 1;
            if (Integer.compareUnsigned(low[middle], code) <= 0) {
                from = middle + 1;
            } else {
                to = middle;
            }
        }
        for (int i = from - 1, steps = 0; i >= 0 && steps < OVERLAP; i--, steps++) {
            if (Integer.compareUnsigned(high[i], code) >= 0) {
                return i;
            }
        }
        return -1;
    }

    /** Returns the first code of a range. */
    int low(int position) {
        return low[position];
    }

    /** Returns what a range leads to. */
    int value(int position) {
        return value[position];
    }

    /** Brings the ranges into the order of their first codes, the later one of two last. */
    private void sort() {
        if (sorted) {
            return;
        }
        long[] keys = new long[size];
        for (int i = 0; i < size; i++) {
            keys[i] = Integer.toUnsignedLong(low[i]) << INDEX_BITS | i;
        }
        Arrays.sort(keys);
        int[] newLow = new int[size];
        int[] newHigh = new int[size];
        int[] newValue = new int[size];
        for (int i = 0; i < size; i++) {
            int from = (int) (keys[i] & MAX_ENTRIES - 1);
            newLow[i] = low[from];
            newHigh[i] = high[from];
            newValue[i] = value[from];
        }
        low = newLow;
        high = newHigh;
        value = newValue;
        sorted = true;
    }
}

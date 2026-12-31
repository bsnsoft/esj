package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.internal.HeapRoom;
import java.util.Locale;

/**
 * What one page check may still spend: operators, glyphs, decoded content, time and room on
 * the heap.
 *
 * <p>A page is a program, and whoever wrote the file wrote it. Every loop of the page
 * reader and of the comparison spends something here at every turn, so that the one place
 * that can stop them is the one place that has to be right. The numbers of the budget are
 * reached at the same point of the same file on every machine; the clock behind them is
 * for a machine that is slower than anybody expected.
 */
final class PageBudget {

    /** How many steps pass between two looks at the clock. */
    private static final int STEPS_PER_LOOK = 1024;

    /** How long the comparison of what was read may go on after a bound was reached. */
    private static final long LAST_MOMENT = 400_000_000L;

    private final HeapRoom heap;
    private long deadline;
    private boolean last;
    private final long maxMillis;
    private final long maxOperators;
    private final long maxGlyphs;
    private final long maxContentBytes;
    private long operators;
    private long glyphs;
    private long unseen;
    private long contentBytes;
    private int steps;

    /**
     * Creates a budget.
     *
     * @param options what the check may spend
     * @param heap    what looks for room on the heap
     */
    PageBudget(PageCheckOptions options, HeapRoom heap) {
        this.heap = heap;
        this.deadline = System.nanoTime() + options.maxDuration().toNanos();
        this.maxMillis = options.maxDuration().toMillis();
        this.maxOperators = options.maxOperators();
        this.maxGlyphs = options.maxGlyphs();
        this.maxContentBytes = options.maxContentBytes();
    }

    /** Counts one operator of a content stream. */
    void operator() {
        if (++operators > maxOperators) {
            throw new Reached("the pages carry more than " + number(maxOperators)
                    + " operators");
        }
        step();
    }

    /** Counts one glyph a person sees. */
    void glyph() {
        if (++glyphs > maxGlyphs) {
            throw tooManyGlyphs();
        }
    }

    /**
     * Counts one glyph nobody sees. These have a bound of their own, as high as the other,
     * and reaching it ends nothing: a page cannot hide what it shows behind what it does not.
     *
     * @return whether the glyph is within the bound
     */
    boolean unseen() {
        return ++unseen <= maxGlyphs;
    }

    /**
     * Counts what one glyph or one entry of a font says beyond its first character. A map
     * of a font may lead from one code to several, so the glyphs alone are no measure of
     * the text.
     *
     * @param characters how many characters it says, the first included
     */
    void characters(int characters) {
        if (characters > 1) {
            glyphs += characters - 1;
            if (glyphs > maxGlyphs && !last) {
                throw tooManyGlyphs();
            }
        }
    }

    private Reached tooManyGlyphs() {
        return new Reached("the pages carry more than " + number(maxGlyphs)
                + " characters");
    }

    /** Counts decoded bytes of a content stream or of a map of a font. */
    void content(long bytes) {
        contentBytes += bytes;
        if (contentBytes > maxContentBytes) {
            throw new Reached("the pages decode to more than " + number(maxContentBytes)
                    + " bytes");
        }
        look();
    }

    /** Returns how many bytes of content may still be decoded. */
    long contentLeft() {
        return Math.max(0, maxContentBytes - contentBytes);
    }

    /** Counts one turn of a loop that spends nothing but time. */
    void step() {
        if (++steps >= STEPS_PER_LOOK) {
            steps = 0;
            look();
        }
    }

    /**
     * Makes sure that there is room on the heap.
     *
     * @param bytes how many bytes are about to be taken, at most
     * @throws EsjLimitException if there is none
     */
    void room(long bytes) {
        heap.require(bytes);
    }

    /** Tells whether there was no room once, which ends the whole check. */
    boolean outOfRoom() {
        return heap.refused();
    }

    /**
     * Allows a moment for comparing what was read, whatever bound was reached: a clock that
     * has run out and an interrupt end the reading, and not what it had come to.
     */
    void lastMoment() {
        last = true;
        deadline = System.nanoTime() + LAST_MOMENT;
    }

    /** Looks at the clock, and at whether anybody still waits for the answer. */
    void look() {
        if (!last && Thread.currentThread().isInterrupted()) {
            throw new Reached("the check was interrupted before it was done");
        }
        if (System.nanoTime() - deadline > 0) {
            throw new Reached("the check took longer than " + number(maxMillis)
                    + " milliseconds");
        }
    }

    private static String number(long value) {
        return String.format(Locale.ROOT, "%d", value);
    }

    /** The signal that a bound of the whole check was reached; the message names it. */
    static final class Reached extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Reached(String message) {
            super(message, null, false, false);
        }
    }
}

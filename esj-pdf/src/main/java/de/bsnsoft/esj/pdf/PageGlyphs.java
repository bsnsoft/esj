package de.bsnsoft.esj.pdf;

import java.util.Arrays;

/**
 * The glyphs of one page, in the order the page draws them, each with its place in the user
 * space of the page.
 *
 * <p>They are held in arrays rather than in objects, because a page may carry a hundred
 * thousand of them and one page at a time is all this reader ever holds.
 */
final class PageGlyphs {

    /**
     * The most glyphs of one page a person sees, and the most nobody sees. A page of small
     * print holds ten thousand; what is beyond the first bound is not read, and the check
     * says so.
     */
    static final int MAX = 100_000;

    /** How far a letter rises above its line and falls below it, in the size of the text. */
    static final float RISE = 0.76f;
    private static final float FALL = 0.22f;

    private GlyphText[] texts = new GlyphText[512];
    /** Six numbers a glyph: where it begins, how far it goes on, and its size upwards. */
    private float[] places = new float[512 * PLACE];
    private float[] narrow = new float[512];
    private float[] spacing = new float[512];
    private boolean[] visible = new boolean[512];
    private int size;
    private int unseen;
    private final PageBudget budget;

    private static final int PLACE = 6;

    /** What the arrays take for one glyph, in bytes. */
    private static final long GLYPH_BYTES = 48;

    /**
     * Creates an empty page.
     *
     * @param budget the budget of the check
     */
    PageGlyphs(PageBudget budget) {
        this.budget = budget;
    }

    /** Forgets the glyphs of the page before. */
    void clear() {
        size = 0;
        unseen = 0;
    }

    /**
     * Adds a glyph.
     *
     * @param text      what it says
     * @param x         where it begins on its line
     * @param y         where its line is
     * @param acrossX   how far it moves the pen, in the direction of the line
     * @param acrossY   the other half of that
     * @param upX       its size, in the direction its letters stand
     * @param upY       the other half of that
     * @param narrowGap the widest gap behind it that is a space, in its size
     * @param apart     how far the letters are set apart, in the units of the page
     * @param seen      whether a person sees it
     * @return whether there was room
     */
    boolean add(GlyphText text, double x, double y, double acrossX, double acrossY, double upX,
                double upY, float narrowGap, double apart, boolean seen) {
        if ((seen ? size - unseen : unseen) == MAX) {
            return false;
        }
        if (size == texts.length) {
            int grown = Math.min(2 * MAX, size * 2);
            budget.room(grown * GLYPH_BYTES);
            texts = Arrays.copyOf(texts, grown);
            places = Arrays.copyOf(places, grown * PLACE);
            narrow = Arrays.copyOf(narrow, grown);
            spacing = Arrays.copyOf(spacing, grown);
            visible = Arrays.copyOf(visible, grown);
        }
        texts[size] = text;
        int at = size * PLACE;
        places[at] = (float) x;
        places[at + 1] = (float) y;
        places[at + 2] = (float) acrossX;
        places[at + 3] = (float) acrossY;
        places[at + 4] = (float) upX;
        places[at + 5] = (float) upY;
        narrow[size] = narrowGap;
        spacing[size] = (float) apart;
        visible[size] = seen;
        unseen += seen ? 0 : 1;
        size++;
        return true;
    }

    int size() {
        return size;
    }

    GlyphText text(int glyph) {
        return texts[glyph];
    }

    boolean visible(int glyph) {
        return visible[glyph];
    }

    float x(int glyph) {
        return places[glyph * PLACE];
    }

    float y(int glyph) {
        return places[glyph * PLACE + 1];
    }

    float acrossX(int glyph) {
        return places[glyph * PLACE + 2];
    }

    float acrossY(int glyph) {
        return places[glyph * PLACE + 3];
    }

    float narrow(int glyph) {
        return narrow[glyph];
    }

    /** Returns how far a glyph and the next are set apart where all letters are. */
    float spacing(int glyph) {
        return spacing[glyph];
    }

    /** Returns the size of the text a glyph is set in. */
    float size(int glyph) {
        return (float) Math.hypot(places[glyph * PLACE + 4], places[glyph * PLACE + 5]);
    }

    /** Extends a box, given as its four sides, by the box of one glyph. */
    void extend(double[] box, int glyph) {
        int at = glyph * PLACE;
        for (int end = 0; end < 2; end++) {
            double x = places[at] + end * places[at + 2];
            double y = places[at + 1] + end * places[at + 3];
            for (int side = 0; side < 2; side++) {
                double height = side == 0 ? RISE : -FALL;
                double cornerX = x + height * places[at + 4];
                double cornerY = y + height * places[at + 5];
                box[0] = Math.min(box[0], cornerX);
                box[1] = Math.min(box[1], cornerY);
                box[2] = Math.max(box[2], cornerX);
                box[3] = Math.max(box[3], cornerY);
            }
        }
    }
}

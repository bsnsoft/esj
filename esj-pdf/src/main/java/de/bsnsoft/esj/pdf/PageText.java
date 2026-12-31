package de.bsnsoft.esj.pdf;

import java.util.Arrays;

/**
 * The characters of a page as one row, with what lies between each and the one before it.
 *
 * <p>There are two rows of the same glyphs. One is in the order the page draws them, which
 * is how a program wrote the text and keeps a cell of a table together. The other is in the
 * order a person reads, line by line, which puts together what a program drew in pieces.
 * Neither is right for every file, and a value found in either is on the page.
 *
 * <p>Spaces are no characters here. A space, whether the file writes one or leaves a gap, is
 * the distance to the next character, in four steps: none, a space between words, a wider
 * gap as between two columns, and a break to another line or another place.
 */
final class PageText {

    /** The character follows on the one before. */
    static final byte NONE = 0;
    /** A space between two words. */
    static final byte NARROW = 1;
    /** A gap no space between two words is as wide as. */
    static final byte WIDE = 2;
    /** The character stands on another line, or somewhere else on this one. */
    static final byte BREAK = 3;

    /**
     * What is held for {@link #NONE} where the letters are set apart: there is a gap, and
     * all letters around it have the same.
     */
    private static final byte TRACKED = 4;

    /** What the arrays take for one character, in bytes. */
    private static final long CHARACTER_BYTES = 12;

    /**
     * The most characters of one row. A glyph may say more than one, so the row is bounded
     * apart from the glyphs of a page; what is beyond is not compared, and the check says
     * so.
     */
    private static final int MAX = 2 * PageGlyphs.MAX;

    /** From here on a gap is a space, in the size of the text. Kerning stays below. */
    private static final double SPACE = 0.15;

    /** How far two glyphs of one line may stand apart upwards, in the size of the text. */
    private static final double SAME_LINE = 0.3;

    /** How far a glyph may reach back over the one before it without being a new place. */
    private static final double BACK = 0.5;

    /** How the places of glyphs are counted for sorting: hundredths of a point. */
    private static final double STEPS = 100;

    /** The bits of a sort key that hold the number of the glyph. */
    private static final int GLYPH_BITS = 18;
    private static final int GLYPH_MASK = (1 << GLYPH_BITS) - 1;

    /** The bits of a sort key that hold a place, and the number that makes it positive. */
    private static final int PLACE_BITS = 36;
    private static final long PLACE_OFFSET = 1L << PLACE_BITS - 1;

    private int[] characters = new int[256];
    private int[] glyphs = new int[256];
    private byte[] gaps = new byte[256];
    private int length;
    private boolean cut;

    private PageText() {
    }

    /**
     * Returns the characters in the order the page draws them.
     *
     * @param page    the glyphs of the page
     * @param visible whether to take the glyphs a person sees, or the others
     * @param budget  the budget of the check
     */
    static PageText drawn(PageGlyphs page, boolean visible, PageBudget budget) {
        budget.room(page.size() * CHARACTER_BYTES);
        int[] order = new int[page.size()];
        int size = 0;
        for (int glyph = 0; glyph < order.length; glyph++) {
            if (page.visible(glyph) == visible) {
                order[size++] = glyph;
            }
        }
        PageText text = new PageText();
        text.append(page, order, size, false, visible, budget);
        return text;
    }

    /**
     * Returns the characters a person sees in the order of the lines, each from its
     * beginning to its end. Text that runs in another direction is a set of lines of its
     * own, so a page that is turned reads like one that is not.
     *
     * @param page   the glyphs of the page
     * @param budget the budget of the check
     */
    static PageText read(PageGlyphs page, PageBudget budget) {
        int size = 0;
        budget.room(page.size() * CHARACTER_BYTES);
        long[] keys = new long[page.size()];
        double[] cosines = new double[360];
        double[] sines = new double[360];
        for (int degrees = 0; degrees < 360; degrees++) {
            cosines[degrees] = Math.cos(Math.toRadians(degrees));
            sines[degrees] = Math.sin(Math.toRadians(degrees));
        }
        for (int glyph = 0; glyph < page.size(); glyph++) {
            if (page.visible(glyph)) {
                int degrees = direction(page, glyph);
                double up = page.y(glyph) * cosines[degrees] - page.x(glyph) * sines[degrees];
                keys[size++] = (long) degrees << PLACE_BITS + GLYPH_BITS
                        | place(-up) << GLYPH_BITS | glyph;
            }
        }
        budget.look();
        Arrays.sort(keys, 0, size);
        budget.look();
        int[] order = new int[size];
        for (int from = 0; from < size; ) {
            int first = (int) (keys[from] & GLYPH_MASK);
            int degrees = (int) (keys[from] >>> PLACE_BITS + GLYPH_BITS);
            double tall = page.size(first);
            long line = keys[from] >>> GLYPH_BITS;
            int to = from;
            while (to < size && keys[to] >>> PLACE_BITS + GLYPH_BITS == degrees) {
                int glyph = (int) (keys[to] & GLYPH_MASK);
                if ((keys[to] >>> GLYPH_BITS) - line
                        > Math.min(tall, page.size(glyph)) * SAME_LINE * STEPS) {
                    // Large print beside small: the lines of the small print stay apart.
                    break;
                }
                double along = page.x(glyph) * cosines[degrees]
                        + page.y(glyph) * sines[degrees];
                keys[to] = place(along) << GLYPH_BITS | glyph;
                to++;
            }
            Arrays.sort(keys, from, to);
            for (int i = from; i < to; i++) {
                budget.step();
                order[i] = (int) (keys[i] & GLYPH_MASK);
            }
            from = to;
        }
        PageText text = new PageText();
        text.append(page, order, size, true, true, budget);
        return text;
    }

    /** Returns the direction a glyph moves the pen in, in whole degrees. */
    private static int direction(PageGlyphs page, int glyph) {
        float x = page.acrossX(glyph);
        float y = page.acrossY(glyph);
        if (y == 0 && x >= 0) {
            return 0;
        }
        return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(y, x))), 360);
    }

    private static long place(double value) {
        long steps = Math.round(value * STEPS) + PLACE_OFFSET;
        return Math.max(0, Math.min((1L << PLACE_BITS) - 1, steps));
    }

    private void append(PageGlyphs page, int[] order, int size, boolean sorted,
                        boolean visible, PageBudget budget) {
        int before = -1;
        int spaces = 0;
        for (int i = 0; i < size; i++) {
            budget.step();
            int glyph = order[i];
            GlyphText text = page.text(glyph);
            if (text.isSpace()) {
                spaces++;
                continue;
            }
            if (sorted && before >= 0 && repeats(page, before, glyph)) {
                // Bold by drawing the same letter twice, a hair apart.
                continue;
            }
            byte gap = before < 0 ? BREAK : gap(page, before, glyph, spaces);
            boolean any = false;
            if (visible) {
                budget.characters(text.folded().length);
            }
            if (length + text.folded().length > MAX) {
                cut = true;
                return;
            }
            for (int character : text.folded()) {
                if (character == ' ') {
                    gap = gap == TRACKED ? NARROW : (byte) Math.max(gap, NARROW);
                } else {
                    add(character, glyph, gap, budget);
                    gap = NONE;
                    any = true;
                }
            }
            if (any) {
                before = glyph;
                spaces = 0;
            }
        }
    }

    private static boolean repeats(PageGlyphs page, int before, int glyph) {
        GlyphText one = page.text(before);
        GlyphText other = page.text(glyph);
        double apart = Math.hypot(page.x(glyph) - page.x(before),
                page.y(glyph) - page.y(before));
        double width = Math.hypot(page.acrossX(glyph), page.acrossY(glyph));
        return apart < width * 0.3 && one.certain() && Arrays.equals(one.folded(),
                other.folded());
    }

    /**
     * Returns what lies between two glyphs that follow one another in a row.
     *
     * @param spaces how many glyphs between them are spaces
     */
    private static byte gap(PageGlyphs page, int before, int glyph, int spaces) {
        double acrossX = page.acrossX(before);
        double acrossY = page.acrossY(before);
        double width = Math.hypot(acrossX, acrossY);
        double size = Math.min(page.size(before), page.size(glyph));
        if (!(width > 0) || !(size > 0)) {
            // A glyph without a width says nothing about its direction.
            acrossX = 1;
            acrossY = 0;
            width = 1;
            size = Math.max(size, 1);
        }
        double movedX = page.x(glyph) - page.x(before);
        double movedY = page.y(glyph) - page.y(before);
        double along = (movedX * acrossX + movedY * acrossY) / width;
        double aside = (movedY * acrossX - movedX * acrossY) / width;
        double gap = (along - Math.hypot(page.acrossX(before), page.acrossY(before))) / size;
        boolean apart = gap >= SPACE;
        if (gap > 0) {
            // Letters set apart one and all are no words; a space between them is wider.
            gap = Math.max(0, gap - (spaces + 1) * page.spacing(before) / size);
        }
        int turned = Math.floorMod(direction(page, before) - direction(page, glyph), 360);
        if (Math.abs(aside) > size * SAME_LINE || gap < -BACK || turned > 1 && turned < 359) {
            return BREAK;
        }
        if (gap < SPACE) {
            return spaces > 0 ? NARROW : apart ? TRACKED : NONE;
        }
        return gap <= page.narrow(before) ? NARROW : WIDE;
    }

    private void add(int character, int glyph, byte gap, PageBudget budget) {
        if (length == characters.length) {
            int grown = Math.min(MAX, length * 2);
            budget.room(grown * CHARACTER_BYTES);
            characters = Arrays.copyOf(characters, grown);
            glyphs = Arrays.copyOf(glyphs, grown);
            gaps = Arrays.copyOf(gaps, grown);
        }
        characters[length] = character;
        glyphs[length] = glyph;
        gaps[length] = gap;
        length++;
    }

    /**
     * How much of a text nobody can read, because the fonts do not say what they draw.
     *
     * @param longest how many characters the longest row of such words has
     * @param mixed   whether a word is readable in part, so that any number of the page may
     *                hold a digit nobody knows
     */
    record Unreadable(int longest, boolean mixed) {
    }

    /**
     * Measures what cannot be read. An icon or the dot of a list is a word of one character
     * between words that can be read, and no value hides in it; a font that says nothing
     * makes whole rows of words.
     */
    Unreadable unreadable(PageGlyphs page) {
        int longest = 0;
        int row = 0;
        boolean mixed = false;
        for (int from = 0; from < length; ) {
            boolean unknown = false;
            boolean known = false;
            int to = from;
            do {
                boolean certain = page.text(glyphs[to]).certain();
                unknown |= !certain;
                known |= certain && letterOrDigit(to);
                to++;
            } while (gap(to) == NONE);
            mixed |= unknown && known;
            row = unknown ? row + (to - from) : 0;
            longest = Math.max(longest, row);
            from = to;
        }
        return new Unreadable(longest, mixed);
    }

    /** Tells whether the row ends before the text of the page does. */
    boolean cut() {
        return cut;
    }

    /** Returns how many characters there are. */
    int length() {
        return length;
    }

    /** Returns a character, and {@code 0} before the first and behind the last. */
    int at(int position) {
        return position >= 0 && position < length ? characters[position] : 0;
    }

    /** Returns the glyph a character belongs to. */
    int glyph(int position) {
        return glyphs[position];
    }

    /** Returns what lies before a character, a break before the first and behind the last. */
    byte gap(int position) {
        return !(position > 0 && position < length) ? BREAK
                : gaps[position] == TRACKED ? NONE : gaps[position];
    }

    /** Tells whether the page leaves a gap before a character, also one all letters have. */
    boolean apart(int position) {
        return !(position > 0 && position < length) || gaps[position] != NONE;
    }

    /** Tells whether a character is one of the ten digits. */
    boolean digit(int position) {
        int c = at(position);
        return c >= '0' && c <= '9';
    }

    /** Tells whether a character is a letter or a digit. */
    boolean letterOrDigit(int position) {
        int c = at(position);
        return c < 0x80 ? c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z'
                : Character.isLetterOrDigit(c);
    }
}

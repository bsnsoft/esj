package de.bsnsoft.esj.pdf;

import java.text.Normalizer;
import java.util.Arrays;

/**
 * What one glyph of a page says: its text as the font maps it, and the same text folded
 * for a comparison.
 *
 * <p>Folding makes equal what a reader of the page takes for the same: full-width and
 * other digits become the ten of ASCII, a ligature the letters it stands for, every dash a
 * hyphen, every apostrophe the straight one, every space the plain one. What is invisible
 * — zero-width characters, a combining accent on its own — goes. A superscript digit keeps
 * its place above the line: the mark of a footnote behind an amount is no digit of it.
 *
 * @param printed the text as the font maps it
 * @param folded  the code points a comparison sees
 * @param certain whether the font says what the glyph is; a code read as the character of
 *                the same number, because nothing says anything about it, is not certain
 */
record GlyphText(String printed, int[] folded, boolean certain) {

    /** The code point of a glyph nothing is known about. */
    static final int UNKNOWN = 0xFFFD;

    /**
     * The soft hyphen, which a font may use for the hyphen it draws. A comparison takes it
     * for a hyphen where one is expected and for nothing everywhere else.
     */
    static final int SOFT_HYPHEN = 0xAD;

    /**
     * The most characters one glyph says, folded. A ligature is three; what is longer is
     * no text of a glyph, and since nobody knows what it draws, it is text that cannot be
     * read and not the beginning of one that can.
     */
    static final int LONGEST = 8;

    /** The first code point of the block symbol fonts put their codes into. */
    private static final int SYMBOL_BASE = 0xF000;

    /** The old-style zero of the Adobe glyph list, with the other nine behind it. */
    private static final int OLD_STYLE_ZERO = 0xF730;

    /** A glyph without a character. */
    static final GlyphText NONE = new GlyphText("\uFFFD", new int[] {UNKNOWN}, false);

    /** A glyph the font maps to nothing, such as the second half of a ligature. */
    private static final GlyphText EMPTY = new GlyphText("", new int[0], true);

    private static final GlyphText[] ASCII = ascii();

    /**
     * Returns the text of a glyph.
     *
     * @param text    what the font maps it to, or {@code null}
     * @param certain whether the font says so
     * @return the text, {@link #NONE} where the mapping leads to no character or to more
     *         than one glyph says
     */
    static GlyphText of(String text, boolean certain) {
        if (text == null) {
            return NONE;
        }
        if (text.isEmpty()) {
            return EMPTY;
        }
        if (certain && text.length() == 1 && text.charAt(0) < ASCII.length) {
            return ASCII[text.charAt(0)];
        }
        return folded(text, certain, LONGEST);
    }

    /** Folds a text of any length, as long as it does not come to more than a bound. */
    private static GlyphText folded(String text, boolean certain, int most) {
        boolean known = certain;
        int[] folded = new int[Math.min(text.length(), most) + 32];
        int size = 0;
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (c >= OLD_STYLE_ZERO && c < OLD_STYLE_ZERO + 10) {
                c = '0' + (c - OLD_STYLE_ZERO);
            } else if (c >= SYMBOL_BASE + 0x20 && c < SYMBOL_BASE + 0x7F) {
                // A symbol font read as text: the character is the code, and nothing says
                // that the font draws the letter of that code.
                c -= SYMBOL_BASE;
                known = false;
            } else if (isNoCharacter(c)) {
                return NONE;
            }
            if (size + 32 > folded.length) {
                folded = Arrays.copyOf(folded, folded.length * 2 + 32);
            }
            size = fold(c, folded, size);
            if (size > most) {
                return NONE;
            }
        }
        return new GlyphText(text, Arrays.copyOf(folded, size), known);
    }

    /** Returns the folded code points of a text without its spaces. */
    static int[] compact(String text) {
        int[] folded = text.isEmpty() ? new int[0]
                : folded(text, true, Integer.MAX_VALUE).folded();
        int size = 0;
        int[] compact = new int[folded.length];
        for (int c : folded) {
            if (c != ' ' && c != SOFT_HYPHEN) {
                compact[size++] = c;
            }
        }
        return Arrays.copyOf(compact, size);
    }

    /** Tells whether the glyph is a space and nothing else. */
    boolean isSpace() {
        return folded.length == 1 && folded[0] == ' ';
    }

    private static boolean isNoCharacter(int c) {
        return c == UNKNOWN || c < 0x20 && c != '\t' && c != '\n' && c != '\r'
                || switch (Character.getType(c)) {
                    case Character.PRIVATE_USE, Character.UNASSIGNED, Character.SURROGATE -> true;
                    default -> false;
                };
    }

    private static int fold(int c, int[] into, int at) {
        int size = at;
        int simple = simple(c);
        if (simple >= 0) {
            into[size++] = simple;
            return size;
        }
        if (simple == DROPPED) {
            return size;
        }
        String text = Normalizer.normalize(Character.toString(c), Normalizer.Form.NFKC);
        for (int i = 0; i < text.length() && size < into.length; ) {
            int part = text.codePointAt(i);
            i += Character.charCount(part);
            int folded = simple(part);
            if (folded != DROPPED) {
                into[size++] = folded >= 0 ? folded : part;
            }
        }
        return size;
    }

    /** The answer of {@link #simple(int)} for a character a comparison does not see. */
    private static final int DROPPED = -2;

    /**
     * Returns what a character folds to where one other character says it, {@link #DROPPED}
     * where it goes, and {@code -1} where the normalization has to say.
     */
    private static int simple(int c) {
        if (c < 0x80) {
            return c < 0x20 ? ' ' : c;
        }
        switch (c) {
            case 0x2018, 0x2019, 0x201B, 0x02BC, 0x2032, 0xB4 -> {
                return '\'';
            }
            case 0x2212 -> {
                return '-';
            }
            case SOFT_HYPHEN -> {
                return SOFT_HYPHEN;
            }
            case 0xA8, 0xAF, 0xB8 -> {
                // An accent a typesetter draws beside its letter.
                return DROPPED;
            }
            case 0xB9, 0xB2, 0xB3 -> {
                return c;
            }
            default -> {
                if (c >= 0x2070 && c <= 0x209C) {
                    return c;
                }
            }
        }
        switch (Character.getType(c)) {
            case Character.DASH_PUNCTUATION -> {
                return '-';
            }
            case Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR,
                    Character.PARAGRAPH_SEPARATOR -> {
                return ' ';
            }
            case Character.FORMAT, Character.CONTROL, Character.NON_SPACING_MARK,
                    Character.ENCLOSING_MARK -> {
                return DROPPED;
            }
            case Character.DECIMAL_DIGIT_NUMBER -> {
                return '0' + Character.digit(c, 10);
            }
            default -> {
                return -1;
            }
        }
    }

    private static GlyphText[] ascii() {
        GlyphText[] all = new GlyphText[0x7F];
        for (int c = 0; c < all.length; c++) {
            boolean space = c == '\t' || c == '\n' || c == '\r' || c == ' ';
            all[c] = c < 0x20 && !space ? NONE
                    : new GlyphText(String.valueOf((char) c),
                            new int[] {space ? ' ' : c}, true);
        }
        return all;
    }
}

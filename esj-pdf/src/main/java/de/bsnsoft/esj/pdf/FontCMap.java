package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.pdf.ContentLexer.Token;
import java.util.Arrays;

/**
 * A CMap a font carries: how long its codes are, and what a code leads to — characters in
 * the {@code /ToUnicode} map, a character identifier in the {@code /Encoding} of a
 * composite font (PDF 32000-1, 9.7.5 and 9.10.3).
 *
 * <p>The library reads these maps too, and writes down every code of every range. Here a
 * range stays a range, see {@link CodeMap}, and the number of ranges is bounded.
 */
final class FontCMap {

    /** The most ranges of code lengths one map states; a real one states one or two. */
    private static final int MAX_CODE_SPACES = 32;

    /**
     * The longest text one code leads to, as the map writes it: room for a ligature whose
     * letters carry their accents apart. What is longer is kept as one character that says
     * nothing, see {@link GlyphText#LONGEST}.
     */
    private static final int MAX_TEXT = 16;

    /** The bits that hold the length of a text beside its position in the pool. */
    private static final int LENGTH_BITS = 8;

    private final CodeMap texts = new CodeMap();
    private final CodeMap identifiers = new CodeMap();
    private final int[] spaceLength = new int[MAX_CODE_SPACES];
    private final int[] spaceLow = new int[MAX_CODE_SPACES];
    private final int[] spaceHigh = new int[MAX_CODE_SPACES];
    private int spaces;
    private char[] pool = new char[256];
    private int pooled;

    private FontCMap() {
    }

    /**
     * Reads a map.
     *
     * @param data       the decoded stream
     * @param maxEntries how many ranges the map may state
     * @param budget     the budget of the check
     * @return the map
     */
    static FontCMap parse(byte[] data, int maxEntries, PageBudget budget) {
        FontCMap map = new FontCMap();
        ContentLexer.Bytes strings = new ContentLexer.Bytes();
        ContentLexer lexer = new ContentLexer(data, strings, budget);
        for (Token token = lexer.next(); token != Token.END; token = lexer.next()) {
            budget.step();
            strings.clear();
            if (token != Token.WORD) {
                continue;
            }
            if (lexer.isWord("begincodespacerange")) {
                map.codeSpaces(lexer, strings);
            } else if (lexer.isWord("beginbfchar")) {
                map.entries(lexer, strings, false, true, maxEntries, budget);
            } else if (lexer.isWord("beginbfrange")) {
                map.entries(lexer, strings, true, true, maxEntries, budget);
            } else if (lexer.isWord("begincidchar")) {
                map.entries(lexer, strings, false, false, maxEntries, budget);
            } else if (lexer.isWord("begincidrange")) {
                map.entries(lexer, strings, true, false, maxEntries, budget);
            }
        }
        return map;
    }

    /** Returns how many ranges the map states. */
    int size() {
        return texts.size() + identifiers.size();
    }

    /** Tells whether the map leads to characters at all. */
    boolean hasTexts() {
        return texts.size() > 0;
    }

    /** Tells whether the map says how long its codes are. */
    boolean hasCodeSpaces() {
        return spaces > 0;
    }

    /**
     * Returns the text a code leads to.
     *
     * @param code the code
     * @return the text, possibly empty, or {@code null} where the map has no entry for it
     */
    String text(int code) {
        int at = texts.find(code);
        if (at < 0) {
            return null;
        }
        int where = texts.value(at);
        String text = new String(pool, where >>> LENGTH_BITS, where & 0xFF);
        int further = code - texts.low(at);
        if (further == 0 || text.isEmpty()) {
            return text;
        }
        // The last character of the text counts on through the range.
        int last = text.codePointBefore(text.length());
        if (last == GlyphText.UNKNOWN) {
            return text;
        }
        last += further;
        if (!Character.isValidCodePoint(last)) {
            return null;
        }
        return text.substring(0, text.offsetByCodePoints(text.length(), -1))
                + Character.toString(last);
    }

    /** Returns the character identifier of a code, or {@code -1} where there is none. */
    int identifier(int code) {
        int at = identifiers.find(code);
        return at < 0 ? -1 : identifiers.value(at) + (code - identifiers.low(at));
    }

    /**
     * Returns how many bytes the code at a position is long.
     *
     * @param string the string the code is in
     * @param from   where it begins
     * @param to     where the string ends
     * @return the length, at least one
     */
    int codeLength(ContentLexer.Bytes string, int from, int to) {
        int code = 0;
        int shortest = 0;
        for (int length = 1; length <= 4 && from + length <= to; length++) {
            code = code << 8 | string.at(from + length - 1);
            for (int i = 0; i < spaces; i++) {
                if (spaceLength[i] == length && within(code, spaceLow[i], spaceHigh[i],
                        length)) {
                    return length;
                }
            }
        }
        for (int i = 0; i < spaces; i++) {
            shortest = shortest == 0 ? spaceLength[i] : Math.min(shortest, spaceLength[i]);
        }
        return Math.max(1, Math.min(shortest, to - from));
    }

    /** Tells whether every byte of a code lies between the bytes of the two ends. */
    private static boolean within(int code, int low, int high, int length) {
        for (int shift = 8 * (length - 1); shift >= 0; shift -= 8) {
            int b = code >>> shift & 0xFF;
            if (b < (low >>> shift & 0xFF) || b > (high >>> shift & 0xFF)) {
                return false;
            }
        }
        return true;
    }

    private void codeSpaces(ContentLexer lexer, ContentLexer.Bytes strings) {
        while (true) {
            strings.clear();
            if (lexer.next() != Token.STRING) {
                return;
            }
            int length = strings.size();
            int low = code(strings);
            strings.clear();
            if (lexer.next() != Token.STRING) {
                return;
            }
            if (spaces < MAX_CODE_SPACES && length >= 1 && length <= 4) {
                spaceLength[spaces] = length;
                spaceLow[spaces] = low;
                spaceHigh[spaces] = code(strings);
                spaces++;
            }
        }
    }

    /** Reads the lines between a {@code begin…} and its {@code end…}. */
    private void entries(ContentLexer lexer, ContentLexer.Bytes strings, boolean range,
                         boolean text, int maxEntries, PageBudget budget) {
        while (true) {
            budget.step();
            strings.clear();
            if (lexer.next() != Token.STRING) {
                return;
            }
            int from = code(strings);
            int to = from;
            if (range) {
                strings.clear();
                if (lexer.next() != Token.STRING) {
                    return;
                }
                to = code(strings);
            }
            strings.clear();
            Token token = lexer.next();
            if (size() >= maxEntries) {
                throw new PageBudget.Reached("the fonts of the pages carry more than "
                        + maxEntries + " entries in their maps");
            }
            if (text && token == Token.STRING) {
                texts.add(from, to, keep(strings, budget));
            } else if (text && token == Token.ARRAY_OPEN) {
                list(lexer, strings, from, to, maxEntries, budget);
            } else if (!text && token == Token.NUMBER) {
                identifiers.add(from, to, (int) lexer.value());
            } else if (token == Token.WORD || token == Token.END) {
                return;
            }
        }
    }

    /** Reads the array a range leads to where every code has a text of its own. */
    private void list(ContentLexer lexer, ContentLexer.Bytes strings, int from, int to,
                      int maxEntries, PageBudget budget) {
        int code = from;
        while (true) {
            budget.step();
            strings.clear();
            Token token = lexer.next();
            if (token == Token.END || token == Token.ARRAY_CLOSE || token == Token.WORD) {
                return;
            }
            if (token == Token.STRING && Integer.compareUnsigned(code, to) <= 0
                    && size() < maxEntries) {
                texts.add(code, code, keep(strings, budget));
                code++;
            }
        }
    }

    /** Keeps a text and returns where it is and how long. */
    private int keep(ContentLexer.Bytes utf16, PageBudget budget) {
        int length = utf16.size() / 2;
        boolean unreadable = length > MAX_TEXT;
        if (unreadable) {
            length = 1;
        }
        budget.characters(length);
        int start = pooled;
        while (pooled + Math.max(1, length) > pool.length) {
            pool = Arrays.copyOf(pool, pool.length * 2);
        }
        if (utf16.size() == 1) {
            // One byte where two belong: a producer that wrote a character code.
            pool[pooled++] = (char) utf16.at(0);
            return start << LENGTH_BITS | 1;
        }
        if (unreadable) {
            pool[pooled++] = GlyphText.UNKNOWN;
            return start << LENGTH_BITS | 1;
        }
        for (int i = 0; i < length; i++) {
            pool[pooled++] = (char) (utf16.at(2 * i) << 8 | utf16.at(2 * i + 1));
        }
        return start << LENGTH_BITS | length;
    }

    /** Returns the bytes of a string as one number, the last four of them. */
    private static int code(ContentLexer.Bytes string) {
        int code = 0;
        for (int i = 0; i < string.size(); i++) {
            code = code << 8 | string.at(i);
        }
        return code;
    }
}

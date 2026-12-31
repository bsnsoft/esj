package de.bsnsoft.esj.pdf;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Splits a content stream, or a CMap of a font, into its tokens (PDF 32000-1, 7.2).
 *
 * <p>The library has a parser for this, and it builds an object for every number, string
 * and array it reads. On the page of an invoice that costs nothing. On a page written to
 * cost something it is twenty bytes of heap for every byte of the file, and a recursion as
 * deep as its author nested the brackets. This one hands out one token at a time, builds
 * nothing, and does not recurse: a bracket is a token like any other.
 *
 * <p>It never fails. A string that does not end, ends where the stream does; what is not a
 * number is a word. A page is shown by programs that forgive a great deal, so a reader of
 * the same page has to forgive as much.
 */
final class ContentLexer {

    /** What a token is. */
    enum Token {
        /** The stream has ended. */
        END,
        /** A number; {@link #number()} is its value. */
        NUMBER,
        /** A string, literal or hexadecimal, appended to the buffer the caller gave. */
        STRING,
        /** A name; {@link #name()} is its text. */
        NAME,
        /** The beginning of an array. */
        ARRAY_OPEN,
        /** The end of an array. */
        ARRAY_CLOSE,
        /** The beginning of a dictionary. */
        DICTIONARY_OPEN,
        /** The end of a dictionary. */
        DICTIONARY_CLOSE,
        /** An operator, or {@code true}, {@code false} and {@code null}. */
        WORD
    }

    /** How many bytes behind an {@code EI} have to look like a content stream. */
    private static final int LOOK_BEHIND_IMAGE = 12;

    /** How many bytes are read between two looks at the clock. */
    private static final int BYTES_PER_LOOK = 64 * 1024;

    private final byte[] data;
    private final int end;
    private final Bytes strings;
    private final PageBudget budget;
    private int position;
    private int looked;
    private double number;
    private int nameStart;
    private int nameEnd;
    private int wordStart;
    private int wordEnd;

    /**
     * Creates a lexer.
     *
     * @param data    the decoded stream
     * @param strings where the content of strings goes; the caller empties it
     * @param budget  the budget of the check, whose clock runs while a token is read: one
     *                may be as long as the stream
     */
    ContentLexer(byte[] data, Bytes strings, PageBudget budget) {
        this.data = data;
        this.end = data.length;
        this.strings = strings;
        this.budget = budget;
    }

    /** Returns the next token. */
    Token next() {
        Token token = token();
        if (position - looked >= BYTES_PER_LOOK || token == Token.END) {
            looked = position;
            budget.look();
        }
        return token;
    }

    private Token token() {
        skipSpace();
        if (position >= end) {
            return Token.END;
        }
        int c = data[position] & 0xFF;
        switch (c) {
            case '(' -> {
                position++;
                literal();
                return Token.STRING;
            }
            case '<' -> {
                position++;
                if (position < end && data[position] == '<') {
                    position++;
                    return Token.DICTIONARY_OPEN;
                }
                hexadecimal();
                return Token.STRING;
            }
            case '>' -> {
                position++;
                if (position < end && data[position] == '>') {
                    position++;
                }
                return Token.DICTIONARY_CLOSE;
            }
            case '[' -> {
                position++;
                return Token.ARRAY_OPEN;
            }
            case ']' -> {
                position++;
                return Token.ARRAY_CLOSE;
            }
            case '/' -> {
                position++;
                nameStart = position;
                while (position < end && isRegular(data[position] & 0xFF)) {
                    position++;
                }
                nameEnd = position;
                return Token.NAME;
            }
            case '{', '}', ')' -> {
                wordStart = position++;
                wordEnd = position;
                return Token.WORD;
            }
            default -> {
                if (c >= '0' && c <= '9' || c == '-' || c == '+' || c == '.') {
                    number();
                    return Token.NUMBER;
                }
                wordStart = position;
                while (position < end && isRegular(data[position] & 0xFF)) {
                    position++;
                }
                wordEnd = position;
                return Token.WORD;
            }
        }
    }

    /** Returns the value of the number that was read last. */
    double value() {
        return number;
    }

    /** Returns the text of the name that was read last. */
    String name() {
        int length = nameEnd - nameStart;
        byte[] text = new byte[length];
        int n = 0;
        boolean ascii = true;
        for (int i = nameStart; i < nameEnd; i++) {
            int b = data[i];
            if (b == '#' && i + 2 < nameEnd && hex(data[i + 1]) >= 0 && hex(data[i + 2]) >= 0) {
                b = hex(data[i + 1]) << 4 | hex(data[i + 2]);
                i += 2;
            }
            ascii &= (b & 0x80) == 0;
            text[n++] = (byte) b;
        }
        return new String(text, 0, n, ascii ? StandardCharsets.ISO_8859_1
                : StandardCharsets.UTF_8);
    }

    /**
     * Returns the word that was read last as a number: its bytes, first to last, which is
     * how an operator of up to four letters is told from the others. A longer word is
     * {@code 0}.
     */
    int operator() {
        if (wordEnd - wordStart > 4) {
            return 0;
        }
        int packed = 0;
        for (int i = wordStart; i < wordEnd; i++) {
            packed = packed << 8 | data[i] & 0xFF;
        }
        return packed;
    }

    /** Tells whether the word that was read last is this one. */
    boolean isWord(String word) {
        if (wordEnd - wordStart != word.length()) {
            return false;
        }
        for (int i = 0; i < word.length(); i++) {
            if (data[wordStart + i] != word.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    /** Returns the packed form of an operator, as {@link #operator()} returns it. */
    static int packed(String operator) {
        int packed = 0;
        for (int i = 0; i < operator.length(); i++) {
            packed = packed << 8 | operator.charAt(i);
        }
        return packed;
    }

    /**
     * Skips the data of an inline image, from behind its {@code ID} to behind its
     * {@code EI}.
     *
     * <p>The data is binary and may hold the two letters by chance, so they count only
     * between white space and with something behind them that reads like a content stream.
     */
    void skipImageData() {
        position++;
        for (int i = position; i + 1 < end; i++) {
            if (data[i] == 'E' && data[i + 1] == 'I'
                    && (i == position || isSpace(data[i - 1] & 0xFF))
                    && (i + 2 >= end || isSpace(data[i + 2] & 0xFF))
                    && readsLikeContent(i + 2)) {
                position = i + 2;
                return;
            }
        }
        position = end;
    }

    private boolean readsLikeContent(int from) {
        for (int i = from; i < Math.min(end, from + LOOK_BEHIND_IMAGE); i++) {
            int c = data[i] & 0xFF;
            if (c > 0x7E || c < 0x20 && !isSpace(c)) {
                return false;
            }
        }
        return true;
    }

    private void skipSpace() {
        while (position < end) {
            int c = data[position] & 0xFF;
            if (c == '%') {
                while (position < end && data[position] != '\n' && data[position] != '\r') {
                    position++;
                }
            } else if (isSpace(c)) {
                position++;
            } else {
                return;
            }
        }
    }

    private void number() {
        boolean negative = false;
        double value = 0;
        double scale = 0;
        while (position < end) {
            int c = data[position] & 0xFF;
            if (c >= '0' && c <= '9') {
                if (scale == 0) {
                    value = value * 10 + (c - '0');
                } else {
                    value += (c - '0') * scale;
                    scale /= 10;
                }
            } else if (c == '.' && scale == 0) {
                scale = 0.1;
            } else if (c == '-' && value == 0 && scale == 0) {
                negative = true;
            } else if (!isRegular(c)) {
                break;
            } else if (c != '+' && c != '-' && c != '.') {
                // A letter: "0.5w" is a number and the operator behind it.
                break;
            }
            position++;
        }
        number = negative ? -value : value;
    }

    private void literal() {
        int depth = 1;
        while (position < end) {
            int c = data[position++] & 0xFF;
            switch (c) {
                case '(' -> {
                    depth++;
                    strings.add(c);
                }
                case ')' -> {
                    if (--depth == 0) {
                        return;
                    }
                    strings.add(c);
                }
                case '\\' -> escape();
                case '\r' -> {
                    if (position < end && data[position] == '\n') {
                        position++;
                    }
                    strings.add('\n');
                }
                default -> strings.add(c);
            }
        }
    }

    private void escape() {
        if (position >= end) {
            return;
        }
        int c = data[position++] & 0xFF;
        switch (c) {
            case 'n' -> strings.add('\n');
            case 'r' -> strings.add('\r');
            case 't' -> strings.add('\t');
            case 'b' -> strings.add('\b');
            case 'f' -> strings.add('\f');
            case '\n' -> {
                // A line the string goes on behind.
            }
            case '\r' -> {
                if (position < end && data[position] == '\n') {
                    position++;
                }
            }
            default -> {
                if (c < '0' || c > '7') {
                    strings.add(c);
                    return;
                }
                int octal = c - '0';
                for (int i = 0; i < 2 && position < end
                        && data[position] >= '0' && data[position] <= '7'; i++) {
                    octal = octal * 8 + (data[position++] - '0');
                }
                strings.add(octal);
            }
        }
    }

    private void hexadecimal() {
        int pending = -1;
        while (position < end) {
            int c = data[position++];
            if (c == '>') {
                break;
            }
            int digit = hex(c);
            if (digit < 0) {
                continue;
            }
            if (pending < 0) {
                pending = digit;
            } else {
                strings.add(pending << 4 | digit);
                pending = -1;
            }
        }
        if (pending >= 0) {
            strings.add(pending << 4);
        }
    }

    private static int hex(int c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        return c >= 'A' && c <= 'F' ? c - 'A' + 10 : -1;
    }

    private static boolean isSpace(int c) {
        return c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\f' || c == 0;
    }

    private static boolean isRegular(int c) {
        return switch (c) {
            case ' ', '\n', '\r', '\t', '\f', 0, '(', ')', '<', '>', '[', ']', '{', '}', '/',
                    '%' -> false;
            default -> true;
        };
    }

    /** A buffer of bytes that grows, and that is emptied rather than thrown away. */
    static final class Bytes {

        private byte[] bytes = new byte[256];
        private int size;

        void add(int value) {
            if (size == bytes.length) {
                bytes = Arrays.copyOf(bytes, size * 2);
            }
            bytes[size++] = (byte) value;
        }

        int size() {
            return size;
        }

        int at(int index) {
            return bytes[index] & 0xFF;
        }

        void clear() {
            size = 0;
        }

        /** Drops what lies behind a number of bytes. */
        void cut(int to) {
            size = Math.min(size, to);
        }
    }
}

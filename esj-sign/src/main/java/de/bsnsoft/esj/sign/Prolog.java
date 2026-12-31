package de.bsnsoft.esj.sign;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * What stands in front of the root element of an XML file, read byte by byte: where a
 * signature comment goes, and which signature comments are there.
 *
 * <p>The scan follows the grammar of the XML prolog — a byte order mark, the XML declaration,
 * then comments, processing instructions and white space — because a search for the marker
 * alone would find it inside a processing instruction, inside another comment or in a value
 * of the invoice. The structure it reads is ASCII in UTF-8 and in every encoding that extends
 * ASCII; a file in UTF-16 or UTF-32 has no ASCII bytes to read and cannot carry this
 * signature.
 *
 * @param insertAt   the offset at which a signature comment is written: behind the XML
 *                   declaration, or where there is none, behind the byte order mark
 * @param signatures the signature comments in front of the root element, in order; one that
 *                   does not end as a comment ends is among them, and the prolog is not sound
 * @param sound      whether the scan reached the root element over what a prolog may hold;
 *                   a document type declaration stops it as well, because no invoice this
 *                   project reads has one
 */
record Prolog(int insertAt, List<Comment> signatures, boolean sound) {

    /** What the content of a signature comment starts with, behind white space. */
    static final String MARKER = "esj-signature:";

    private static final byte[] MARK = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final byte[] DECLARATION = ascii("<?xml");
    private static final byte[] INSTRUCTION = ascii("<?");
    private static final byte[] INSTRUCTION_END = ascii("?>");
    private static final byte[] COMMENT = ascii("<!--");
    private static final byte[] HYPHENS = ascii("--");
    private static final byte[] MARKER_BYTES = ascii(MARKER);

    /**
     * One comment.
     *
     * @param start the offset of {@code <!--}
     * @param end   the offset behind {@code -->}
     */
    record Comment(int start, int end) {

        /** Returns what stands between the delimiters, one character for each byte. */
        String content(byte[] xml) {
            int from = start + COMMENT.length;
            return new String(xml, from, end - from - HYPHENS.length - 1,
                    StandardCharsets.ISO_8859_1);
        }
    }

    Prolog {
        signatures = List.copyOf(signatures);
    }

    /** Reads the prolog of a file. The time it takes grows with the length of the prolog. */
    static Prolog of(byte[] xml) {
        int at = startsWith(xml, 0, MARK) ? MARK.length : 0;
        if (startsWith(xml, at, DECLARATION) && at + DECLARATION.length < xml.length
                && isSpace(xml[at + DECLARATION.length])) {
            int end = indexOf(xml, INSTRUCTION_END, at + DECLARATION.length);
            if (end < 0) {
                return new Prolog(at, List.of(), false);
            }
            at = end + INSTRUCTION_END.length;
        }
        int insertAt = at;
        List<Comment> signatures = new ArrayList<>();
        while (true) {
            while (at < xml.length && isSpace(xml[at])) {
                at++;
            }
            if (startsWith(xml, at, COMMENT)) {
                int close = indexOf(xml, HYPHENS, at + COMMENT.length);
                int end = close + HYPHENS.length;
                boolean closed = close >= 0 && end < xml.length && xml[end] == '>';
                if (isSignature(xml, at + COMMENT.length, close < 0 ? xml.length : close)) {
                    signatures.add(new Comment(at, closed ? end + 1 : xml.length));
                }
                if (!closed) {
                    return new Prolog(insertAt, signatures, false);
                }
                at = end + 1;
            } else if (startsWith(xml, at, INSTRUCTION)) {
                int end = indexOf(xml, INSTRUCTION_END, at + INSTRUCTION.length);
                if (end < 0 || isXmlTarget(xml, at + INSTRUCTION.length)) {
                    return new Prolog(insertAt, signatures, false);
                }
                at = end + INSTRUCTION_END.length;
            } else {
                return new Prolog(insertAt, signatures, isElement(xml, at));
            }
        }
    }

    /** Tells whether a comment holds a signature, or claims to. */
    private static boolean isSignature(byte[] xml, int from, int to) {
        int at = from;
        while (at < to && isSpace(xml[at])) {
            at++;
        }
        return at + MARKER_BYTES.length <= to && startsWith(xml, at, MARKER_BYTES);
    }

    /** Tells whether an instruction is a second XML declaration, whose place is the first byte. */
    private static boolean isXmlTarget(byte[] xml, int at) {
        return at + 3 < xml.length && (xml[at] | 0x20) == 'x' && (xml[at + 1] | 0x20) == 'm'
                && (xml[at + 2] | 0x20) == 'l' && (isSpace(xml[at + 3]) || xml[at + 3] == '?');
    }

    /** Tells whether an element starts here: a tag whose name starts with a letter. */
    private static boolean isElement(byte[] xml, int at) {
        if (at + 1 >= xml.length || xml[at] != '<') {
            return false;
        }
        int next = xml[at + 1];
        return next >= 'a' && next <= 'z' || next >= 'A' && next <= 'Z' || next == '_'
                || next < 0;
    }

    private static int indexOf(byte[] xml, byte[] wanted, int from) {
        for (int at = from; at + wanted.length <= xml.length; at++) {
            if (startsWith(xml, at, wanted)) {
                return at;
            }
        }
        return -1;
    }

    private static boolean startsWith(byte[] xml, int at, byte[] wanted) {
        if (at + wanted.length > xml.length) {
            return false;
        }
        for (int i = 0; i < wanted.length; i++) {
            if (xml[at + i] != wanted[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSpace(byte b) {
        return b == ' ' || b == '\t' || b == '\r' || b == '\n';
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}

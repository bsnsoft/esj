package de.bsnsoft.esj.sign;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One question for TXT records and the answer to it, in the wire format of the DNS (RFC 1035,
 * with the size announcement of RFC 6891).
 *
 * <p>The answer comes from the network, and nobody has checked it. Every length is held
 * against the bytes that are there, a compressed name may only point backwards, a name ends at
 * 255 bytes, and every section is read to its end before anything of the message counts. What
 * does not hold is {@link Malformed}, and the check then has no answer rather than an empty
 * one.
 */
final class DnsMessage {

    /** The answer size this client announces and most networks pass in one piece. */
    static final int UDP_SIZE = 1232;

    /** The longest message TCP carries. */
    static final int MAX_MESSAGE = 65535;

    private static final int HEADER = 12;
    private static final int TYPE_CNAME = 5;
    private static final int TYPE_TXT = 16;
    private static final int TYPE_OPT = 41;
    private static final int CLASS_IN = 1;
    private static final int MAX_WIRE_NAME = 255;
    private static final int MAX_LABEL = 63;

    /** The response codes with a name a reader may have met; others are printed as numbers. */
    private static final Map<Integer, String> CODES = Map.of(1, "FORMERR", 2, "SERVFAIL",
            4, "NOTIMP", 5, "REFUSED");

    private static final int NXDOMAIN = 3;

    private final byte[] bytes;
    private final int length;
    private int at;

    private DnsMessage(byte[] bytes, int length) {
        this.bytes = bytes;
        this.length = length;
    }

    /** Bytes that are no DNS message, or one this client does not go on with. */
    static final class Malformed extends Exception {

        private static final long serialVersionUID = 1L;

        Malformed(String message) {
            super(message);
        }
    }

    /** What a server said. */
    enum Kind {

        /** It has TXT records at the name. */
        FOUND,

        /** It says that there are none. */
        ABSENT,

        /** The message is cut off, and the question goes out again over TCP. */
        TRUNCATED,

        /** It gave an answer that says neither. */
        FAILED
    }

    /**
     * One answer.
     *
     * @param kind   what the server said
     * @param texts  the TXT records
     * @param reason why it is no answer, for {@link Kind#FAILED}
     */
    record Reply(Kind kind, List<String> texts, String reason) {

        static Reply failed(String reason) {
            return new Reply(Kind.FAILED, List.of(), reason);
        }
    }

    /**
     * Writes a question for the TXT records at a name.
     *
     * @param id   the number that ties the answer to it
     * @param name the name, lower case ASCII without a trailing dot, whose labels the caller
     *             has checked
     */
    static byte[] question(int id, String name) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        two(out, id);
        two(out, 0x0100);  // A query that asks the server to do the resolving.
        two(out, 1);
        two(out, 0);
        two(out, 0);
        two(out, 1);
        for (String label : name.split("\\.")) {
            byte[] ascii = label.getBytes(StandardCharsets.US_ASCII);
            out.write(ascii.length);
            out.write(ascii, 0, ascii.length);
        }
        out.write(0);
        two(out, TYPE_TXT);
        two(out, CLASS_IN);
        out.write(0);
        two(out, TYPE_OPT);
        two(out, UDP_SIZE);
        two(out, 0);
        two(out, 0);
        two(out, 0);
        return out.toByteArray();
    }

    /**
     * Tells whether a message is an answer to a question: the number, the direction and the
     * question itself have to be the ones that were sent.
     */
    static boolean answers(byte[] message, int length, int id, String name) {
        DnsMessage reader = new DnsMessage(message, length);
        try {
            return reader.header(id) == 1 && reader.isQuestion(name);
        } catch (Malformed e) {
            return false;
        }
    }

    /**
     * Reads the answer to a question.
     *
     * @throws Malformed if it is not one, or cannot be read to its end
     */
    static Reply reply(byte[] message, int length, int id, String name) throws Malformed {
        DnsMessage reader = new DnsMessage(message, length);
        if (reader.header(id) != 1 || !reader.isQuestion(name)) {
            throw new Malformed("an answer to another question");
        }
        int flags = reader.unsigned(2);
        if ((flags & 0x0200) != 0) {
            return new Reply(Kind.TRUNCATED, List.of(), "");
        }
        return reader.read(name, flags);
    }

    /**
     * Reads the header up to the question and returns how many questions it announces, or -1
     * where the message is no answer to the question of that number.
     */
    private int header(int id) throws Malformed {
        if (length < HEADER) {
            throw new Malformed("shorter than a header");
        }
        boolean answer = unsigned(0) == id && (unsigned(2) & 0xF800) == 0x8000;
        at = HEADER;
        return answer ? unsigned(4) : -1;
    }

    private boolean isQuestion(String name) throws Malformed {
        return name.equals(name()) && next() == TYPE_TXT && next() == CLASS_IN;
    }

    private Reply read(String name, int flags) throws Malformed {
        Map<String, List<String>> texts = new HashMap<>();
        Map<String, String> aliases = new HashMap<>();
        for (int i = 0; i < unsigned(6); i++) {
            String owner = name();
            int type = next();
            int recordClass = next();
            next();
            next();
            int end = end(next());
            if (recordClass == CLASS_IN && type == TYPE_TXT) {
                texts.computeIfAbsent(owner, any -> new ArrayList<>()).add(text(end));
            } else if (recordClass == CLASS_IN && type == TYPE_CNAME) {
                String target = name();
                if (at != end) {
                    throw new Malformed("a CNAME of another length than it says");
                }
                String other = aliases.put(owner, target);
                if (other != null && !other.equals(target)) {
                    throw new Malformed("two CNAMEs at one name");
                }
            }
            at = end;
        }
        int code = flags & 0x0F;
        for (int i = 0; i < unsigned(8) + unsigned(10); i++) {
            name();
            int type = next();
            next();
            int high = next();
            next();
            at = end(next());
            if (type == TYPE_OPT) {
                code |= (high >> 8) << 4;
            }
        }
        String target = name;
        Set<String> seen = new HashSet<>();
        while (aliases.containsKey(target)) {
            if (!seen.add(target)) {
                throw new Malformed("CNAMEs in a circle");
            }
            target = aliases.get(target);
        }
        if (code != 0 && code != NXDOMAIN) {
            return Reply.failed(CODES.getOrDefault(code, "response code " + code));
        }
        boolean authoritative = (flags & 0x0400) != 0;
        boolean resolving = (flags & 0x0080) != 0;
        if (texts.containsKey(target)) {
            if (code == NXDOMAIN) {
                throw new Malformed("records at a name that does not exist");
            }
            return new Reply(Kind.FOUND, texts.get(target), "");
        }
        // "There is none" counts from a server that looked. One that does no resolving points
        // to another server, or stops at a CNAME that leaves its zone, with the same empty
        // answer.
        if (!resolving && !(authoritative && target.equals(name))) {
            return Reply.failed("does not resolve names");
        }
        return new Reply(Kind.ABSENT, List.of(), "");
    }

    /** Reads the character strings of a TXT record and joins them. */
    private String text(int end) throws Malformed {
        ByteArrayOutputStream joined = new ByteArrayOutputStream();
        do {
            int size = octet();
            if (at + size > end) {
                throw new Malformed("a character string longer than its record");
            }
            joined.write(bytes, at, size);
            at += size;
        } while (at < end);
        return joined.toString(StandardCharsets.ISO_8859_1);
    }

    /**
     * Reads a name, following its compression, and leaves the position behind it. A pointer
     * goes back to a place in front of everything read of this name so far, so there are fewer
     * of them than bytes. A character that is none of a host name or an underscore comes back
     * as its number, so that it cannot be taken for a dot.
     */
    private String name() throws Malformed {
        StringBuilder name = new StringBuilder();
        int position = at;
        int lowest = at;
        int behind = -1;
        int wire = 1;
        while (true) {
            int size = octetAt(position);
            if (size == 0) {
                at = behind < 0 ? position + 1 : behind;
                return name.toString().toLowerCase(Locale.ROOT);
            }
            if ((size & 0xC0) == 0xC0) {
                int target = (size & 0x3F) << 8 | octetAt(position + 1);
                if (behind < 0) {
                    behind = position + 2;
                }
                if (target >= lowest) {
                    throw new Malformed("a name that points forward or to itself");
                }
                lowest = target;
                position = target;
                continue;
            }
            wire += size + 1;
            if (size > MAX_LABEL || wire > MAX_WIRE_NAME || position + 1 + size > length) {
                throw new Malformed("a name that is too long");
            }
            if (name.length() > 0) {
                name.append('.');
            }
            for (int i = 1; i <= size; i++) {
                char c = (char) (bytes[position + i] & 0xFF);
                boolean plain = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z'
                        || c >= '0' && c <= '9' || c == '-' || c == '_';
                name.append(plain ? String.valueOf(c) : "\\" + (int) c);
            }
            position += size + 1;
        }
    }

    /** Returns where a record of the given length ends. */
    private int end(int size) throws Malformed {
        if (at + size > length) {
            throw new Malformed("a record longer than the message");
        }
        return at + size;
    }

    private int next() throws Malformed {
        int value = octetAt(at) << 8 | octetAt(at + 1);
        at += 2;
        return value;
    }

    private int octet() throws Malformed {
        return octetAt(at++);
    }

    private int octetAt(int position) throws Malformed {
        if (position >= length) {
            throw new Malformed("ends in the middle of a record");
        }
        return bytes[position] & 0xFF;
    }

    private int unsigned(int position) {
        return (bytes[position] & 0xFF) << 8 | bytes[position + 1] & 0xFF;
    }

    private static void two(ByteArrayOutputStream out, int value) {
        out.write(value >> 8);
        out.write(value);
    }
}

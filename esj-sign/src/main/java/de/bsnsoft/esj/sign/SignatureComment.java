package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.internal.Base64Text;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The comment that carries a signature, version 1.
 *
 * <pre>{@code
 * <!-- esj-signature: v=1; a=ed25519; d=example.de; s=2027a; t=2027-01-04T09:12:33Z; b=… -->
 * }</pre>
 *
 * <p>There is one way to write a given signature and no other: the members have one order and
 * one spacing, the hyphen that would follow a hyphen is {@code %2D} and nothing else is
 * escaped, and the base64 is the padded one whose unused bits are zero. A reader that took
 * more than that would call a comment intact that somebody had changed.
 *
 * @param signed    the text of the comment that is signed, from the marker up to the
 *                  signature itself
 * @param domain    the domain, as the DNS has it
 * @param selector  the selector, as the DNS has it
 * @param time      the time of signing
 * @param signature the 64 bytes of the signature
 */
record SignatureComment(String signed, String domain, String selector, Instant time,
                        byte[] signature) {

    /** The version this class reads and writes. */
    static final String VERSION = "1";

    /** The algorithm of version 1. */
    static final String ALGORITHM = "ed25519";

    /** How many bytes an Ed25519 signature has. */
    static final int SIGNATURE_BYTES = 64;

    private static final Pattern ANY_VERSION = Pattern.compile(
            " " + Prolog.MARKER + " v=([0-9]{1,9})(?:;.*)?", Pattern.DOTALL);

    private static final Pattern ANY_ALGORITHM = Pattern.compile(
            " " + Prolog.MARKER + " v=1; a=([a-z0-9][a-z0-9-]{0,31});.*", Pattern.DOTALL);

    private static final Pattern VERSION_1 = Pattern.compile(
            " (" + Prolog.MARKER + " v=1; a=ed25519; d=([a-z0-9.%D-]{1,1000});"
                    + " s=([a-z0-9%D-]{1,200}); t=([0-9TZ:-]{20})); b=([A-Za-z0-9+/]{86}==) ");

    private static final DateTimeFormatter TIME = DateTimeFormatter
            .ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);

    /** A comment that holds no signature of version 1, with what a reader is told about it. */
    static final class Unreadable extends Exception {

        private static final long serialVersionUID = 1L;

        private final SignatureReason reason;
        private final transient String argument;

        Unreadable(SignatureReason reason, String argument) {
            super(reason.name());
            this.reason = reason;
            this.argument = argument;
        }

        SignatureReason reason() {
            return reason;
        }

        /** Returns the one argument of the reason, or {@code null} where it takes none. */
        String argument() {
            return argument;
        }
    }

    /**
     * Reads the content of a comment that starts with the marker.
     *
     * @param content what stands between {@code <!--} and {@code -->}
     * @throws Unreadable if it is of another version or algorithm, or not of the form
     */
    static SignatureComment parse(String content) throws Unreadable {
        Matcher version = ANY_VERSION.matcher(content);
        if (version.matches() && !VERSION.equals(version.group(1))) {
            throw new Unreadable(SignatureReason.UNKNOWN_VERSION, version.group(1));
        }
        Matcher algorithm = ANY_ALGORITHM.matcher(content);
        if (algorithm.matches() && !ALGORITHM.equals(algorithm.group(1))) {
            throw new Unreadable(SignatureReason.UNKNOWN_ALGORITHM, algorithm.group(1));
        }
        Matcher members = VERSION_1.matcher(content);
        if (!members.matches()) {
            throw new Unreadable(SignatureReason.MALFORMED, null);
        }
        String domain = unescaped(members.group(2));
        String selector = unescaped(members.group(3));
        byte[] signature = canonicalBase64(members.group(5), SIGNATURE_BYTES);
        if (!isKeyName(domain, selector) || signature == null) {
            throw new Unreadable(SignatureReason.MALFORMED, null);
        }
        Instant time;
        try {
            time = parseTime(members.group(4));
        } catch (DateTimeException e) {
            throw new Unreadable(SignatureReason.MALFORMED, null);
        }
        return new SignatureComment(members.group(1), domain, selector, time, signature);
    }

    /**
     * Returns the text of a comment that is signed.
     *
     * @throws IllegalArgumentException if the time has more or fewer than four digits in its
     *                                  year
     */
    static String signedText(String domain, String selector, Instant time) {
        LocalDateTime moment = LocalDateTime.ofInstant(time, ZoneOffset.UTC);
        if (moment.getYear() < 1000 || moment.getYear() > 9999) {
            throw new IllegalArgumentException("no time a signature can carry: " + time);
        }
        return Prolog.MARKER + " v=" + VERSION + "; a=" + ALGORITHM + "; d=" + escaped(domain)
                + "; s=" + escaped(selector) + "; t=" + TIME.format(moment);
    }

    /** Returns the whole comment as it goes into the file. */
    static byte[] comment(String signedText, byte[] signature) {
        return ("<!-- " + signedText + "; b=" + Base64.getEncoder().encodeToString(signature)
                + " -->").getBytes(StandardCharsets.US_ASCII);
    }

    /**
     * Returns the bytes the signature is made over: the signed text of the comment, a line
     * feed, and the SHA-256 of the file without the comment as 64 lower case digits.
     *
     * @param signedText the text of the comment that is signed
     * @param xml        the file
     * @param from       where the comment starts in it
     * @param to         where the comment ends; the same as {@code from} for a file that has
     *                   none yet
     */
    static byte[] signedBytes(String signedText, byte[] xml, int from, int to) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java runtime has SHA-256", e);
        }
        digest.update(xml, 0, from);
        digest.update(xml, to, xml.length - to);
        return (signedText + "\n" + HexFormat.of().formatHex(digest.digest()))
                .getBytes(StandardCharsets.US_ASCII);
    }

    /** Tells whether a domain and a selector together make the name of a key record. */
    static boolean isKeyName(String domain, String selector) {
        return DomainNames.isDomain(domain) && DomainNames.isSelector(selector)
                && DomainNames.keyName(domain, selector).length() <= DomainNames.MAX_NAME;
    }

    /**
     * Reads a time as the comment writes it.
     *
     * @throws DateTimeException if it is none
     */
    static Instant parseTime(String text) {
        return LocalDateTime.parse(text, TIME).toInstant(ZoneOffset.UTC);
    }

    /**
     * Returns the bytes of a base64 text of a given length, or {@code null} where it is not
     * the one text that encodes them: the decoder ignores the bits the last character has too
     * many, and a text that differs in them alone would pass as the same signature.
     */
    static byte[] canonicalBase64(String text, int length) {
        byte[] bytes;
        try {
            bytes = Base64Text.decode(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return bytes.length == length && Base64.getEncoder().encodeToString(bytes).equals(text)
                ? bytes : null;
    }

    /** Writes a name so that no two hyphens stand side by side, which a comment forbids. */
    private static String escaped(String name) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            text.append(c == '-' && i > 0 && name.charAt(i - 1) == '-' ? "%2D" : c);
        }
        return text.toString();
    }

    /** Reads such a name; a text no writer writes comes back as a name no domain has. */
    private static String unescaped(String text) {
        String name = text.replace("%2D", "-");
        return escaped(name).equals(text) ? name : "";
    }
}

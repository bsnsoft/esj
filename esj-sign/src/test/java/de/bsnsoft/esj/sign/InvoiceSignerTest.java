package de.bsnsoft.esj.sign;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.Problem;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class InvoiceSignerTest {

    private static final Instant TIME = Instant.parse("2027-01-04T09:12:33.987Z");

    private static final LocalDate DAY = LocalDate.of(2027, 1, 5);

    private static final String RECORD = SignatureKeys.record(Vectors.key().getPublic(),
            Optional.empty(), Optional.empty());

    private static final String ROOT = "<Invoice xmlns="
            + "\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"/>";

    private static InvoiceSigner signer() {
        return InvoiceSigner.of(Vectors.key().getPrivate(), "example.de", "2027a")
                .withClock(Clock.fixed(TIME, ZoneOffset.ofHours(9)));
    }

    /** What the check says about a file, where the domain publishes the key it was signed with. */
    private static SignatureStatus status(byte[] xml) {
        return SignatureCheck.of(name -> name.startsWith("2027a.")
                        ? DomainRecords.Answer.found(List.of(RECORD))
                        : DomainRecords.Answer.absent())
                .check(xml, new SellerDomains(List.of("example.de"), List.of()),
                        Optional.empty(), DAY).status();
    }

    @Test
    void theCommentIsAllThatChanges() {
        byte[] xml = Vectors.file("invoice-ubl.xml");
        byte[] signed = signer().sign(xml);
        String text = new String(signed, StandardCharsets.UTF_8);
        int from = text.indexOf("<!--");
        int to = text.indexOf("-->") + 3;
        assertEquals("<?xml version=\"1.0\" encoding=\"UTF-8\"?>", text.substring(0, from));
        assertTrue(text.substring(from, to).matches("<!-- esj-signature: v=1; a=ed25519;"
                + " d=example\\.de; s=2027a; t=2027-01-04T09:12:33Z; b=[A-Za-z0-9+/]{86}== -->"));
        assertEquals(new String(xml, StandardCharsets.UTF_8),
                text.substring(0, from) + text.substring(to));
        assertEquals(SignatureStatus.INTACT, status(signed));
        assertArrayEquals(signed, signer().sign(xml), "the same time gives the same bytes");
    }

    /**
     * No byte of the file can change without the check saying so. A change inside the marker
     * leaves a comment that is none of this format, as taking the comment out does, and a file
     * that is not signed; every other one is broken.
     */
    @Test
    void everyFlippedByteIsNoticed() {
        byte[] signed = Vectors.file("signed-ubl.xml");
        Prolog.Comment comment = Prolog.of(signed).signatures().get(0);
        int marker = comment.start() + "<!-- esj-signature:".length();
        int broken = 0;
        for (int at = 0; at < signed.length; at++) {
            boolean inComment = at >= comment.start() && at < comment.end();
            for (int bit : inComment ? new int[] {0x01, 0x20, 0x80} : new int[] {0x01}) {
                byte[] changed = signed.clone();
                changed[at] ^= (byte) bit;
                SignatureStatus status = status(changed);
                assertNotEquals(SignatureStatus.INTACT, status, "byte " + at);
                boolean inMarker = at >= comment.start() && at < marker;
                boolean inFront = at < comment.start();
                boolean inEnd = at >= comment.end() - 3 && at < comment.end();
                if (status == SignatureStatus.UNSIGNED) {
                    assertTrue(inMarker || inFront, "byte " + at + " hides the signature");
                } else if (status != SignatureStatus.BROKEN) {
                    // The name of the key or the version was hit.
                    assertTrue(at >= marker && at < comment.end(), "byte " + at + ": " + status);
                } else {
                    broken++;
                }
                assertFalse(inEnd && status == SignatureStatus.UNSIGNED, "byte " + at);
            }
        }
        assertTrue(broken > signed.length - 100, "broken: " + broken);
    }

    @Test
    void aByteMoreOrLessIsNoticed() {
        byte[] signed = Vectors.file("signed-ubl.xml");
        String text = new String(signed, StandardCharsets.UTF_8);
        for (String changed : List.of(text + "\n", text.substring(0, text.length() - 1),
                text.replace("\n", "\r\n"), "\uFEFF" + text, text.replaceFirst("--> ?", "-->\n"),
                text.replaceFirst("\n", ""))) {
            assertEquals(SignatureStatus.BROKEN, status(changed.getBytes(StandardCharsets.UTF_8)));
        }
    }

    @Test
    void whatAReaderCouldTakeForAnotherSignatureIsRefusedOrIgnored() {
        String signed = new String(Vectors.file("signed-ubl.xml"), StandardCharsets.UTF_8);
        String comment = signed.substring(signed.indexOf("<!--"), signed.indexOf("-->") + 3);
        String plain = signed.replace(comment, "");
        String declaration = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
        // In front of the XML declaration the file is no XML, and the comment does not count.
        assertEquals(SignatureStatus.BROKEN, status(bytes(comment + plain)));
        // A signature behind a document type declaration, or inside one.
        assertEquals(SignatureStatus.UNSIGNED, status(bytes(plain.replace(declaration,
                declaration + "<!DOCTYPE Invoice [" + comment + "]>"))));
        assertEquals(SignatureStatus.BROKEN, status(bytes(signed.replace(comment,
                comment + "<!DOCTYPE Invoice>"))));
        // In a comment that is not well-formed, and in one that only mentions it.
        assertEquals(SignatureStatus.UNSIGNED, status(bytes(plain.replace(declaration,
                declaration + "<!-- a -- b " + comment))));
        assertEquals(SignatureStatus.UNSIGNED, status(bytes(plain.replace(declaration,
                declaration + "<!-- see esj-signature: v=1 -->"))));
        // Other white space in front of the marker claims a signature and does not have the form.
        assertEquals(SignatureStatus.BROKEN, status(bytes(signed.replace("<!-- esj", "<!--esj"))));
        assertEquals(SignatureStatus.BROKEN,
                status(bytes(signed.replace("<!-- esj", "<!--\n esj"))));
        // The members in another order, one more, an escape nobody needs, upper case.
        for (String[] change : new String[][] {
            {"d=example.de; s=2027a", "s=2027a; d=example.de"}, {"; t=", "; x=1; t="},
            {"d=example.de", "d=example%2Dde"}, {"d=example.de", "d=Example.de"},
            {"d=example.de", "d=example.de."}, {"d=example.de", "d=localhost"},
            {"t=2027-01-04", "t=2027-02-30"}, {"T09:12:33Z", "T09:12:60Z"}, {"v=1", "v=1x"}}) {
            assertEquals(SignatureStatus.BROKEN,
                    status(bytes(signed.replace(change[0], change[1]))),
                    change[1]);
        }
    }

    @Test
    void aFileInAnotherEncodingIsNotSignedAndNotReadAsSigned() {
        String text = new String(Vectors.file("signed-ubl.xml"), StandardCharsets.UTF_8);
        assertEquals(SignatureStatus.UNSIGNED, status(text.getBytes(StandardCharsets.UTF_16)));
        assertEquals(SignatureStatus.UNSIGNED, status(text.getBytes(StandardCharsets.UTF_16LE)));
    }

    @Test
    void whatCannotBeSignedIsRefused() {
        String declared = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" + ROOT;
        List<byte[]> files = new ArrayList<>(List.of(
                new byte[0],
                bytes("no xml"),
                bytes(declared + "<"),
                bytes(declared.replace("/>", ">")),
                bytes("<!DOCTYPE Invoice>" + ROOT),
                bytes("<Order/>"),
                bytes(" " + declared),
                declared.replace("UTF-8", "ISO-8859-1").getBytes(StandardCharsets.ISO_8859_1),
                declared.replace("UTF-8", "UTF-16").getBytes(StandardCharsets.UTF_16),
                bytes(declared.replace("UTF-8", "no-such-charset")),
                declared.replace("/>", ">\u00e9</Invoice>").getBytes(StandardCharsets.ISO_8859_1),
                Vectors.file("signed-ubl.xml"),
                Vectors.file("version-2.xml"),
                Vectors.file("split.xml")));
        for (byte[] file : files) {
            SigningRefusedException refused = assertThrows(SigningRefusedException.class,
                    () -> signer().sign(file), () -> new String(file, StandardCharsets.UTF_8));
            assertEquals(Problem.Kind.DATA, refused.problem().kind());
        }
        for (String accepted : List.of(declared, ROOT, "\uFEFF" + declared,
                "<?xml version='1.0' encoding='utf-8' ?>\r\n<!-- a comment --><?a b?>" + ROOT,
                "<?xml version=\"1.0\"?>" + ROOT + "<!-- esj-signature: v=1 -->")) {
            assertEquals(SignatureStatus.INTACT, status(signer().sign(bytes(accepted))), accepted);
        }
    }

    @Test
    void aSignerNeedsADomainASelectorAndAKeyOfTheRightKind() throws Exception {
        var key = Vectors.key().getPrivate();
        for (String domain : List.of("", "de", "example.de.", "Example.de", "exa mple.de",
                "-a.de", "a-.de", "a..de", "b\u00fcro.example", "192.0.2.1", "a_b.de",
                "a".repeat(64) + ".de", "example.de\n", ("a".repeat(60) + ".").repeat(4) + "de")) {
            assertThrows(IllegalArgumentException.class,
                    () -> InvoiceSigner.of(key, domain, "a".repeat(63)), domain);
        }
        for (String selector : List.of("", "a.b", "A", "-a", "a-", "a_b", "a".repeat(64))) {
            assertThrows(IllegalArgumentException.class,
                    () -> InvoiceSigner.of(key, "example.de", selector), selector);
        }
        var rsa = KeyPairGenerator.getInstance("RSA").generateKeyPair().getPrivate();
        assertThrows(SignatureKeyException.class,
                () -> InvoiceSigner.of(rsa, "example.de", "a"));
        assertEquals("InvoiceSigner[domain=example.de, selector=2027a]", signer().toString());
        assertEquals(signer(), signer());
        assertNotEquals(signer(), InvoiceSigner.of(key, "example.de", "2027a"));
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}

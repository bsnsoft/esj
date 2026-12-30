package de.bsnsoft.esj.sign;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivateKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Holds every file of {@code conformance/signature} to the way it was made: the two invoices
 * are the only ones that were written, and the others are signed or changed from them here. Run
 * with {@code -Desj.sign.writeVectors=true} to write them.
 */
class VectorFilesTest {

    private static final Path DIRECTORY = Path.of("..", "conformance", "signature");

    /** The first test key of RFC 8032, section 7.1, which has been public since 2017. */
    private static final byte[] KEY = HexFormat.of().parseHex(
            "9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60");

    private static final Instant TIME = Instant.parse("2027-01-04T09:12:33Z");

    @Test
    void everyFileIsTheOneThatIsMadeHere() throws Exception {
        boolean write = Boolean.getBoolean("esj.sign.writeVectors");
        Map<String, byte[]> files = files();
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            Path path = DIRECTORY.resolve(file.getKey());
            if (write) {
                Files.write(path, file.getValue());
            }
            assertArrayEquals(file.getValue(), Files.readAllBytes(path), file.getKey());
        }
        try (Stream<Path> all = Files.list(DIRECTORY)) {
            assertEquals(files.size() + 2, all.filter(path -> path.toString().endsWith(".xml")
                    || path.toString().endsWith(".pem")).count(),
                    "a file nobody makes, beside the two invoices");
        }
    }

    private static Map<String, byte[]> files() throws Exception {
        Map<String, byte[]> files = new LinkedHashMap<>();
        byte[] ubl = Files.readAllBytes(DIRECTORY.resolve("invoice-ubl.xml"));
        String text = new String(ubl, StandardCharsets.UTF_8);
        byte[] pem = pem();
        files.put("throwaway-key.pem", pem);
        InvoiceSigner signer = signer("example.de", "2027a");

        byte[] signedUbl = signer.sign(ubl);
        String signed = new String(signedUbl, StandardCharsets.UTF_8);
        files.put("signed-ubl.xml", signedUbl);
        files.put("signed-cii.xml",
                signer.sign(Files.readAllBytes(DIRECTORY.resolve("invoice-cii.xml"))));
        files.put("signed-bom-crlf.xml", signer.sign(bytes("\uFEFF" + text.replace("\n", "\r\n"))));
        String declaration = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>";
        files.put("signed-no-declaration.xml",
                signer.sign(bytes(text.substring(declaration.length() + 1))));
        files.put("signed-idn.xml", signer("xn--mller-kva.example", "a--b").sign(ubl));
        files.put("signed-by-another.xml", signer("other.example", "k1").sign(ubl));

        String comment = signed.substring(signed.indexOf("<!--"), signed.indexOf("-->") + 3);
        files.put("moved.xml", bytes(signed.replace(comment + "\n", "\n" + comment)));
        files.put("changed-value.xml", bytes(once(signed, ">119<", ">919<")));
        files.put("changed-domain.xml", bytes(once(signed, "d=example.de;", "d=example.com;")));
        char last = comment.charAt(comment.length() - 7);
        files.put("changed-base64.xml", bytes(signed.replace(last + "== -->",
                (char) (last + 1) + "== -->")));
        files.put("changed-spacing.xml", bytes(once(signed, "; s=", ";  s=")));
        files.put("split.xml", bytes(once(signed, "; t=", " --><!-- t=")));
        files.put("two-signatures.xml", bytes(once(signed, comment, comment + comment)));
        files.put("behind-root.xml", bytes(text + comment + "\n"));
        files.put("in-instruction.xml", bytes(once(text, "?>", "?><?note " + comment + "?>")));
        files.put("version-2.xml", bytes(once(signed, "v=1; a=ed25519;", "v=2; k=2027a;")));
        files.put("other-algorithm.xml", bytes(once(signed, "a=ed25519;", "a=ml-dsa-44;")));

        // No signer of this format writes this one, so it is put together by hand.
        byte[] latin = text.replace("UTF-8", "ISO-8859-1").getBytes(StandardCharsets.ISO_8859_1);
        int at = Prolog.of(latin).insertAt();
        String signedText = SignatureComment.signedText("example.de", "2027a", TIME);
        byte[] latinComment = SignatureComment.comment(signedText, SignatureKeys.signature(
                key(), SignatureComment.signedBytes(signedText, latin, at, at)));
        String latinText = new String(latin, StandardCharsets.ISO_8859_1);
        files.put("latin-1.xml", (latinText.substring(0, at)
                + new String(latinComment, StandardCharsets.US_ASCII) + latinText.substring(at))
                .getBytes(StandardCharsets.ISO_8859_1));
        return files;
    }

    private static InvoiceSigner signer(String domain, String selector) {
        return InvoiceSigner.of(key(), domain, selector)
                .withClock(Clock.fixed(TIME, ZoneOffset.UTC));
    }

    private static PrivateKey key() {
        return SignatureKeys.read(new String(pem(), StandardCharsets.US_ASCII)).getPrivate();
    }

    private static byte[] pem() {
        byte[] encoded = HexFormat.of().parseHex("302e020100300506032b657004220420"
                + HexFormat.of().formatHex(KEY));
        return bytes("-----BEGIN PRIVATE KEY-----\n"
                + Base64.getEncoder().encodeToString(encoded)
                + "\n-----END PRIVATE KEY-----\n");
    }

    private static String once(String text, String from, String to) {
        int at = text.indexOf(from);
        assertEquals(true, at >= 0, from);
        return text.substring(0, at) + to + text.substring(at + from.length());
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}

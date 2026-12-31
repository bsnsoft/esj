package de.bsnsoft.esj.sign;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.Problem;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SignatureKeysTest {

    /** What {@code openssl genpkey -algorithm ed25519} wrote. */
    private static final String OPENSSL = """
            -----BEGIN PRIVATE KEY-----
            MC4CAQAwBQYDK2VwBCIEICDekvaAO+lO0aDBgPmFb0+Zjh1UgXaKYcNufugJ3RZ6
            -----END PRIVATE KEY-----
            """;

    @Test
    void theKeysOfTheStandardSignAsItSays() throws Exception {
        // RFC 8032, section 7.1, tests 1 and 2.
        String[][] vectors = {
            {"9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60",
                "d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a", "",
                "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc6"
                        + "1e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"},
            {"4ccd089b28ff96da9db6c346ec114e0f5b8a319f35aba624da8cf6ed4fb8a6fb",
                "3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c", "72",
                "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da085ac1e43e15996e45"
                        + "8f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00"}};
        for (String[] vector : vectors) {
            KeyPair pair = SignatureKeys.read(pem(vector[0]));
            byte[] message = HexFormat.of().parseHex(vector[2]);
            byte[] signature = SignatureKeys.signature(pair.getPrivate(), message);
            assertEquals(vector[3], HexFormat.of().formatHex(signature));
            assertEquals("v=ESJ1; k=ed25519; p=" + Base64.getEncoder().encodeToString(
                    HexFormat.of().parseHex(vector[1])), SignatureKeys.record(pair.getPublic(),
                    Optional.empty(), Optional.empty()));
            assertTrue(SignatureKeys.verifies(
                    SignatureKeys.publicKey(HexFormat.of().parseHex(vector[1])), message,
                    signature));
        }
    }

    @Test
    void aKeyComesBackFromItsFileAsItWasWritten() {
        KeyPair made = SignatureKeys.create();
        String file = SignatureKeys.write(made.getPrivate());
        KeyPair read = SignatureKeys.read(file);
        assertEquals(made.getPublic(), read.getPublic());
        assertEquals(file, SignatureKeys.write(read.getPrivate()));
        assertEquals(3, file.lines().count());
    }

    @Test
    void theFileIsTheOneOpensslWrites() {
        // The public key is what openssl pkey -pubout says of the same file.
        assertEquals("v=ESJ1; k=ed25519; p=T7/U86K7GogcfOgBhuFb3LsYxyVtYnXlsUuMSVe9NCY=",
                SignatureKeys.record(SignatureKeys.read(OPENSSL).getPublic(), Optional.empty(),
                        Optional.empty()));
        assertEquals(OPENSSL, SignatureKeys.write(SignatureKeys.read(OPENSSL).getPrivate()));
        // openssl puts text in front of a key it was asked to describe, and a file that went
        // through Windows has other line ends.
        assertEquals(OPENSSL, SignatureKeys.write(SignatureKeys.read("ED25519 Private-Key:\r\n"
                + OPENSSL.replace("\n", "\r\n")).getPrivate()));
    }

    @Test
    void whatIsNoSuchKeyIsRefusedWithoutBeingQuoted() throws Exception {
        String body = OPENSSL.lines().toList().get(1);
        KeyPairGenerator curve = KeyPairGenerator.getInstance("Ed448");
        String other = "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder().encodeToString(
                curve.generateKeyPair().getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----";
        for (String text : List.of("", "no key", body,
                OPENSSL.replace(body, body.substring(0, 40)),
                OPENSSL.replace(body, body.substring(1)),
                OPENSSL.replace("PRIVATE KEY", "ENCRYPTED PRIVATE KEY"),
                OPENSSL.replace("PRIVATE KEY", "EC PRIVATE KEY"),
                OPENSSL + OPENSSL, other)) {
            SignatureKeyException refused = assertThrows(SignatureKeyException.class,
                    () -> SignatureKeys.read(text), text);
            assertFalse(refused.getMessage().contains(body.substring(20, 30)), text);
            assertEquals(null, refused.getCause(), "a cause can quote the key");
            assertEquals(Problem.Kind.SETUP, refused.problem().kind());
        }
        assertThrows(SignatureKeyException.class,
                () -> SignatureKeys.write(curve.generateKeyPair().getPrivate()));
    }

    @Test
    void theRecordsAreWrittenAsTheCheckReadsThem() throws Exception {
        String record = SignatureKeys.record(Vectors.key().getPublic(),
                Optional.of(LocalDate.of(2027, 1, 1)), Optional.of(LocalDate.of(2028, 12, 31)));
        assertEquals("v=ESJ1; k=ed25519; p=11qYAYKxCrfVS/7TyWQHOg7hcvPapiMlrwIaaPcHURo=;"
                + " from=2027-01-01; to=2028-12-31", record);
        assertTrue(record.getBytes(StandardCharsets.US_ASCII).length < 256, "one string of a TXT");
        PublishedRecord read = PublishedRecord.read(record);
        assertEquals(Optional.of(LocalDate.of(2028, 12, 31)), read.day("to"));
        assertArrayEquals(new String[] {"2027a._esj.example.de", "_esj.example.de"}, new String[] {
            SignatureKeys.recordName("example.de", "2027a"),
            SignatureKeys.policyName("example.de")});
        assertEquals("v=ESJ1; all=2027-02-01", SignatureKeys.policy(LocalDate.of(2027, 2, 1)));
        assertThrows(IllegalArgumentException.class, () -> SignatureKeys.record(
                Vectors.key().getPublic(), Optional.of(LocalDate.of(2027, 1, 2)),
                Optional.of(LocalDate.of(2027, 1, 1))));
    }

    private static String pem(String seed) {
        return "-----BEGIN PRIVATE KEY-----\n" + Base64.getEncoder().encodeToString(
                HexFormat.of().parseHex("302e020100300506032b657004220420" + seed))
                + "\n-----END PRIVATE KEY-----\n";
    }
}

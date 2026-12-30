package de.bsnsoft.esj.sign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** Runs the published vectors, which name every case of the format. */
@SuppressWarnings("unchecked")
class SignatureVectorsTest {

    private static final List<Map<String, Object>> VECTORS =
            (List<Map<String, Object>>) Vectors.index().get("vectors");

    @TestFactory
    Stream<DynamicTest> everyVectorHasItsAnswer() {
        return VECTORS.stream().map(vector -> DynamicTest.dynamicTest((String) vector.get("name"),
                () -> answers(vector)));
    }

    private static void answers(Map<String, Object> vector) {
        Map<String, Object> records = (Map<String, Object>) vector.get("records");
        List<String> asked = new ArrayList<>();
        SignatureResult result = SignatureCheck.of(name -> {
            asked.add(name);
            assertTrue(records.containsKey(name), () -> "asked for " + name);
            Object published = records.get(name);
            if (published == null) {
                return DomainRecords.Answer.absent();
            }
            return "failed".equals(published) ? DomainRecords.Answer.failed("a test")
                    : DomainRecords.Answer.found((List<String>) published);
        }).check(Vectors.file((String) vector.get("file")),
                new SellerDomains((List<String>) vector.get("sellerDomains"),
                        (List<String>) vector.getOrDefault("unreadableAddresses", List.of())),
                Optional.of(LocalDate.parse((String) vector.get("invoiceDate"))),
                LocalDate.parse((String) vector.get("received")));

        Map<String, Object> expected = (Map<String, Object>) vector.get("expected");
        assertEquals(expected.get("status"), result.status().token(), result::message);
        assertEquals(expected.get("reason"), result.reason().name(), result::message);
        assertEquals(records.keySet(), new HashSet<>(asked), "the names that are asked for");
        assertEquals(asked.size(), records.size(), "each of them once");
    }

    @Test
    void everyReasonHasAVector() {
        Set<SignatureReason> covered = EnumSet.noneOf(SignatureReason.class);
        for (Map<String, Object> vector : VECTORS) {
            covered.add(SignatureReason.valueOf(
                    (String) ((Map<String, Object>) vector.get("expected")).get("reason")));
        }
        // A prolog no signer writes is a file no reader opens, and time is a caller's.
        assertEquals(EnumSet.of(SignatureReason.PROLOG, SignatureReason.OUT_OF_TIME),
                EnumSet.complementOf(EnumSet.copyOf(covered)));
    }

    @TestFactory
    Stream<DynamicTest> everyAddressHasItsDomain() {
        return ((List<Map<String, Object>>) Vectors.index().get("addresses")).stream()
                .map(entry -> DynamicTest.dynamicTest((String) entry.get("address"),
                        () -> assertEquals(Optional.ofNullable(entry.get("domain")),
                                DomainNames.ofAddress((String) entry.get("address")))));
    }

    @Test
    void theSignedBytesArePublished() throws Exception {
        Map<String, Object> published = (Map<String, Object>) Vectors.index().get("signedBytes");
        byte[] xml = Vectors.file((String) published.get("file"));
        Prolog.Comment comment = Prolog.of(xml).signatures().get(0);
        String text = SignatureComment.parse(comment.content(xml)).signed();
        assertEquals(published.get("text"), new String(SignatureComment.signedBytes(text, xml,
                comment.start(), comment.end()), StandardCharsets.US_ASCII));
    }

    @Test
    void theKeyIsTheOneTheRecordsPublish() {
        Map<String, Object> key = (Map<String, Object>) Vectors.index().get("key");
        assertEquals("v=ESJ1; k=ed25519; p=" + key.get("publicKey"),
                SignatureKeys.record(Vectors.key().getPublic(), Optional.empty(),
                        Optional.empty()));
    }
}

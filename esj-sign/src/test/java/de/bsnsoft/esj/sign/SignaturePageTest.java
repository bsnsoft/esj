package de.bsnsoft.esj.sign;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.json.EsjReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The Java of {@code docs/signature.md}, run with a DNS of this test in place of the machine's. */
class SignaturePageTest {

    @TempDir
    private Path directory;

    @Test
    void theSnippetSignsAndChecks() throws IOException {
        Path keyFile = Files.write(directory.resolve("key.pem"), Vectors.file("throwaway-key.pem"));
        Path xmlFile = Files.write(directory.resolve("a.xml"), Vectors.file("invoice-ubl.xml"));
        Path esjFile = Files.writeString(directory.resolve("a.esj.json"), """
                {"format": "EN16931-Semantic-JSON", "version": "1.0",
                 "semanticModel": "EN16931-1:2017+A1:2019/AC:2020",
                 "values": {"/BG-4/BG-6/BT-43": "billing@example.de"}}
                """, StandardCharsets.UTF_8);
        DomainRecords dns = name -> name.equals("2027a._esj.example.de")
                ? DomainRecords.Answer.found(List.of(SignatureKeys.record(
                        Vectors.key().getPublic(), Optional.empty(), Optional.empty())))
                : DomainRecords.Answer.absent();

        // docs/signature.md: In Java
        KeyPair key = SignatureKeys.read(Files.readString(keyFile));
        InvoiceSigner signer = InvoiceSigner.of(key.getPrivate(), "example.de", "2027a");
        byte[] signed = signer.sign(Files.readAllBytes(xmlFile));

        SemanticDocument invoice = EsjReader.strict().read(Files.readAllBytes(esjFile));
        SignatureResult result = SignatureCheck.of(dns)
                .check(signed, invoice, LocalDate.now());
        String line = result.status().token() + ": " + result.message();
        // end

        assertEquals("intact: example.de signed exactly these bytes", line);
        assertEquals("example.de", result.domain().orElseThrow());
    }
}

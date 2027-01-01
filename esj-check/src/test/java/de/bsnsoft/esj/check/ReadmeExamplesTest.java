package de.bsnsoft.esj.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import de.bsnsoft.esj.validate.Severity;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The snippet of <b>Checking an invoice</b> in {@code docs/java-api.md}. The lines between
 * the comment and the assertions are the snippet as the page prints it; a change to one is a
 * change to the other.
 */
class ReadmeExamplesTest {

    @TempDir
    Path directory;

    @Test
    void checkingAnInvoice() throws IOException {
        Path file = directory.resolve("invoice.pdf");
        Files.write(file, bytes("/conformance/pdf/factur-x.pdf"));
        PrintStream console = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            // docs/java-api.md: Checking an invoice
            InvoiceCheck check = InvoiceCheck.with(CheckOptions.defaults());
            try {
                CheckResult result = check.check(Files.readAllBytes(file));
                System.out.println(result.verdict().map(Enum::name).orElse("no verdict"));
                for (CheckReason reason : result.reasons()) {
                    System.out.println(reason.component() + ": " + reason.cause());
                }
                for (CheckFinding finding : result.findings()) {
                    if (finding.severity() == Severity.ERROR) {
                        System.out.println(finding.code() + ": " + finding.message());
                    }
                }
            } catch (InvoiceCheckException e) {
                System.out.println(e.reason() + ": " + e.getMessage());
            }
            // end
        } finally {
            System.setOut(console);
        }
        List<String> lines = printed.toString(StandardCharsets.UTF_8).lines().toList();
        assertEquals(List.of("VALID"), lines);
    }

    private static byte[] bytes(String resource) throws IOException {
        try (InputStream in = ReadmeExamplesTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is on the test class path");
            return in.readAllBytes();
        }
    }
}

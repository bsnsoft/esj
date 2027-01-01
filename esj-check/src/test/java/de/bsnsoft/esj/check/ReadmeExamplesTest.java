package de.bsnsoft.esj.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.imports.ImportNote;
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
 * The snippets of <b>Checking an invoice</b> in {@code docs/java-api.md}. The lines between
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

    @Test
    void theAnswerForThePersonWhoReceivedTheInvoice() throws IOException {
        Path invoice = directory.resolve("invoice.pdf");
        Files.write(invoice, bytes("/conformance/pdf/factur-x.pdf"));
        Path broken = directory.resolve("broken.xml");
        Files.writeString(broken, "<Invoice xmlns=\"urn:oasis:names:specification:ubl:"
                + "schema:xsd:Invoice-2\"><cbc:ID", StandardCharsets.UTF_8);

        assertEquals(List.of("Keine Auffälligkeiten"), answer(invoice));
        assertEquals(List.of("Berichtigung anfordern", "- Datei nicht lesbar: Die Datei ist"
                + " beschädigt oder unvollständig und lässt sich nicht lesen."), answer(broken));
        assertTrue(Files.readString(directory.resolve("answer.svg"), StandardCharsets.UTF_8)
                .contains("<title>Berichtigung anfordern (ESJ)</title>"));
    }

    @Test
    void theNotesOfTheReading() throws IOException {
        Path file = directory.resolve("invoice.xml");
        Files.write(file, bytes("/conformance/factur-x/extended-sub-lines.xml"));
        InvoiceCheck check = InvoiceCheck.with(CheckOptions.defaults());
        PrintStream console = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            // docs/java-api.md: Checking an invoice, what the reading noticed
            CheckResult result = check.check(Files.readAllBytes(file));
            for (ImportNote note : result.imported().notes()) {
                System.out.println(note.level() + " " + note.kind() + " at " + note.location());
            }
            // end
        } finally {
            System.setOut(console);
        }
        List<String> lines = printed.toString(StandardCharsets.UTF_8).lines().toList();
        assertEquals(2, lines.size(), String.join("\n", lines));
        for (String line : lines) {
            assertTrue(line.contains(" LINE_NOT_COUNTED at "), line);
        }
    }

    private List<String> answer(Path file) throws IOException {
        Path badgeFile = directory.resolve("answer.svg");
        PrintStream console = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            // docs/java-api.md: Checking an invoice, the answer
            InvoiceCheck check = InvoiceCheck.with(CheckOptions.defaults());
            Answer answer;
            try {
                answer = check.check(Files.readAllBytes(file)).answer();
            } catch (InvoiceCheckException e) {
                answer = e.answer();
            }
            System.out.println(answer.headline().in(AnswerLanguage.DE));
            for (AnswerPoint point : answer.points()) {
                System.out.println("- " + point.title().in(AnswerLanguage.DE) + ": "
                        + point.text().in(AnswerLanguage.DE));
            }
            Files.writeString(badgeFile,
                    Badge.svg(answer, AnswerLanguage.DE, Badge.Appearance.LIGHT));
            // end
        } finally {
            System.setOut(console);
        }
        return printed.toString(StandardCharsets.UTF_8).lines().toList();
    }

    private static byte[] bytes(String resource) throws IOException {
        try (InputStream in = ReadmeExamplesTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource + " is on the test class path");
            return in.readAllBytes();
        }
    }
}

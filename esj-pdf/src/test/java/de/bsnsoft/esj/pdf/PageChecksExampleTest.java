package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The hybrid invoices of {@code dist/pages}, which the packaging smoke test runs over, and the
 * snippet of <b>Does the page show the invoice</b> in {@code docs/java-api.md} over one of
 * them. The lines between the comment and the assertions are the snippet as the page prints
 * it; a change to one is a change to the other.
 */
class PageChecksExampleTest {

    @TempDir
    Path directory;

    @Test
    void doesThePageShowTheInvoice() throws IOException {
        Path pdfFile = directory.resolve("invoice.pdf");
        Path markedFile = directory.resolve("marked.pdf");
        Files.write(pdfFile, bytes("differs"));
        PrintStream console = System.out;
        java.io.ByteArrayOutputStream printed = new java.io.ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            // docs/java-api.md: Does the page show the invoice
            byte[] pdf = Files.readAllBytes(pdfFile);
            SemanticDocument invoice = PdfInvoiceImporter.importPdf(pdf).document();
            PageCheckReport pages = PageChecks.run(pdf, invoice);

            if (pages.status() == PageCheckReport.Status.MISMATCH) {
                for (PageFinding finding : pages.findings()) {
                    System.out.println(finding.code() + ": " + finding.message());
                }
            }
            for (PageCheck value : pages.values(PageCheck.Status.FOUND)) {
                PageOccurrence first = value.occurrences().get(0);
                System.out.println(value.kind().label() + " on page " + first.page() + ": " + first.text());
            }
            try (OutputStream copy = Files.newOutputStream(markedFile)) {
                MarkedCopy.write(pdf, pages, copy);
            }
            // end
        } finally {
            System.setOut(console);
        }
        List<String> lines = printed.toString(StandardCharsets.UTF_8).lines().toList();
        assertEquals("PAGE-IBAN-OTHER: the IBAN of the invoice, DE79 0000 0000 1234 5678 90, is"
                + " not in the text of the pages; the pages name another account,"
                + " DE89 3704 0044 0532 0130 00", lines.get(0));
        assertTrue(lines.contains("invoice number on page 1: 123456XX"), lines.toString());
        assertTrue(lines.contains("VAT rate on page 1: 7 %"), lines.toString());
        assertTrue(Files.size(markedFile) > 0);
    }

    /** Every kind of font says the same: each value is on each of the six pages. */
    @Test
    void aValueIsFoundInEveryKindOfFont() throws IOException {
        PageCheckReport report = report("fonts");
        assertEquals(PageCheckReport.Status.MATCH, report.status(), report.findings().toString());
        assertEquals(9, report.values().size());
        for (PageCheck value : report.values()) {
            Set<Integer> pages = value.occurrences().stream().map(PageOccurrence::page)
                    .collect(Collectors.toSet());
            assertEquals(Set.of(1, 2, 3, 4, 5, 6), pages, value.kind().label());
        }
    }

    @ParameterizedTest
    @CsvSource({"no-unicode, UNREADABLE_TEXT", "scan, NO_TEXT"})
    void aPageThatSaysNothingIsNotCompared(String name, PageCheck.Reason reason)
            throws IOException {
        PageCheckReport report = report(name);
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(reason, report.reason().orElseThrow());
        assertEquals(report.values(), report.values(PageCheck.Status.NOT_COMPARED));
    }

    private static PageCheckReport report(String name) throws IOException {
        byte[] pdf = bytes(name);
        return PageChecks.run(pdf, PdfInvoiceImporter.importPdf(pdf).document());
    }

    private static byte[] bytes(String name) throws IOException {
        try (InputStream in = PageChecksExampleTest.class
                .getResourceAsStream("/dist/pages/" + name + ".pdf")) {
            assertNotNull(in, "dist/pages/" + name + ".pdf is on the test classpath");
            return in.readAllBytes();
        }
    }
}

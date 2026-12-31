package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.validate.Severity;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What a page check says about a page, and where on the page it saw what it says. */
class PageChecksTest {

    private static final String IBAN = "/BG-16/BG-17/0/BT-84";
    private static final String GROSS = "/BG-22/BT-112";
    private static final String DUE = "/BG-22/BT-115";
    private static final String GOOD = "DE75512108001245126199";
    private static final String OTHER = "DE89370400440532013000";

    private static final SemanticDocument INVOICE = PageFiles.invoice(
            "/BT-1", "R-17", "/BT-2", "2026-12-30", IBAN, GOOD, "/BG-22/BT-109", "100.00",
            "/BG-22/BT-110", "19.00", GROSS, "119.00", "/BG-22/BT-115", "119.00",
            "/BG-23/0/BT-117", "19.00", "/BG-23/0/BT-119", "19");

    private static PageFiles wholeInvoice() {
        return PageFiles.page().text(50, 760, "Rechnung R-17 vom 30.12.2026")
                .text(50, 700, "Netto 100,00 EUR").text(50, 685, "USt 19 % 19,00 EUR")
                .text(50, 670, "Brutto 119,00 EUR")
                .text(50, 100, "IBAN DE75 5121 0800 1245 1261 99");
    }

    @Test
    void everyValueOnThePageIsAMatch() {
        PageCheckReport report = PageChecks.run(wholeInvoice().save(), INVOICE);
        assertEquals(PageCheckReport.Status.MATCH, report.status(), report::toString);
        assertTrue(report.findings().isEmpty());
        assertTrue(report.reason().isEmpty());
        assertEquals(1, report.pages());
        assertEquals(1, report.pagesRead());
        assertEquals(List.of("iban", "invoice-number", "invoice-date", "net-total",
                "gross-total", "amount-due", "vat-total", "vat-rate"),
                report.values().stream().map(value -> value.kind().id()).toList());
        PageCheck iban = report.values().get(0);
        assertEquals("DE75 5121 0800 1245 1261 99", iban.occurrences().get(0).text());
        assertEquals("/BG-16/BG-17/0/BT-84", iban.path().toString());
    }

    @Test
    void anAmountThatDiffersIsNamed() {
        SemanticDocument invoice = PageFiles.invoice("/BT-1", "R-17", GROSS, "1190.00");
        PageCheckReport report = PageChecks.run(wholeInvoice().save(), invoice);
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
        PageFinding finding = report.findings().get(0);
        assertEquals(PageFinding.VALUE_MISSING, finding.code());
        assertEquals(Severity.WARNING, finding.severity());
        assertEquals(GROSS, finding.path().orElseThrow().toString());
        assertEquals("the total with VAT 1190.00 is not in the text of the pages",
                finding.message());
        assertEquals("WARNING PAGE-VALUE-MISSING: " + finding.message(), finding.toString());
    }

    /** An invoice may state anything, and a line of a report shows it without failing. */
    @Test
    void whateverAnInvoiceStatesCanBeShown() {
        List<String> odd = List.of("", " ", "\u200b", "1234567890", "DE75512108001245126198",
                "DE75-5121-0800-1245-1261-99", "IBAN DE75512108001245126199",
                "DE75\u200b512108001245126199", "\u202eDE75", "\u0007\n\t", "\ud83d\ude00", "1E5",
                "1E999999999", "-", "x".repeat(300), "2026-02-30");
        for (PageCheck.Kind kind : PageCheck.Kind.values()) {
            for (String value : odd) {
                String shown = new PageCheck(kind, SemanticPath.of("/BT-1"), value,
                        PageCheck.Status.MISSING, Optional.empty(), 0, List.of(), List.of())
                        .shownValue();
                assertFalse(shown.chars().anyMatch(Character::isISOControl), shown);
            }
        }
        PageCheckReport report = PageChecks.run(wholeInvoice().save(), PageFiles.invoice(IBAN,
                "DE75-5121-0800-1245-1261-99", "/BT-1", "R-17"));
        assertEquals("INFO PAGE-NOT-COMPARED: the IBAN of the invoice, DE75-5121-0800-1245-1261-99,"
                + " was not compared with the pages: it is no IBAN; the pages name DE75 5121 0800"
                + " 1245 1261 99", report.findings().get(0).toString());
    }

    // ---- account numbers -----------------------------------------------------------------

    @Test
    void anotherAccountOnThePageIsTheStrongestWarning() {
        byte[] pdf = PageFiles.page().text(50, 700, "IBAN: DE89 3704 0044 0532 0130 00").save();
        PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice(IBAN, GOOD));
        PageCheck check = report.values().get(0);
        assertEquals(PageCheck.Status.MISSING, check.status());
        assertEquals(List.of(OTHER), check.otherIbans());
        assertEquals(PageFinding.IBAN_OTHER, report.findings().get(0).code());
        assertEquals("the IBAN of the invoice, DE75 5121 0800 1245 1261 99, is not in the text"
                + " of the pages; the pages name another account, DE89 3704 0044 0532 0130 00",
                report.findings().get(0).message());
    }

    /** Whoever pays by the page has to choose between the two, so both are named. */
    @Test
    void aSecondAccountBesideTheRightOneIsNamedAndNoFinding() {
        byte[] pdf = PageFiles.page().text(50, 700, "DE89 3704 0044 0532 0130 00")
                .text(50, 680, "DE75 5121 0800 1245 1261 99").save();
        PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice(IBAN, GOOD));
        assertEquals(PageCheckReport.Status.MATCH, report.status());
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        assertEquals(List.of(OTHER), report.values().get(0).otherIbans());
        assertTrue(report.findings().isEmpty());
    }

    /** What was read is an observation, whatever else could not be read. */
    @Test
    void anotherAccountCountsAlsoWhereAPageWasNotRead() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17 119,00 IBAN: " + OTHER)
                .next().picture(0, 0, 595, 842).next().picture(0, 0, 595, 842).save();
        PageCheckReport report = PageChecks.run(pdf,
                PageFiles.invoice("/BT-1", "R-17", IBAN, GOOD, GROSS, "1190.00"));
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
        PageCheck iban = report.values().get(0);
        assertEquals(PageCheck.Status.MISSING, iban.status());
        assertEquals(List.of(OTHER), iban.otherIbans());
        assertEquals(List.of("WARNING PAGE-IBAN-OTHER: the IBAN of the invoice, DE75 5121 0800"
                + " 1245 1261 99, is not in the text of the pages; the pages name another"
                + " account, DE89 3704 0044 0532 0130 00; pages 2 and 3 show something and carry"
                + " no text",
                "INFO PAGE-NOT-COMPARED: the total with VAT 1190.00 was not compared with the pages:"
                        + " pages 2 and 3 show something and carry no text"),
                report.findings().stream().map(PageFinding::toString).toList());
        // The amount may stand in the pictures, and no other amount is held against it.
        assertEquals(PageCheck.Reason.NO_TEXT, report.values().get(2).reason().orElseThrow());
    }

    @Test
    void aWrongDigitIsNoOtherAccount() {
        byte[] pdf = PageFiles.page().text(50, 700, "DE75 5121 0800 1245 1261 98").save();
        PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice(IBAN, GOOD));
        assertEquals(PageFinding.IBAN_MISSING, report.findings().get(0).code());
        assertTrue(report.values().get(0).otherIbans().isEmpty());
    }

    @Test
    void theAccountOfTheBuyerIsNoOtherAccount() {
        byte[] pdf = PageFiles.page().text(50, 700, "Wir buchen ab von " + OTHER).save();
        PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice(IBAN, GOOD,
                "/BG-16/BG-19/BT-91", OTHER));
        assertEquals(PageFinding.IBAN_MISSING, report.findings().get(0).code());
    }

    @Test
    void everyAccountOfTheInvoiceIsLookedFor() {
        byte[] pdf = PageFiles.page().text(50, 700, GOOD).save();
        PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice(IBAN, GOOD,
                "/BG-16/BG-17/1/BT-84", OTHER));
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        assertEquals(PageCheck.Status.MISSING, report.values().get(1).status());
        assertEquals(PageFinding.IBAN_MISSING, report.findings().get(0).code());
    }

    /** Where the text names an account of the invoice, the other one is in no picture. */
    @ParameterizedTest
    @ValueSource(strings = {"/BG-16/BG-17/1/BT-84", "/BG-16/BG-19/BT-91"})
    void anAccountBesideAnotherOfTheInvoiceIsInNoPicture(String path) {
        for (PageFiles page : List.of(PageFiles.page().picture(50, 780, 100, 30),
                PageFiles.page().next().picture(0, 0, 595, 842).text(50, 700, "PAID").next())) {
            byte[] pdf = page.text(50, 700, OTHER).save();
            PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice(IBAN, GOOD, path,
                    OTHER));
            assertEquals(PageCheckReport.Status.MISMATCH, report.status(), report::toString);
            assertEquals("WARNING PAGE-IBAN-MISSING: the IBAN of the invoice, DE75 5121 0800 1245"
                    + " 1261 99, is not in the text of the pages; the pages name DE89 3704 0044"
                    + " 0532 0130 00 of the invoice", report.findings().get(0).toString());
            assertTrue(report.values().get(0).otherIbans().isEmpty());
        }
        // Where the text itself was not read in full, it may stand there.
        byte[] pdf = PageFiles.page().text(50, 700, OTHER).next().next().text(50, 700, "x")
                .next().save();
        assertEquals(PageCheck.Reason.BOUND, PageChecks.run(pdf, PageFiles.invoice(IBAN, GOOD,
                path, OTHER), PageCheckOptions.defaults().withMaxPages(1)).values().get(0)
                .reason().orElseThrow());
    }

    /** Nobody may take it for a match, whatever the reason. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            DE75512108001245126199 | in-a-picture
            1234567                | not-an-iban
            DE75512108001245126198 | not-an-iban
            """)
    void anAccountThatWasNotComparedIsNoMatch(String account, String reason) {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17 19").picture(50, 780, 100, 30).save();
        PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice("/BT-1", "R-17", IBAN,
                account));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(reason, report.reason().orElseThrow().id());
        assertEquals(IBAN, report.findings().get(0).path().orElseThrow().toString());
        assertEquals(PageFinding.NOT_COMPARED, report.findings().get(0).code());
        // A rate without its sign is told as well, and takes nothing back.
        report = PageChecks.run(pdf, PageFiles.invoice("/BT-1", "R-17", "/BG-23/0/BT-119",
                "19"));
        assertEquals(PageCheckReport.Status.MATCH, report.status());
        assertTrue(report.reason().isEmpty());
        assertEquals(List.of("INFO PAGE-NOT-COMPARED: the VAT rate 19 % was not compared with the"
                + " pages: the number stands on a page without a percent sign beside it"),
                report.findings().stream().map(PageFinding::toString).toList());
    }

    /** The page may ask for a thousand more than the invoice does. */
    @Test
    void anAmountToPayThatWasNotComparedIsNoMatch() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17 Total 1 336,90 EUR").save();
        for (String path : List.of(GROSS, DUE)) {
            PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice("/BT-1", "R-17",
                    path, "336.90"));
            assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
            assertEquals(PageCheck.Reason.NUMBER_BEFORE, report.reason().orElseThrow());
            assertEquals(PageCheckReport.Status.MATCH, PageChecks.run(pdf,
                    PageFiles.invoice("/BT-1", "R-17", path, "1336.90")).status());
        }
        // Nobody pays the total without VAT. The finding tells of it.
        PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice("/BT-1", "R-17",
                "/BG-22/BT-109", "336.90"));
        assertEquals(PageCheckReport.Status.MATCH, report.status());
        assertEquals(1, report.findings().size());
    }

    /** What nobody looked for is no match, although all the others are on the page. */
    @Test
    void anAccountPastTheBoundIsNoMatch() {
        SemanticDocument.Builder invoice = SemanticDocument.builder();
        byte[] pdf = PageFiles.page().text(50, 700, GOOD).save();
        for (int i = 0; i < 50; i++) {
            invoice.put("/BG-16/BG-17/" + i + "/BT-84", GOOD);
        }
        assertEquals(PageCheckReport.Status.MATCH,
                PageChecks.run(pdf, invoice.build()).status());
        PageCheckReport report = PageChecks.run(pdf,
                invoice.put("/BG-16/BG-17/50/BT-84", OTHER).build());
        assertEquals(50, report.values(PageCheck.Status.FOUND).size());
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
        assertEquals("the invoice states more than 50 values to look for",
                report.detail().orElseThrow());
    }

    @Test
    void anAccountInTheCellsOfATableIsFound() {
        PageFiles page = PageFiles.page();
        String[] cells = {"DE75", "5121", "0800", "1245", "1261", "99"};
        for (int i = 0; i < cells.length; i++) {
            page.text(50 + 60 * i, 700, cells[i]);
        }
        PageCheck check = PageFiles.check(page.save(), IBAN, GOOD);
        assertEquals(PageCheck.Status.FOUND, check.status());
        assertEquals(6, check.occurrences().get(0).boxes().size());
        assertEquals("DE75 5121 0800 1245 1261 99", check.occurrences().get(0).text());
    }

    @Test
    void anAccountBrokenOverTwoLinesIsFoundInTheOrderItWasWritten() {
        // A narrow column with another one beside it: line by line it cannot be read.
        byte[] pdf = PageFiles.page().text(50, 700, "DE75 5121 0800").text(50, 688,
                "1245 1261 99").text(300, 700, "Steuernummer").text(300, 688, "Amtsgericht")
                .save();
        PageCheck check = PageFiles.check(pdf, IBAN, GOOD);
        assertEquals(PageCheck.Status.FOUND, check.status());
        assertEquals(2, check.occurrences().get(0).boxes().size());
    }

    @Test
    void anAccountInBoxesOfOneDigitDrawnInAnyOrderIsFound() {
        PageFiles page = PageFiles.page();
        for (int i = GOOD.length() - 1; i >= 0; i--) {
            page.text(50 + 18 * i, 700, GOOD.substring(i, i + 1));
        }
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(page.save(), IBAN, GOOD).status());
    }

    // ---- how text is put on a page -------------------------------------------------------

    @Test
    void glyphsPlacedOneByOneAreFound() {
        PageFiles page = PageFiles.page();
        double x = 50;
        for (char c : "119,00".toCharArray()) {
            page.text(x, 700, String.valueOf(c));
            x += c == ',' ? 2.78 : 5.56;
        }
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(page.save(), GROSS, "119.00")
                .status());
    }

    /** Letters set apart are one word, by whichever of the two ways a program has for it. */
    @ParameterizedTest
    @ValueSource(strings = {
        "3 Tc (R-17 vom 30.12.2026 119,00) Tj",
        "3 Tc (R-) Tj (17 vom 30.12.2026) Tj 200 0 Td (119,00) Tj",
        "3 Tc [(R-17 v) 20 (om 30.12.2026) -900 (119,00)] TJ",
        "50 Tz 6 Tc (R-17 vom 30.12.2026 119,00) Tj",
        "[(R) -300 (-) -300 (1) -300 (7) -300 ( ) -300 (3) -300 (0) -300 (.) -300 (1) -300 (2)"
                + " -300 (.) -300 (2) -300 (0) -300 (2) -300 (6)] TJ 0 -20 Td"
                + " [(1) -301 (1) -299 (9) -300 (,) -300 (0) -300 (0)] TJ",
        "[(R) -300 (-) -300 (1) -300 (7) -900 (3) -300 (0) -300 (.) -300 (1) -300 (2) -300 (.)"
                + " -300 (2) -300 (0) -300 (2) -300 (6) -900 (1) -300 (1) -300 (9) -300 (,)"
                + " -300 (0) -300 (0)] TJ"})
    void lettersSetApartAreNoWords(String shown) {
        PageCheckReport report = PageChecks.run(PageFiles.page()
                .draw("BT /F1 10 Tf 50 700 Td " + shown + " ET").save(),
                PageFiles.invoice("/BT-1", "R-17", "/BT-2", "2026-12-30", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.MATCH, report.status(), report::toString);
        // And a space between two numbers stays one.
        assertEquals(PageCheck.Reason.NUMBER_BEFORE, PageFiles.check(PageFiles.page()
                .draw("BT /F1 10 Tf 3 Tc 50 700 Td (1 119,00) Tj ET").save(), GROSS, "119.00")
                .reason().orElseThrow());
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(PageFiles.page()
                .draw("BT /F1 10 Tf 3 Tc 50 700 Td (1 119,00) Tj ET").save(), GROSS, "1119.00")
                .status());
    }

    @Test
    void theShowOperatorsAllMoveThePen() {
        PageFiles page = PageFiles.page()
                .draw("BT /F1 10 Tf 50 700 Td [<31> 20 <31> -30 <39> <2C3030>] TJ ET")
                .draw("BT /F1 10 Tf 12 TL 50 650 Td <582D> Tj T* <52> Tj <2D3137> Tj ET")
                .draw("BT /F1 10 Tf 14 TL 50 600 Td (vom) ' 0 0 (30.12.2026) \" ET");
        PageCheckReport report = PageChecks.run(page.save(), PageFiles.invoice(GROSS, "119.00",
                "/BT-1", "R-17", "/BT-2", "2026-12-30"));
        assertEquals(PageCheckReport.Status.MATCH, report.status(), report::toString);
        PageBox number = report.values().get(0).occurrences().get(0).boxes().get(0);
        assertEquals(638, number.bottom() + 2.2, 0.01, "one leading below 650");
    }

    @Test
    void letterheadsAndStampsAreRead() {
        PageFiles page = PageFiles.page();
        COSStream inner = page.form(PageFiles.line(50, 40, 10, GOOD));
        COSStream outer = page.form("q 1 0 0 1 0 60 cm /Inner Do Q");
        COSDictionary xobjects = new COSDictionary();
        xobjects.setItem(COSName.getPDFName("Inner"), inner);
        COSDictionary resources = new COSDictionary();
        resources.setItem(COSName.XOBJECT, xobjects);
        COSDictionary fonts = new COSDictionary();
        fonts.setItem(COSName.getPDFName("F1"), PageFiles.helvetica());
        resources.setItem(COSName.FONT, fonts);
        outer.setItem(COSName.RESOURCES, resources);
        inner.setItem(COSName.RESOURCES, resources);
        page.resource(COSName.XOBJECT, "Letterhead", outer).draw("/Letterhead Do")
                .annotation("FreeText", 300, 500, "R-17", 4)
                .annotation("Widget", 300, 400, "119,00", 4);
        PageCheckReport report = PageChecks.run(page.save(), PageFiles.invoice(IBAN, GOOD,
                "/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.MATCH, report.status(), report::toString);
        PageBox iban = report.values().get(0).occurrences().get(0).boxes().get(0);
        assertEquals(100, iban.bottom() + 2.2, 0.01);
        PageBox stamp = report.values().get(1).occurrences().get(0).boxes().get(0);
        assertEquals(302, stamp.left(), 0.01);
        assertEquals(504, stamp.bottom() + 2.2, 0.01);
    }

    @Test
    void theBoxesAreThoseOfTheText() {
        byte[] pdf = PageFiles.page().draw(PageFiles.line(100, 500, 20, "119,00")).save();
        PageBox box = PageFiles.check(pdf, GROSS, "119.00").occurrences().get(0).boxes().get(0);
        assertEquals(100, box.left(), 0.01);
        // Five digits of 556 and a comma of 278 thousandths.
        assertEquals(100 + 20 * (5 * 0.556 + 0.278), box.right(), 0.02);
        assertEquals(500 - 4.4, box.bottom(), 0.01);
        assertEquals(500 + 15.2, box.top(), 0.01);
    }

    @ParameterizedTest
    @CsvSource({"0, 1 0 0 1 100 500", "90, 0 1 -1 0 100 500", "180, -1 0 0 -1 100 500",
        "270, 0 -1 1 0 100 500", "0, 0.866 0.5 -0.5 0.866 100 500"})
    void textRunsInAnyDirection(int rotation, String matrix) {
        byte[] pdf = PageFiles.page().entry(COSName.ROTATE, COSInteger.get(rotation))
                .draw("BT /F1 10 Tf " + matrix + " Tm (Summe) Tj 40 0 Td (119,) Tj 19.46 0 Td"
                        + " (00) Tj ET").save();
        PageCheck check = PageFiles.check(pdf, GROSS, "119.00");
        assertEquals(PageCheck.Status.FOUND, check.status());
        PageBox box = check.occurrences().get(0).boxes().get(0);
        assertTrue(box.left() < box.right() && box.bottom() < box.top(), box::toString);
    }

    @Test
    void linesOfTurnedTextAreReadLineByLine() {
        // Drawn column by column on a page that is turned: only the lines make sense.
        PageFiles page = PageFiles.page().entry(COSName.ROTATE, COSInteger.get(90));
        for (int i = GOOD.length() - 1; i >= 0; i--) {
            page.draw("BT /F1 10 Tf 0 1 -1 0 300 " + (100 + 12 * i) + " Tm ("
                    + GOOD.charAt(i) + ") Tj ET");
        }
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(page.save(), IBAN, GOOD).status());
    }

    @Test
    void boldByDrawingTwiceIsReadOnce() {
        PageFiles page = PageFiles.page();
        for (int i = 0; i < GOOD.length(); i++) {
            page.text(50 + 9 * i, 700, GOOD.substring(i, i + 1));
            page.text(50.3 + 9 * i, 700, GOOD.substring(i, i + 1));
        }
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(page.save(), IBAN, GOOD).status());
    }

    @Test
    void anInlineImageIsSkipped() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17")
                .draw("q BI /W 2 /H 2 /BPC 8 /CS /G ID \u0001 EI\u0002\u0003 EI Q")
                .text(50, 600, "119,00").save();
        assertEquals(PageCheckReport.Status.MATCH, PageChecks.run(pdf,
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00")).status());
    }

    // ---- what nobody sees ----------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
        "BT 3 Tr /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "BT /F1 0.5 Tf 50 700 Td (119,00) Tj ET",
        "q 0.05 0 0 0.05 0 0 cm BT /F1 10 Tf 500 700 Td (119,00) Tj ET Q",
        "BT /F1 10 Tf 700 700 Td (119,00) Tj ET",
        "BT /F1 10 Tf 50 -700 Td (119,00) Tj ET",
        "/Clear gs BT /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "/OC /Hidden BDC BT /F1 10 Tf 50 700 Td (119,00) Tj ET EMC",
        "BT /F1 10 Tf 0 Tz 50 700 Td (119,00) Tj ET",
        "BT /F1 10 Tf 5 Tz 50 700 Td (119,00) Tj ET",
        "q 0.09 0 0 1 0 0 cm BT /F1 10 Tf 500 700 Td (119,00) Tj ET Q",
        "/Cut Do", "/Nothing Do", "/Outer Do", "q 1 0 0 1 0 200 cm /Whole Do Q",
        "BT /F3 10 Tf 50 700 Td (119,00) Tj ET"})
    void textNobodySeesDoesNotCount(String drawn) {
        PageFiles page = PageFiles.page().text(50, 750, "Rechnung").draw(drawn);
        forms(page);
        page.font("F3", drawings(page, "space"));
        COSDictionary clear = new COSDictionary();
        clear.setItem(COSName.CA_NS, new COSFloat(0));
        page.resource(COSName.EXT_G_STATE, "Clear", clear);
        layer(page, "Hidden", true);
        PageCheck check = PageFiles.check(page.save(), GROSS, "119.00");
        assertEquals(PageCheck.Status.MISSING, check.status());
        assertEquals(PageCheck.Reason.INVISIBLE, check.reason().orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "BT 1 Tr /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "BT 2 Tr /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "q BT 7 Tr /F1 10 Tf 50 700 Td (119,00) Tj ET 0 0 595 842 re f Q",
        "/OC /Shown BDC BT /F1 10 Tf 50 700 Td (119,00) Tj ET EMC",
        "/OC /Hidden BDC /Span <</MCID 0>> BDC EMC EMC BT /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "q /Clear gs Q BT /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "BT /F1 10 Tf 10 Tz 50 700 Td (119,00) Tj ET",
        "BT /F1 1 Tf 50 700 Td (119,00) Tj ET",
        "/Whole Do", "q 1 0 0 1 0 -650 cm /Whole Do Q", "q 0 1 -1 0 770 0 cm /Whole Do Q",
        "BT /F3 10 Tf 50 700 Td (119,00) Tj ET"})
    void textSomebodySeesDoes(String drawn) {
        PageFiles page = PageFiles.page().draw(drawn);
        forms(page);
        page.font("F3", drawings(page, "one", "nine", "comma", "zero"));
        COSDictionary clear = new COSDictionary();
        clear.setItem(COSName.CA_NS, new COSFloat(0));
        page.resource(COSName.EXT_G_STATE, "Clear", clear);
        layer(page, "Hidden", true);
        layer(page, "Shown", false);
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(page.save(), GROSS, "119.00")
                .status());
    }

    /** Adds forms that draw the same line and differ in the box they are cut off by. */
    private static void forms(PageFiles page) {
        form(page, "Whole", "BT /F1 10 Tf 50 700 Td (119,00) Tj ET", 690, 720);
        form(page, "Cut", "BT /F1 10 Tf 50 700 Td (119,00) Tj ET", 0, 690);
        form(page, "Nothing", "BT /F1 10 Tf 50 700 Td (119,00) Tj ET", 0, 0);
        form(page, "Outer", "/Whole Do", 0, 100);
    }

    private static void form(PageFiles page, String name, String operators, double bottom,
                             double top) {
        COSStream form = page.form(operators);
        form.setItem(COSName.BBOX, PageFiles.box(0, bottom, 595, top));
        page.resource(COSName.XOBJECT, name, form);
    }

    private static COSDictionary drawings(PageFiles page, String... names) {
        COSDictionary font = new COSDictionary();
        font.setItem(COSName.TYPE, COSName.FONT);
        font.setItem(COSName.SUBTYPE, COSName.getPDFName("Type3"));
        font.setItem(COSName.FONT_MATRIX, PageFiles.box(0.001, 0, 0, 0.001, 0, 0));
        font.setItem(COSName.FONT_BBOX, PageFiles.box(0, 0, 0, 0));
        font.setItem(COSName.FIRST_CHAR, COSInteger.get(32));
        COSArray widths = new COSArray();
        for (int i = 32; i < 127; i++) {
            widths.add(COSInteger.get(500));
        }
        font.setItem(COSName.WIDTHS, widths);
        font.setItem(COSName.ENCODING, COSName.WIN_ANSI_ENCODING);
        font.setItem(COSName.CHAR_PROCS, page.drawings("0 0 400 700 re f", names));
        return font;
    }

    private static void layer(PageFiles page, String name, boolean off) {
        COSDictionary layer = new COSDictionary();
        layer.setItem(COSName.TYPE, COSName.getPDFName("OCG"));
        layer.setString(COSName.NAME, name);
        page.resource(COSName.PROPERTIES, name, layer);
        COSDictionary catalog = page.document().getDocumentCatalog().getCOSObject();
        COSDictionary properties = catalog.getCOSDictionary(COSName.OCPROPERTIES);
        if (properties == null) {
            properties = new COSDictionary();
            properties.setItem(COSName.getPDFName("OCGs"), new COSArray());
            COSDictionary state = new COSDictionary();
            state.setItem(COSName.OFF, new COSArray());
            properties.setItem(COSName.D, state);
            catalog.setItem(COSName.OCPROPERTIES, properties);
        }
        // Referred to and not repeated: a layer is the object it is.
        COSObject reference = new COSObject(layer);
        page.resource(COSName.PROPERTIES, name, reference);
        properties.getCOSArray(COSName.getPDFName("OCGs")).add(reference);
        if (off) {
            properties.getCOSDictionary(COSName.D).getCOSArray(COSName.OFF).add(reference);
        }
    }

    /** Text may be bound to a group of layers, and to an expression over them. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            AnyOn  | On Off | true
            AnyOn  | Off    | false
            AllOn  | On Off | false
            AllOn  | On     | true
            AnyOff | On Off | true
            AnyOff | On     | false
            AllOff | On Off | false
            AllOff | Off    | true
            None   | On Off | true
            AllOn  |        | true
            VE     | (Not Off)              | true
            VE     | (Not On)               | false
            VE     | (And On Off)           | false
            VE     | (And On (Not Off))     | true
            VE     | (Or Off (Or Off On))   | true
            VE     | (Or Off (Not On))      | false
            VE     | (Not On Off)           | true
            VE     | (Xor Off Off)          | true
            VE     | (And)                  | true
            VE     | (And Off 1)            | true
            """)
    void aGroupOfLayersShowsWhatItSays(String policy, String layers, boolean shown) {
        PageFiles page = PageFiles.page().text(50, 750, "Rechnung")
                .draw("/OC /Group BDC " + PageFiles.line(50, 700, 10, "119,00") + " EMC");
        layer(page, "On", false);
        layer(page, "Off", true);
        COSDictionary group = new COSDictionary();
        group.setItem(COSName.TYPE, COSName.getPDFName("OCMD"));
        String[] words = layers == null ? new String[0] : layers.replace("(", "( ")
                .replace(")", " )").split(" ");
        Deque<COSArray> open = new ArrayDeque<>(List.of(new COSArray()));
        for (String word : words) {
            switch (word) {
                case "(" -> open.push(new COSArray());
                case ")" -> {
                    COSArray inner = open.pop();
                    open.peek().add(inner);
                }
                case "On", "Off" -> open.peek().add(page.document().getPage(0).getCOSObject()
                        .getCOSDictionary(COSName.RESOURCES).getCOSDictionary(COSName.PROPERTIES)
                        .getItem(COSName.getPDFName(word)));
                case "1" -> open.peek().add(COSInteger.ONE);
                default -> open.peek().add(COSName.getPDFName(word));
            }
        }
        if (policy.equals("VE")) {
            group.setItem(COSName.getPDFName("VE"), open.peek().get(0));
        } else {
            group.setItem(COSName.P, COSName.getPDFName(policy));
            group.setItem(COSName.getPDFName("OCGs"), open.peek());
        }
        PageCheck check = PageFiles.check(page.resource(COSName.PROPERTIES, "Group", group)
                .save(), GROSS, "119.00");
        assertEquals(shown ? PageCheck.Status.FOUND : PageCheck.Status.MISSING, check.status());
    }

    /** An expression that nests or repeats without end hides nothing, and takes no time. */
    @Test
    void anExpressionWithoutEndHidesNothing() {
        PageFiles page = PageFiles.page()
                .draw("/OC /Group BDC " + PageFiles.line(50, 700, 10, "119,00") + " EMC");
        layer(page, "Off", true);
        COSBase inner = page.document().getPage(0).getCOSObject().getCOSDictionary(
                COSName.RESOURCES).getCOSDictionary(COSName.PROPERTIES)
                .getItem(COSName.getPDFName("Off"));
        for (int i = 0; i < 25; i++) {
            COSArray twice = new COSArray();
            twice.add(COSName.getPDFName("And"));
            twice.add(inner);
            twice.add(inner);
            inner = new COSObject(twice);
        }
        COSDictionary group = new COSDictionary();
        group.setItem(COSName.TYPE, COSName.getPDFName("OCMD"));
        group.setItem(COSName.getPDFName("VE"), inner);
        byte[] pdf = page.resource(COSName.PROPERTIES, "Group", group).savePlain();
        assertEquals(PageCheck.Status.FOUND, assertTimeout(Duration.ofSeconds(5),
                () -> PageFiles.check(pdf, GROSS, "119.00")).status());
    }

    /** The document lists it, so it is a layer, whether or not it says so itself. */
    @Test
    void aLayerWithoutATypeIsOne() {
        PageFiles page = PageFiles.page().text(50, 750, "Rechnung")
                .draw("/OC /Hidden BDC " + PageFiles.line(50, 700, 10, "119,00") + " EMC");
        layer(page, "Hidden", true);
        page.document().getPage(0).getCOSObject().getCOSDictionary(COSName.RESOURCES)
                .getCOSDictionary(COSName.PROPERTIES)
                .getCOSDictionary(COSName.getPDFName("Hidden")).removeItem(COSName.TYPE);
        assertEquals(PageCheck.Reason.INVISIBLE, PageFiles.check(page.save(), GROSS, "119.00")
                .reason().orElseThrow());
    }

    /** One point on a page of A4; a label is looked at from closer by, a plan from afar. */
    @ParameterizedTest
    @CsvSource({"595, 842, 1, 1.1, true", "595, 842, 1, 0.9, false", "1190, 1684, 1, 0.9, false",
        "60, 85, 1, 0.9, true", "60, 85, 1, 0.09, false", "60, 85, 10, 0.9, true",
        "595, 842, 10, 0.11, true", "595, 842, 10, 0.09, false", "595, 842, 0.5, 1.1, true",
        "595, 842, 0.5, 0.9, false"})
    void howSmallTextMayBeDependsOnThePaper(double width, double height, double unit,
                                            double size, boolean seen) {
        byte[] pdf = PageFiles.page().entry(COSName.MEDIA_BOX, PageFiles.box(0, 0, width, height))
                .entry(COSName.getPDFName("UserUnit"), new COSFloat((float) unit))
                .draw(PageFiles.line(10, 50, 10, "X"))
                .draw(String.format(Locale.ROOT, "BT /F1 1 Tf %.3f 0 0 %.3f 10 10 Tm (119,00) Tj"
                        + " ET", size, size)).save();
        assertEquals(seen ? PageCheck.Status.FOUND : PageCheck.Status.MISSING,
                PageFiles.check(pdf, GROSS, "119.00").status());
    }

    @Test
    void annotationsNobodySeesDoNotCount() {
        PageCheck check = PageFiles.check(PageFiles.page().text(50, 700, "Text")
                .annotation("FreeText", 50, 500, "119,00", 2)
                .annotation("Popup", 50, 400, "119,00", 0)
                .annotation("Widget", 50, 300, "119,00", 32).save(), GROSS, "119.00");
        assertEquals(PageCheck.Status.MISSING, check.status());
        assertTrue(check.reason().isEmpty());
    }

    @Test
    void whatIsCutOffByTheCropBoxIsNotSeen() {
        PageFiles page = PageFiles.page().entry(COSName.CROP_BOX, PageFiles.box(100, 100, 400, 700))
                .text(150, 750, "119,00").text(150, 650, "R-17");
        PageCheckReport report = PageChecks.run(page.save(),
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        assertEquals(PageCheck.Reason.INVISIBLE, report.values().get(1).reason().orElseThrow());
        assertEquals("the total with VAT 119.00 is not in the text of the pages: it stands in"
                + " text of the page that nobody sees", report.findings().get(0).message());
    }

    // ---- what cannot be compared ---------------------------------------------------------

    @Test
    void aScanIsNotCompared() {
        PageFiles page = PageFiles.page().draw("q 595 0 0 842 0 0 cm /Scan Do Q");
        COSStream image = page.stream("x");
        image.setItem(COSName.SUBTYPE, COSName.IMAGE);
        page.resource(COSName.XOBJECT, "Scan", image);
        // The recognized text behind the scan is seen by nobody.
        page.draw("BT 3 Tr /F1 10 Tf 50 700 Td (119,00) Tj ET");
        PageCheckReport report = PageChecks.run(page.save(), PageFiles.invoice(GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Reason.NO_TEXT, report.reason().orElseThrow());
        assertEquals(List.of("INFO PAGE-NOT-COMPARED: the values were not compared with the"
                + " pages: page 1 shows something and carries no text"),
                report.findings().stream().map(PageFinding::toString).toList());
    }

    /** A fold mark, the frame of a table and a coloured band are no writing. */
    @Test
    void linesAndAreasAreNoContent() {
        PageFiles page = PageFiles.page().text(50, 700, "R-17").next()
                .draw("0 561 m 20 561 l S 0 0 595 40 re f /None sh 100 100 200 200 re W n")
                .lines(190);
        PageCheckReport report = PageChecks.run(page.save(),
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
        assertEquals(PageCheck.Status.MISSING, report.values().get(1).status());
        // Paths that are never painted, and those on a layer that is switched off.
        String unpainted = "0 0 m 9 9 l n ".repeat(300);
        page = PageFiles.page().text(50, 700, "R-17").next().draw(unpainted)
                .draw("/OC /Hidden BDC").lines(300).picture(0, 0, 595, 842).draw("EMC");
        layer(page, "Hidden", true);
        assertEquals(PageCheckReport.Status.MISMATCH, PageChecks.run(page.save(),
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00")).status());
    }

    /**
     * A letterhead that is a picture often carries the account. The amounts and the number
     * are not part of a letterhead, and stay missing beside one.
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void anAccountMayStandInTheLetterhead(boolean picture) {
        PageFiles page = PageFiles.page().text(50, 700, "R-17");
        if (picture) {
            page.picture(50, 780, 100, 30);
        } else {
            page.lines(201);
        }
        PageCheckReport report = PageChecks.run(page.save(), PageFiles.invoice("/BT-1", "R-18",
                IBAN, GOOD, GROSS, "119.00", "/BT-2", "2026-12-30"));
        PageCheck iban = report.values().get(0);
        assertEquals(PageCheck.Status.NOT_COMPARED, iban.status());
        assertEquals(PageCheck.Reason.IN_A_PICTURE, iban.reason().orElseThrow());
        assertEquals(3, report.values(PageCheck.Status.MISSING).size());
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
        assertEquals(4, report.findings().size());
        assertEquals("INFO PAGE-NOT-COMPARED: the IBAN of the invoice, DE75 5121 0800 1245 1261"
                + " 99, was not compared with the pages: the pages have pictures, and what they"
                + " show is not read", report.findings().get(3).toString());
    }

    @Test
    void anAccountWithoutAnyPictureBesideItIsMissing() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17").lines(200).save();
        assertEquals(PageCheck.Status.MISSING, PageFiles.check(pdf, IBAN, GOOD).status());
        // It is in the file, and where nobody sees it.
        PageCheck hidden = PageFiles.check(PageFiles.page().text(50, 700, "R-17")
                .picture(50, 780, 100, 30)
                .draw("BT 3 Tr /F1 10 Tf 50 600 Td (" + GOOD + ") Tj ET").save(), IBAN, GOOD);
        assertEquals(PageCheck.Status.MISSING, hidden.status());
        assertEquals(PageCheck.Reason.INVISIBLE, hidden.reason().orElseThrow());
    }

    /** A scan with its recognized text behind it, and a stamp on top. */
    @Test
    void aPageThatIsAPictureIsNotCompared() {
        PageFiles scan = PageFiles.page().picture(0, 421, 595, 421).text(50, 100, "PAID")
                .draw("BT 3 Tr /F1 10 Tf 50 700 Td (R-17 1!9,00 and more) Tj ET");
        PageCheckReport report = PageChecks.run(scan.save(),
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Reason.IN_A_PICTURE, report.reason().orElseThrow());
        assertEquals("page 1 is a picture, and what it shows is not read",
                report.detail().orElseThrow());
        // Two strips of one scan; less than half of the page; text enough beside the paper.
        assertEquals(PageCheckReport.Status.NOT_COMPARED, PageChecks.run(PageFiles.page()
                .picture(0, 0, 595, 250).picture(0, 300, 595, 250).text(50, 600, "PAID").save(),
                PageFiles.invoice(GROSS, "119.00")).status());
        assertEquals(PageCheckReport.Status.MISMATCH, PageChecks.run(PageFiles.page()
                .picture(0, 0, 595, 400).text(50, 600, "PAID").save(),
                PageFiles.invoice(GROSS, "119.00")).status());
        PageFiles paper = PageFiles.page().picture(0, 0, 595, 842);
        for (int line = 0; line < 20; line++) {
            paper.text(50, 700 - 20 * line, "Leistung im Dezember");
        }
        assertEquals(PageCheckReport.Status.MISMATCH, PageChecks.run(paper.save(),
                PageFiles.invoice(GROSS, "119.00")).status());
    }

    /** What stands in such a field the file does not draw, and a viewer does. */
    @Test
    void formFieldsWithoutAnAppearanceAreNotCompared() {
        PageCheckReport report = PageChecks.run(field("Tx", 4, false, "119,00"),
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        assertEquals(PageCheck.Reason.FORM_FIELDS, report.reason().orElseThrow());
        assertEquals("page 1 has form fields or notes that a viewer draws, not the file",
                report.detail().orElseThrow());
        for (byte[] pdf : List.of(field("Tx", 4, false, " "), field("Tx", 6, false, "119,00"),
                field("Btn", 4, false, "119,00"), field("Tx", 4, true, "118,00"))) {
            assertEquals(PageCheck.Status.MISSING,
                    PageFiles.check(pdf, GROSS, "119.00").status());
        }
        // A note on the page, whose words stand beside it in the file.
        PageFiles note = PageFiles.page().annotation("FreeText", 50, 500, "X", 4);
        COSDictionary written = (COSDictionary) note.document().getPage(0).getCOSObject()
                .getCOSArray(COSName.ANNOTS).getObject(0);
        written.removeItem(COSName.AP);
        written.setString(COSName.CONTENTS, "119,00");
        assertEquals(PageCheck.Reason.FORM_FIELDS, PageFiles.check(note.save(), GROSS, "119.00")
                .reason().orElseThrow());
        // An appearance the viewer is told to draw anew.
        PageFiles page = PageFiles.page();
        page.document().getDocumentCatalog().getCOSObject().setItem(COSName.ACRO_FORM,
                needAppearances());
        assertEquals(PageCheck.Reason.FORM_FIELDS, PageFiles.check(
                field(page, "Tx", 4, true, "118,00"), GROSS, "119.00").reason().orElseThrow());
    }

    /** What the file draws for a field and the viewer draws anew, nobody sees. */
    @Test
    void theOldTextOfAFieldThatIsDrawnAnewDoesNotCount() {
        for (String value : List.of("118,00", " ")) {
            for (boolean anew : new boolean[] {false, true}) {
                PageFiles page = PageFiles.page().annotation("Widget", 50, 500, "119,00", 4);
                COSDictionary widget = (COSDictionary) page.document().getPage(0)
                        .getCOSObject().getCOSArray(COSName.ANNOTS).getObject(0);
                widget.setItem(COSName.FT, COSName.getPDFName("Tx"));
                widget.setString(COSName.V, value);
                if (anew) {
                    page.document().getDocumentCatalog().getCOSObject().setItem(
                            COSName.ACRO_FORM, needAppearances());
                }
                PageCheck check = PageFiles.check(page.text(50, 700, "R-17").save(), GROSS,
                        "119.00");
                assertEquals(!anew ? PageCheck.Status.FOUND : value.isBlank()
                        ? PageCheck.Status.MISSING : PageCheck.Status.NOT_COMPARED,
                        check.status(), value + anew);
            }
        }
    }

    /** A button shows its caption, and the picture the file has of it only until then. */
    @ParameterizedTest
    @CsvSource({"'118,00', false, NOT_COMPARED", "'118,00', true, NOT_COMPARED",
        // One character is the tick of a box, which stays as it is.
        "4, false, FOUND", "4, true, MISSING", "'', false, FOUND", "'', true, MISSING"})
    void theWordsOnAButtonAreLeftToTheViewer(String caption, boolean push,
                                             PageCheck.Status status) {
        for (boolean anew : new boolean[] {false, true}) {
            PageFiles page = PageFiles.page().text(50, 700, "R-17")
                    .annotation("Widget", 50, 500, "119,00", 4);
            COSDictionary widget = (COSDictionary) page.document().getPage(0)
                    .getCOSObject().getCOSArray(COSName.ANNOTS).getObject(0);
            widget.setItem(COSName.FT, COSName.getPDFName("Btn"));
            widget.setInt(COSName.FF, push ? 1 << 16 : 0);
            COSDictionary look = new COSDictionary();
            look.setString(COSName.CA, caption);
            widget.setItem(COSName.MK, look);
            if (anew) {
                page.document().getDocumentCatalog().getCOSObject().setItem(
                        COSName.ACRO_FORM, needAppearances());
            }
            assertEquals(anew ? status : PageCheck.Status.FOUND,
                    PageFiles.check(page.save(), GROSS, "119.00").status());
        }
    }

    private static COSDictionary needAppearances() {
        COSDictionary form = new COSDictionary();
        form.setBoolean(COSName.NEED_APPEARANCES, true);
        return form;
    }

    private static byte[] field(String type, int flags, boolean drawn, String value) {
        return field(PageFiles.page(), type, flags, drawn, value);
    }

    /** Returns a page with a field whose type and value stand in the field above it. */
    private static byte[] field(PageFiles page, String type, int flags, boolean drawn,
                                String value) {
        page.text(50, 700, "R-17").annotation("Widget", 50, 500, value, flags);
        COSDictionary widget = (COSDictionary) page.document().getPage(0).getCOSObject()
                .getCOSArray(COSName.ANNOTS).getObject(0);
        if (!drawn) {
            widget.removeItem(COSName.AP);
        }
        COSDictionary field = new COSDictionary();
        field.setItem(COSName.FT, COSName.getPDFName(type));
        field.setString(COSName.V, value);
        widget.setItem(COSName.PARENT, field);
        return page.save();
    }

    @Test
    void anEmptyPageHidesNothing() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17").next().save();
        PageCheckReport report = PageChecks.run(pdf,
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
    }

    @Test
    void whatWasFoundCountsBesideWhatWasNotCompared() {
        PageFiles page = PageFiles.page().text(50, 700, "R-17").next().lines(201);
        PageCheckReport report = PageChecks.run(page.save(),
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        assertEquals(PageCheck.Status.NOT_COMPARED, report.values().get(1).status());
        assertEquals("the total with VAT 119.00 was not compared with the pages: page 2 shows"
                + " something and carries no text", report.findings().get(0).message());
    }

    @Test
    void aLongDocumentIsReadFromBothEnds() {
        PageFiles file = PageFiles.page().text(50, 700, "R-17");
        for (int i = 0; i < 18; i++) {
            file.next().text(50, 700, i == 8 ? "in the middle 19 %" : "carried forward");
        }
        file.next().text(50, 700, "119,00");
        byte[] pdf = file.save();
        SemanticDocument invoice = PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00",
                "/BG-23/0/BT-119", "19");
        PageCheckReport all = PageChecks.run(pdf, invoice);
        assertEquals(PageCheckReport.Status.MATCH, all.status());
        assertEquals(20, all.pagesRead());
        PageCheckReport ends = PageChecks.run(pdf, invoice,
                PageCheckOptions.defaults().withMaxPages(4));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, ends.status());
        assertEquals(PageCheck.Reason.BOUND, ends.reason().orElseThrow());
        assertEquals(4, ends.pagesRead());
        assertEquals(20, ends.pages());
        assertEquals(PageCheck.Status.FOUND, ends.values().get(0).status());
        assertEquals(20, ends.values().get(1).occurrences().get(0).page());
        assertEquals(PageCheck.Status.NOT_COMPARED, ends.values().get(2).status());
        assertEquals("the VAT rate 19 % was not compared with the pages: read 4 of 20 pages, from"
                + " the front and from the back", ends.findings().get(0).message());
    }

    @Test
    void whatIsNoPdfIsNotCompared() {
        PageCheckReport report = PageChecks.run(new byte[] {1, 2, 3}, INVOICE);
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Reason.FAILED, report.reason().orElseThrow());
    }

    @Test
    void thePlacesOfOneValueAreCapped() {
        PageFiles page = PageFiles.page();
        for (int i = 0; i < 50; i++) {
            page.text(50, 780 - 14 * i, "119,00");
        }
        PageCheck check = PageFiles.check(page.save(), GROSS, "119.00");
        assertEquals(50, check.count());
        assertEquals(20, check.occurrences().size());
    }

    /** One is what a broken line leaves in a number. A row of them is something else. */
    @Test
    void oneSoftHyphenMayStandInANumber() {
        assertEquals(PageCheck.Status.FOUND, softly("4\u00ad711").status());
        assertEquals(PageCheck.Status.MISSING, softly("4\u00ad\u00ad711").status());
    }

    private static PageCheck softly(String printed) {
        PageFiles page = PageFiles.page();
        COSDictionary font = PageFiles.helvetica();
        font.setItem(COSName.TO_UNICODE,
                page.stream("begincmap 1 beginbfchar <2D> <00AD> endbfchar"));
        return PageFiles.check(page.font("F2", font).draw("BT /F2 10 Tf 50 700 Td ("
                + printed.replace('\u00ad', '-') + ") Tj ET").save(), "/BT-1", "4711");
    }

    @Test
    void aPlaceHasNoMoreBoxesThanAnAccountNumberHasDigits() {
        String number = "R" + "-".repeat(90) + "7";
        StringBuilder drawn = new StringBuilder("BT /F1 4 Tf 10 700 Td (R-) Tj ");
        for (char c : number.substring(2).toCharArray()) {
            drawn.append("6 0 Td (").append(c).append(") Tj ");
        }
        PageCheck check = PageFiles.check(PageFiles.page().draw(drawn.append("ET").toString())
                .save(), "/BT-1", number);
        PageOccurrence place = check.occurrences().get(0);
        assertEquals(40, place.boxes().size());
        assertEquals(160, place.text().length(), place.text());
    }

    /** Ten characters that stand for a number of a gigabyte. */
    @ParameterizedTest
    @ValueSource(strings = {"1E999999999", "1E-999999999", "-1E2147483647", "1E+31",
        "0.00000000001", "119,00", "one", "9999999999999999999999999999999999"})
    void whatNoPageWritesOutIsNotCompared(String amount) {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17 119,00 EUR").save();
        PageCheckReport report = assertTimeout(Duration.ofSeconds(5), () -> PageChecks.run(pdf,
                PageFiles.invoice("/BT-1", "R-17", GROSS, amount, "/BG-23/0/BT-119", amount)));
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        for (PageCheck check : report.values().subList(1, 3)) {
            assertEquals(PageCheck.Status.NOT_COMPARED, check.status());
            assertEquals(PageCheck.Reason.NOT_A_VALUE, check.reason().orElseThrow());
            assertEquals(amount, check.value());
        }
        assertEquals(PageCheck.Status.FOUND, PageFiles.check("1.190,00", GROSS, "1.19E3")
                .status());
        assertTrue(PageChecks.run(pdf, PageFiles.invoice(GROSS, "0E999999999")).values()
                .isEmpty());
    }

    @Test
    void aValueLongerThanALineIsCut() {
        String endless = "R-17 ".repeat(100_000);
        PageCheck check = PageFiles.check("R-17", "/BT-1", endless);
        assertEquals(PageCheck.Reason.NOT_A_VALUE, check.reason().orElseThrow());
        assertEquals(200, check.value().length());
    }

    /** With one breakdown the page writes the tax once, and so does the list. */
    @Test
    void theTaxOfTheOneRateIsTheTotal() {
        assertEquals(List.of("vat-total"), taxes("19.00", "19.00"));
        assertEquals(List.of("vat-total", "vat-amount"), taxes("19.00", "18.99"));
        assertEquals(List.of("vat-total", "vat-amount"), taxes("19.00", "19.00", "0.00"));
        assertEquals(List.of("vat-total", "vat-amount", "vat-amount"),
                taxes("26.00", "19.00", "7.00"));
        assertEquals(List.of("vat-amount"), PageChecks.run(PageFiles.page().save(),
                PageFiles.invoice("/BG-23/0/BT-117", "19.00")).values().stream()
                .map(value -> value.kind().id()).toList());
    }

    private static List<String> taxes(String total, String... amounts) {
        SemanticDocument.Builder invoice = SemanticDocument.builder().put("/BT-5", "EUR")
                .put("/BG-22/BT-110", total);
        for (int i = 0; i < amounts.length; i++) {
            invoice.put("/BG-23/" + i + "/BT-117", amounts[i]);
        }
        return PageChecks.run(PageFiles.page().text(50, 700, "19,00").save(), invoice.build())
                .values().stream().map(value -> value.kind().id()).toList();
    }

    @Test
    void theOptionsAreChecked() {
        PageCheckOptions options = PageCheckOptions.defaults();
        assertEquals(100, options.maxPages());
        assertEquals(20, options.maxOccurrences());
        for (Executable wrong : List.<Executable>of(
                        () -> options.withMaxPages(0), () -> options.withMaxGlyphs(0),
                        () -> options.withMaxOperators(-1), () -> options.withMaxContentBytes(0),
                        () -> options.withMaxDuration(Duration.ZERO),
                        () -> options.withMaxOccurrences(0))) {
            assertThrows(IllegalArgumentException.class, wrong);
        }
        assertFalse(options.withMaxPages(3).equals(options));
    }

    @Test
    void emptyPagesAreNotCompared() {
        // The page of a container somebody attached an invoice to and drew nothing on.
        PageCheckReport report = PageChecks.run(PageFiles.page().next().save(), INVOICE);
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals("the values were not compared with the pages: the pages carry no text",
                report.findings().get(0).message());
        assertEquals(1, report.findings().size());
    }
}

package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.validate.Severity;
import java.time.Duration;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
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
                "gross-total", "amount-due", "vat-total", "vat-amount", "vat-rate"),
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

    @Test
    void aSecondAccountBesideTheRightOneIsNotMentioned() {
        byte[] pdf = PageFiles.page().text(50, 700, "DE89 3704 0044 0532 0130 00")
                .text(50, 680, "DE75 5121 0800 1245 1261 99").save();
        PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice(IBAN, GOOD));
        assertEquals(PageCheckReport.Status.MATCH, report.status());
        assertTrue(report.values().get(0).otherIbans().isEmpty());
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
        "BT 7 Tr /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "BT /F1 0.5 Tf 50 700 Td (119,00) Tj ET",
        "q 0.05 0 0 0.05 0 0 cm BT /F1 10 Tf 500 700 Td (119,00) Tj ET Q",
        "BT /F1 10 Tf 700 700 Td (119,00) Tj ET",
        "BT /F1 10 Tf 50 -700 Td (119,00) Tj ET",
        "/Clear gs BT /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "/OC /Hidden BDC BT /F1 10 Tf 50 700 Td (119,00) Tj ET EMC"})
    void textNobodySeesDoesNotCount(String drawn) {
        PageFiles page = PageFiles.page().text(50, 750, "Rechnung").draw(drawn);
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
        "/OC /Shown BDC BT /F1 10 Tf 50 700 Td (119,00) Tj ET EMC",
        "/OC /Hidden BDC /Span <</MCID 0>> BDC EMC EMC BT /F1 10 Tf 50 700 Td (119,00) Tj ET",
        "q /Clear gs Q BT /F1 10 Tf 50 700 Td (119,00) Tj ET"})
    void textSomebodySeesDoes(String drawn) {
        PageFiles page = PageFiles.page().draw(drawn);
        COSDictionary clear = new COSDictionary();
        clear.setItem(COSName.CA_NS, new COSFloat(0));
        page.resource(COSName.EXT_G_STATE, "Clear", clear);
        layer(page, "Hidden", true);
        layer(page, "Shown", false);
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(page.save(), GROSS, "119.00")
                .status());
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

    @Test
    void anEmptyPageHidesNothing() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17").next().save();
        PageCheckReport report = PageChecks.run(pdf,
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
    }

    @Test
    void whatWasFoundCountsBesideWhatWasNotCompared() {
        PageFiles page = PageFiles.page().text(50, 700, "R-17").next().draw("0 0 500 500 re f");
        PageCheckReport report = PageChecks.run(page.save(),
                PageFiles.invoice("/BT-1", "R-17", GROSS, "119.00"));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        assertEquals(PageCheck.Status.NOT_COMPARED, report.values().get(1).status());
        assertTrue(report.findings().get(0).message().startsWith("some values were not"));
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
        assertEquals("some values were not compared with the pages: read 4 of 20 pages, from"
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

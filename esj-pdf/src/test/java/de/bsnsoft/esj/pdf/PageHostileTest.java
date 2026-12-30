package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import de.bsnsoft.esj.SemanticDocument;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.junit.jupiter.api.Test;

/**
 * Pages written to cost their reader more than they are worth. Each of them ends within
 * seconds, in the heap of this build, and with an answer that is no claim: a value that was
 * found is found, and none is called missing.
 */
class PageHostileTest {

    private static final Duration SECONDS = Duration.ofSeconds(20);

    /** One megabyte that inflates to a gigabyte. */
    private static final byte[] GIGABYTE = Pdfs.deflatedZeros(1L << 30);

    private static final SemanticDocument INVOICE = PageFiles.invoice("/BT-1", "R-17", "/BT-2",
            "2026-12-30", "/BG-22/BT-112", "119.00", "/BG-23/0/BT-119", "19",
            "/BG-16/BG-17/0/BT-84", "DE75512108001245126199");

    /** Runs the check with a clock so slow that the other bounds have to hold. */
    private static PageCheckReport run(byte[] pdf) {
        return assertTimeout(SECONDS, () -> PageChecks.run(pdf, INVOICE,
                PageCheckOptions.defaults().withMaxDuration(Duration.ofMinutes(5))));
    }

    private static void bounded(byte[] pdf) {
        PageCheckReport report = run(pdf);
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status(), report::toString);
        assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
    }

    private static byte[] repeated(String text, int times) {
        byte[] one = text.getBytes(StandardCharsets.ISO_8859_1);
        byte[] all = new byte[one.length * times];
        for (int i = 0; i < times; i++) {
            System.arraycopy(one, 0, all, i * one.length, one.length);
        }
        return all;
    }

    private static byte[] page(byte[] content) {
        PageFiles page = PageFiles.page();
        return page.entry(COSName.CONTENTS, page.stream(content)).save();
    }

    // ---- content streams -----------------------------------------------------------------

    @Test
    void aStreamThatInflatesToAGigabyte() {
        PageFiles page = PageFiles.page().next();
        byte[] pdf = page.entry(COSName.CONTENTS,
                page.deflated(GIGABYTE)).save();
        bounded(pdf);
    }

    @Test
    void manyStreamsThatInflateUpToTheirBound() {
        PageFiles page = PageFiles.page();
        COSObject bomb = new COSObject(page.deflated(GIGABYTE));
        COSArray contents = new COSArray();
        for (int i = 0; i < 100_000; i++) {
            contents.add(bomb);
        }
        bounded(page.entry(COSName.CONTENTS, contents).save());
    }

    @Test
    void millionsOfGlyphs() {
        bounded(page(repeated("BT /F1 1 Tf (0123456789) Tj ET ", 130_000)));
        // The same in one string.
        byte[] digits = new byte[4_000_000];
        Arrays.fill(digits, (byte) '7');
        byte[] content = ("BT /F1 10 Tf (" + new String(digits, StandardCharsets.US_ASCII)
                + ") Tj ET").getBytes(StandardCharsets.US_ASCII);
        bounded(page(content));
    }

    @Test
    void millionsOfOperators() {
        PageFiles page = PageFiles.page();
        COSObject content = new COSObject(page.stream(repeated("n ", 2_000_000)));
        COSArray contents = new COSArray();
        for (int i = 0; i < 100; i++) {
            contents.add(content);
        }
        bounded(page.entry(COSName.CONTENTS, contents).save());
    }

    @Test
    void operandsWithoutAnOperator() {
        run(page(repeated("1 ", 2_000_000)));
        run(page(repeated("[", 4_000_000)));
        run(page(repeated("<<", 2_000_000)));
        run(page(repeated("(", 4_000_000)));
        run(page(repeated("/A ", 1_300_000)));
        run(page(repeated("[.1(1)", 700_000)));
    }

    @Test
    void savedStatesWithoutEnd() {
        bounded(page(repeated("q ", 2_000_000)));
    }

    // ---- forms ---------------------------------------------------------------------------

    @Test
    void aFormThatDrawsItself() {
        PageFiles page = PageFiles.page();
        COSStream form = page.form("/Me Do " + PageFiles.line(50, 700, 10, "R-17") + " /Me Do");
        COSObject reference = new COSObject(form);
        COSDictionary forms = new COSDictionary();
        forms.setItem(COSName.getPDFName("Me"), reference);
        COSDictionary resources = new COSDictionary();
        resources.setItem(COSName.XOBJECT, forms);
        COSDictionary fonts = new COSDictionary();
        fonts.setItem(COSName.getPDFName("F1"), PageFiles.helvetica());
        resources.setItem(COSName.FONT, fonts);
        form.setItem(COSName.RESOURCES, resources);
        PageCheckReport report = run(page.resource(COSName.XOBJECT, "Me", reference)
                .draw("/Me Do").save());
        assertEquals(PageCheck.Status.FOUND,
                report.values(PageCheck.Status.FOUND).get(0).status());
    }

    @Test
    void formsThatEachDrawTheNextTenTimes() {
        // Ten to the power of twelve runs of the last one.
        PageFiles page = PageFiles.page();
        COSObject next = new COSObject(page.form("n"));
        for (int depth = 0; depth < 12; depth++) {
            COSStream form = page.form("/N Do ".repeat(10));
            COSDictionary forms = new COSDictionary();
            forms.setItem(COSName.getPDFName("N"), next);
            COSDictionary resources = new COSDictionary();
            resources.setItem(COSName.XOBJECT, forms);
            form.setItem(COSName.RESOURCES, resources);
            next = new COSObject(form);
        }
        bounded(page.resource(COSName.XOBJECT, "N", next).draw("/N Do").save());
    }

    @Test
    void formsNestedDeeperThanAnybodyNestsThem() {
        PageFiles page = PageFiles.page();
        COSObject next = new COSObject(page.form(PageFiles.line(50, 700, 10, "119,00")));
        for (int depth = 0; depth < 2000; depth++) {
            COSStream form = page.form("/N Do");
            COSDictionary forms = new COSDictionary();
            forms.setItem(COSName.getPDFName("N"), next);
            COSDictionary resources = new COSDictionary();
            resources.setItem(COSName.XOBJECT, forms);
            form.setItem(COSName.RESOURCES, resources);
            next = new COSObject(form);
        }
        bounded(page.resource(COSName.XOBJECT, "N", next).draw("/N Do").save());
    }

    // ---- fonts ---------------------------------------------------------------------------

    private static byte[] withMap(String map, String string) {
        PageFiles page = PageFiles.page();
        COSDictionary font = PageFiles.helvetica();
        font.setItem(COSName.TO_UNICODE, page.stream(map));
        return page.font("F2", font)
                .draw("BT /F2 10 Tf 50 700 Td (" + string + ") Tj ET").save();
    }

    @Test
    void aMapThatSpreadsOverEveryCodeAThousandTimes() {
        run(withMap("begincmap " + "1 beginbfrange <0000> <FFFF> <0000> endbfrange "
                .repeat(20_000), "119,00"));
        run(withMap("begincmap 1 beginbfrange " + "<00000000> <FFFFFFFF> <0000> "
                .repeat(25_000), "119,00"));
        run(withMap("begincmap 1 beginbfrange <00> <FF> [" + "<0031> ".repeat(140_000),
                "119,00"));
        run(withMap("begincmap " + "1 begincodespacerange <00> <FF> endcodespacerange "
                .repeat(20_000), "119,00"));
    }

    @Test
    void aMapLargerThanAnyFontNeeds() {
        run(withMap("begincmap " + " ".repeat(30_000_000), "R-17"));
    }

    @Test
    void aFontProgramIsNeverOpened() {
        PageFiles page = PageFiles.page();
        COSDictionary font = PageFiles.helvetica();
        font.setItem(COSName.SUBTYPE, COSName.TRUE_TYPE);
        COSDictionary descriptor = new COSDictionary();
        descriptor.setItem(COSName.FONT_FILE2, page.deflated(GIGABYTE));
        font.setItem(COSName.FONT_DESC, descriptor);
        byte[] pdf = page.font("F2", font)
                .draw("BT /F2 10 Tf 50 700 Td (119,00) Tj ET").save();
        assertEquals(PageCheck.Status.FOUND,
                run(pdf).values(PageCheck.Status.FOUND).get(0).status());
    }

    @Test
    void moreFontsThanAPageHasLetters() {
        PageFiles page = PageFiles.page();
        StringBuilder content = new StringBuilder("BT ");
        for (int i = 0; i < 5000; i++) {
            page.font("X" + i, PageFiles.helvetica());
            content.append("/X").append(i).append(" 10 Tf (1) Tj ");
        }
        bounded(page.draw(content.append("ET").toString()).save());
    }

    @Test
    void widthsThatAreNoNumbersAndPlacesThatAreNowhere() {
        PageFiles page = PageFiles.page();
        COSDictionary font = PageFiles.helvetica();
        COSArray widths = new COSArray();
        for (int i = 0; i < 256; i++) {
            widths.add(i % 2 == 0 ? COSName.getPDFName("None")
                    : new COSFloat(3e38f));
        }
        font.setItem(COSName.WIDTHS, widths);
        font.setItem(COSName.FIRST_CHAR, COSInteger.get(-2_000_000_000));
        String huge = "9".repeat(400);
        run(page.font("F2", font)
                .draw("BT /F2 10 Tf 50 700 Td (119,00) Tj ET")
                .draw("BT /F1 " + huge + " Tf 50 700 Td (119,00) Tj ET")
                .draw("BT /F1 10 Tf " + huge + " 0 0 " + huge + " 0 0 Tm (119,00) Tj (1) Tj ET")
                .draw("q " + huge + " 0 0 -" + huge + " " + huge + " " + huge + " cm BT /F1 10 Tf"
                        + " 0 0 0 0 0 0 Tm (119,00) Tj ET Q")
                .draw("BT /F1 10 Tf 0 0 0 0 100 100 Tm (119,00) Tj ET")
                .draw("BT /F1 -10 Tf -1 0 0 -1 300 100 Tm (119,00) Tj ET").save());
    }

    // ---- quadratic traps -----------------------------------------------------------------

    @Test
    void everyGlyphInOneSpot() {
        run(page(repeated("BT /F1 10 Tf 50 700 Td (1) Tj ET ", 99_000)));
        run(page(("BT /F1 10 Tf 0 Tz 50 700 Td (" + "1".repeat(99_000) + ") Tj ET")
                .getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void everyGlyphOnALineOfItsOwn() {
        StringBuilder content = new StringBuilder("BT /F1 10 Tf 50 800 Td ");
        for (int i = 0; i < 99_000; i++) {
            content.append("0 -.008 Td (").append(i % 10).append(")Tj ");
        }
        run(page(content.append("ET").toString().getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void textThatAlmostSpellsTheValuesEverywhere() {
        for (String text : List.of("DE", "D", "DE75512108001245126198", "R-1", "R", "1 ",
                "1.", "119,", "30.12.", "19 % ", "1 119 ", "2026-12-")) {
            run(page(("BT /F1 1 Tf 50 700 Td (" + text.repeat(99_000 / text.length())
                    + ") Tj ET").getBytes(StandardCharsets.US_ASCII)));
        }
    }

    @Test
    void aValueOnEveryLine() {
        PageCheckReport report = run(page(repeated("BT /F1 1 Tf 50 700 Td (119,00 ) Tj ET ",
                14_000)));
        PageCheck check = report.values(PageCheck.Status.FOUND).get(0);
        assertEquals(PageCheckReport.MAX_COUNT, check.count());
        assertEquals(20, check.occurrences().size());
    }

    @Test
    void anInvoiceWithMoreRatesThanThereAre() {
        SemanticDocument.Builder invoice = SemanticDocument.builder().put("/BT-5", "EUR");
        for (int i = 0; i < 20_000; i++) {
            invoice.put("/BG-23/" + i + "/BT-117", "19.00");
            invoice.put("/BG-23/" + i + "/BT-119", "19");
        }
        byte[] pdf = PageFiles.page().text(50, 700, "19,00 EUR 19 %").save();
        PageCheckReport report = assertTimeout(SECONDS,
                () -> PageChecks.run(pdf, invoice.build()));
        assertEquals(100, report.values().size());
        assertEquals(PageCheckReport.Status.MATCH, report.status());
    }

    // ---- the page tree -------------------------------------------------------------------

    @Test
    void aPageTreeThatLoops() {
        PageFiles page = PageFiles.page().text(50, 700, "119,00");
        COSDictionary root = page.document().getDocumentCatalog().getCOSObject()
                .getCOSDictionary(COSName.PAGES);
        COSObject reference = new COSObject(root);
        page.document().getDocumentCatalog().getCOSObject().setItem(COSName.PAGES, reference);
        root.getCOSArray(COSName.KIDS).add(reference);
        PageCheckReport report = run(page.save());
        assertEquals(1, report.pages());
        assertEquals(1, report.values(PageCheck.Status.FOUND).size());
    }

    @Test
    void aMillionPages() {
        for (String kid : List.of("<<>>", "4 0 R ")) {
            PageCheckReport report = run(tree(kid.repeat(1_000_000)));
            assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
            assertNotEquals(PageCheckReport.Status.MISMATCH, report.status());
        }
    }

    /** Returns a file whose page tree is this list of children, written by hand. */
    private static byte[] tree(String kids) {
        String[] objects = {"<</Type/Catalog/Pages 2 0 R>>",
            "<</Type/Pages/Count 1/Kids[3 0 R " + kids + "]>>", "<</Type/Page/Parent 2 0 R>>",
            "<</Type/Page/Parent 2 0 R>>"};
        StringBuilder file = new StringBuilder("%PDF-1.7\n");
        StringBuilder table = new StringBuilder("xref\n0 5\n0000000000 65535 f \n");
        for (int i = 0; i < objects.length; i++) {
            table.append(String.format("%010d 00000 n \n", file.length()));
            file.append(i + 1).append(" 0 obj").append(objects[i]).append("endobj\n");
        }
        int start = file.length();
        return file.append(table).append("trailer<</Size 5/Root 1 0 R>>\nstartxref\n")
                .append(start).append("\n%%EOF\n").toString()
                .getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    void pagesInObjectStreamsWhichTheLibraryReadsSlowly() {
        // Every object stream costs a look at every object of the file, so here the clock is
        // the bound, and it is looked at between the objects.
        PageFiles page = PageFiles.page();
        COSArray kids = page.document().getDocumentCatalog().getCOSObject()
                .getCOSDictionary(COSName.PAGES).getCOSArray(COSName.KIDS);
        for (int i = 0; i < 60_000; i++) {
            kids.add(new COSDictionary());
        }
        byte[] pdf = page.save();
        PageCheckReport report = assertTimeout(SECONDS, () -> PageChecks.run(pdf, INVOICE,
                PageCheckOptions.defaults().withMaxDuration(Duration.ofMillis(200))));
        assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
    }

    @Test
    void annotationsWithoutEnd() {
        PageFiles page = PageFiles.page();
        for (int i = 0; i < 3000; i++) {
            page.annotation("FreeText", 50, 500, "X", 4);
        }
        bounded(page.save());
    }

    // ---- the clock -----------------------------------------------------------------------

    @Test
    void theClockEndsWhatNothingElseEnds() {
        PageFiles page = PageFiles.page();
        COSObject content = new COSObject(page.stream(repeated("n ", 1_900_000)));
        COSArray contents = new COSArray();
        contents.add(content);
        contents.add(content);
        byte[] pdf = page.entry(COSName.CONTENTS, contents).save();
        PageCheckReport report = PageChecks.run(pdf, INVOICE,
                PageCheckOptions.defaults().withMaxDuration(Duration.ofMillis(1)));
        assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
        assertEquals("the check took longer than 1 milliseconds", report.detail().orElseThrow());
    }
}

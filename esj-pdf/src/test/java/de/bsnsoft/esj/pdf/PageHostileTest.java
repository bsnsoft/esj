package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.internal.HeapRoom;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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

    /**
     * Strings no operator shows are kept until one comes, and no more of them than a page
     * can show.
     */
    @Test
    void stringsWithoutAnOperator() {
        PageFiles page = PageFiles.page();
        COSArray contents = new COSArray();
        contents.add(page.stream(PageFiles.line(50, 700, 10, "R-17")));
        contents.add(page.stream(repeated("(" + "0123456789".repeat(100) + ")", 2_000)));
        PageCheckReport report = run(page.entry(COSName.CONTENTS, contents).save());
        assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
        assertEquals("page 1 was not read in full", report.detail().orElseThrow());
        assertEquals(PageCheck.Status.FOUND, report.values().get(1).status());
    }

    /**
     * Two brackets of a file are 136 bytes of objects, so this file of a few kilobytes comes
     * to more than the heap of this build. The check looks for room before the library
     * builds them, whether they lie in the body of the file or in an object stream.
     */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void objectsThatTakeMoreThanThereIs(boolean packed) {
        byte[] arrays = repeated("[".repeat(200) + "]".repeat(200), 20_000);
        PageCheckReport report = run(PageFiles.withResources(arrays, packed));
        assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
        assertEquals("reading the pages takes more memory than this run has left",
                report.detail().orElseThrow());
        // The same file with a few of them is read.
        byte[] few = PageFiles.withResources(repeated("[]", 100), packed);
        assertEquals(PageCheck.Status.FOUND, run(few).values().get(1).status());
        // What there is no room for is not copied either.
        EsjLimitException refused = assertThrows(EsjLimitException.class,
                () -> MarkedCopy.write(PageFiles.withResources(arrays, packed), run(few),
                        OutputStream.nullOutputStream()));
        assertEquals("a copy of the pages takes more memory than this run has left",
                refused.getMessage());
    }

    /** Where hardly anything is left, the check does not begin. */
    @Test
    void aHeapThatIsFull() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17").save();
        AtomicInteger collected = new AtomicInteger();
        PageCheckReport report = PageChecks.run(pdf, INVOICE, PageCheckOptions.defaults(),
                new HeapRoom("reading the pages", () -> 1 << 20, collected::incrementAndGet));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals("reading the pages takes more memory than this run has left",
                report.detail().orElseThrow());
        assertEquals(1, collected.get(), "the collector had its chance");
    }

    /**
     * The heap may fill up while a page is read, so every stream that is decoded and every
     * array that grows looks for room first, and what was read before that counts.
     */
    @Test
    void aHeapThatFillsUpWhileAPageIsRead() {
        long[] free = {1L << 30};
        HeapRoom heap = new HeapRoom("reading the pages", () -> free[0], () -> { });
        PageBudget budget = new PageBudget(PageCheckOptions.defaults(), heap);
        PageGlyphs glyphs = new PageGlyphs(budget);
        free[0] = (24L << 20) + 500_000;
        assertThrows(EsjLimitException.class, () -> {
            for (int i = 0; i < PageGlyphs.MAX; i++) {
                glyphs.add(GlyphText.of("7", true), i, 700, 5, 0, 0, 10, 0.5f, 0, true);
            }
        });
        assertTrue(glyphs.size() > 1000, "a page of small print fits");
        free[0] = 24L << 20;
        assertThrows(EsjLimitException.class, () -> PageText.read(glyphs, budget));
        // A page of three megabytes takes eight while it is decoded.
        byte[] pdf = PageFiles.page().text(50, 700, "R-17").draw("%" + "a".repeat(3 << 20))
                .save();
        for (int megabytes : new int[] {30, 40}) {
            heap = new HeapRoom("reading the pages", () -> free[0], () -> { });
            free[0] = (long) megabytes << 20;
            PageCheckReport report = PageChecks.run(pdf, PageFiles.invoice("/BT-1", "R-17"),
                    PageCheckOptions.defaults(), heap);
            assertEquals(megabytes == 40 ? PageCheckReport.Status.MATCH
                    : PageCheckReport.Status.NOT_COMPARED, report.status());
            assertEquals(megabytes == 40 ? "" : "reading the pages takes more memory than this"
                    + " run has left", report.detail().orElse(""));
        }
    }

    /** What an honest file is large by costs the check nothing, in the heap of this build. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void honestFilesThatAreLarge(boolean picture) {
        PageFiles page = PageFiles.page().text(50, 700, "R-17 vom 30.12.2026")
                .text(50, 600, "IBAN DE75 5121 0800 1245 1261 99");
        if (picture) {
            byte[] dots = new byte[10 << 20];
            new Random(17).nextBytes(dots);
            COSStream image = page.stream(dots);
            image.setItem(COSName.SUBTYPE, COSName.IMAGE);
            page.resource(COSName.XOBJECT, "Photo", image)
                    .draw("q 200 0 0 100 50 200 cm /Photo Do Q");
        } else {
            // Written by the library, whose object streams hold two hundred objects each.
            for (int i = 0; i < 400; i++) {
                page.next();
                for (int line = 0; line < 30; line++) {
                    page.text(50, 750 - 20 * line, "Position " + i + "." + line + " Miete");
                }
            }
        }
        byte[] pdf = page.next().text(50, 700, "119,00 inkl. 19 % USt").save();
        assertTrue(!picture || pdf.length > 10 << 20);
        PageCheckReport report = run(pdf);
        assertEquals(PageCheckReport.Status.MATCH, report.status(), report::toString);
        assertEquals(picture ? 2 : 100, report.pagesRead());
        assertDoesNotThrow(() -> MarkedCopy.write(pdf, report, OutputStream.nullOutputStream()));
    }

    /**
     * A hundred thousand glyphs a page and a million a file: what nobody sees has bounds of
     * its own, so it cannot push what is seen over them.
     */
    @Test
    void whatNobodySeesTakesNoRoomFromWhatIsSeen() {
        String hidden = "BT 3 Tr /F1 1 Tf 10 10 Td " + ("(" + "a".repeat(1000) + ") Tj ")
                .repeat(101) + "ET";
        PageFiles page = PageFiles.page().draw(hidden).draw("0 Tr").text(50, 700, "R-17 119,00");
        for (int i = 0; i < 12; i++) {
            page.next().draw(hidden).draw("0 Tr");
            if (i == 5) {
                page.text(50, 700, "30.12.2026 19 % DE89370400440532013000");
            }
        }
        PageCheckReport report = run(page.save());
        assertEquals(13, report.pagesRead());
        assertEquals(PageCheckReport.Status.MISMATCH, report.status(), report::toString);
        assertEquals(List.of(PageCheck.Kind.IBAN), report.values(PageCheck.Status.MISSING)
                .stream().map(PageCheck::kind).toList());
        assertTrue(report.reason().isEmpty(), "every page was read in full");
    }

    /**
     * The library keeps every name it was ever asked for, and these are more than the heap of
     * this build holds. A name the resources do not have is not asked for.
     */
    @Test
    void namesNobodyHasHeardOf() {
        PageFiles page = PageFiles.page();
        COSArray contents = new COSArray();
        contents.add(page.stream(PageFiles.line(50, 700, 10, "R-17")));
        int name = 0;
        for (int part = 0; part < 7; part++) {
            StringBuilder states = new StringBuilder();
            while (states.length() < 4_000_000) {
                states.append('/').append(Integer.toString(name++, 36)).append(" gs ");
            }
            contents.add(page.stream(states.toString()));
        }
        page.resource(COSName.EXT_G_STATE, "a-b", new COSDictionary());
        PageCheckReport report = run(page.entry(COSName.CONTENTS, contents).save());
        assertTrue(name > 2_500_000);
        assertEquals(PageCheck.Status.FOUND,
                report.values(PageCheck.Status.FOUND).get(0).status());
        assertEquals(1, report.pagesRead(), report::toString);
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

    /** The end of a string and the beginning of one whose letters stand on one another. */
    private static final String CLOSE = ") Tj -6.66 Tc 50 0 Td (";

    /**
     * One entry of a map that leads to more text than a page of small print holds, shown a
     * hundred thousand times.
     */
    @Test
    void aGlyphThatSaysAWholeText() {
        String map = "begincmap 1 beginbfchar <01> <" + "FDFA".repeat(64) + "> endbfchar";
        PageCheckReport report = run(withMap(map, "\\001" + CLOSE + "\\001".repeat(99_000)));
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Reason.UNREADABLE_TEXT, report.reason().orElseThrow());
        // The end of a range counts on, and what cannot be read does not become a letter.
        map = "begincmap 1 beginbfrange <01> <1A> <" + "0031".repeat(64) + "> endbfrange";
        assertEquals(PageCheck.Reason.UNREADABLE_TEXT, run(withMap(map, "\\001\\002\\003\\004\\005"
                + "\\006\\007\\010\\011\\012\\013\\014\\015\\016\\017\\020\\021\\022\\023\\024"))
                .reason().orElseThrow());
    }

    /** Eight characters a glyph is what a glyph may say, and a page of them is too long. */
    @Test
    void charactersCountAndNotGlyphs() {
        String map = "begincmap 1 beginbfchar <41> <" + "0031".repeat(8) + "> endbfchar";
        PageCheckReport report = run(withMap(map, "A" + CLOSE + "A".repeat(40_000)));
        assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
        assertEquals("page 1 was not read in full", report.detail().orElseThrow());
        PageFiles file = PageFiles.page();
        COSDictionary font = PageFiles.helvetica();
        font.setItem(COSName.TO_UNICODE, file.stream(map));
        COSObject shared = new COSObject(font);
        for (int page = 0; page < 10; page++) {
            file.font("F2", shared).draw("BT /F2 1 Tf -.66 Tc 50 700 Td (" + "A".repeat(20_000)
                    + ") Tj ET").next();
        }
        report = run(file.save());
        assertEquals("the pages carry more than 1000000 characters",
                report.detail().orElseThrow());
    }

    /** Text for every code of many fonts, of which the page shows none. */
    @Test
    void fontsThatAreChosenAndNotUsed() {
        PageFiles page = PageFiles.page();
        COSObject map = new COSObject(page.stream("begincmap 1 beginbfrange <00> <FF> <"
                + "FDFA".repeat(63) + "0041> endbfrange"));
        StringBuilder content = new StringBuilder(PageFiles.line(50, 700, 10, "R-17"));
        for (int i = 0; i < 500; i++) {
            COSDictionary font = PageFiles.helvetica();
            font.setItem(COSName.TO_UNICODE, map);
            page.font("G" + i, font);
            content.append(" /G").append(i).append(" 1 Tf");
        }
        assertEquals(PageCheckReport.Status.MISMATCH,
                run(page.draw(content.toString()).save()).status());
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
        assertEquals(100, report.values(PageCheck.Status.FOUND).size());
        // The rates past the bound were not looked for.
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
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

    /** One token may be a stream long, so the clock is looked at while it is read. */
    @Test
    void aLexerLooksAtTheClock() throws InterruptedException {
        PageBudget budget = new PageBudget(PageCheckOptions.defaults()
                .withMaxDuration(Duration.ofMillis(1)), new HeapRoom("reading the pages"));
        Thread.sleep(5);
        ContentLexer.Bytes strings = new ContentLexer.Bytes();
        ContentLexer brief = new ContentLexer(repeated("1", 1000), strings, budget);
        assertEquals(ContentLexer.Token.NUMBER, brief.next());
        for (String token : List.of("1", "<41>", "(A)", "/a ", "x")) {
            ContentLexer lexer = new ContentLexer(repeated(token, 200_000 / token.length()),
                    strings, budget);
            assertThrows(PageBudget.Reached.class, () -> {
                for (int i = 0; i < 200_000; i++) {
                    lexer.next();
                }
            }, token);
        }
    }

    /** A look at the clock after so many operators comes too late when each is a megabyte. */
    @ParameterizedTest
    @ValueSource(strings = {"1", "<41414141", "%aaaaaaa", "(\\101", "ID EI  \u0001"})
    void theClockRunsWhileATokenIsRead(String token) {
        PageFiles page = PageFiles.page();
        String body = token.length() == 1 ? token.repeat(1_900_000) : token.charAt(0)
                + token.substring(1).repeat(1_900_000 / (token.length() - 1));
        COSObject form = new COSObject(page.form(body));
        byte[] pdf = page.resource(COSName.XOBJECT, "X", form)
                .draw("/X Do ".repeat(5000)).save();
        PageCheckReport report = assertTimeout(Duration.ofSeconds(3), () -> PageChecks.run(pdf,
                INVOICE, PageCheckOptions.defaults().withMaxDuration(Duration.ofMillis(200))));
        assertEquals("the check took longer than 200 milliseconds",
                report.detail().orElseThrow());
    }

    /** A page of text and behind it a loop: the text counts, whatever ends the loop. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void whatWasReadCountsWhenTheTimeIsUp(boolean interrupted) throws InterruptedException {
        PageFiles page = PageFiles.page();
        COSObject form = new COSObject(page.form("<" + "41".repeat(900_000) + ">"));
        page.resource(COSName.XOBJECT, "X", form);
        for (int i = 0; i < 100; i++) {
            page.text(50, 800 - 7 * i, "Position " + i + " Miete im Dezember 2026");
        }
        byte[] pdf = page.text(50, 60, "R-17 vom 30.12.2026 119,00 19 %")
                .draw("/X Do ".repeat(20_000)).save();
        AtomicReference<PageCheckReport> report = new AtomicReference<>();
        Thread thread = new Thread(() -> report.set(PageChecks.run(pdf, INVOICE,
                PageCheckOptions.defaults().withMaxDuration(Duration.ofMillis(
                        interrupted ? 60_000 : 1500)))));
        thread.start();
        if (interrupted) {
            Thread.sleep(1500);
            thread.interrupt();
        }
        thread.join(SECONDS.toMillis());
        assertEquals(interrupted ? "the check was interrupted before it was done"
                : "the check took longer than 1500 milliseconds",
                report.get().detail().orElseThrow());
        assertEquals(4, report.get().values(PageCheck.Status.FOUND).size(),
                () -> report.get().toString());
    }

    @Test
    void anInterruptedCheckStops() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17").save();
        Thread.currentThread().interrupt();
        try {
            PageCheckReport report = PageChecks.run(pdf, INVOICE);
            assertEquals(PageCheck.Reason.BOUND, report.reason().orElseThrow());
        } finally {
            assertTrue(Thread.interrupted(), "the thread is still told to stop");
        }
    }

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

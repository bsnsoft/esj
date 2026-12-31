package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.BiFunction;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.junit.jupiter.api.Test;

/**
 * Every way a font says what its codes are. No font program is behind any of these fonts:
 * what is embedded is a stream of nonsense, which no test would survive that opened it.
 */
class PageFontsTest {

    private static final String GROSS = "/BG-22/BT-112";

    /** Shows a string in a font and looks for 119.00 on the page. */
    private static PageCheckReport check(String string,
                                         BiFunction<PageFiles, COSDictionary, COSDictionary> build) {
        PageFiles page = PageFiles.page();
        COSDictionary font = new COSDictionary();
        font.setItem(COSName.TYPE, COSName.FONT);
        page.font("F2", build.apply(page, font));
        page.draw("BT /F2 10 Tf 50 700 Td " + string + " Tj ET");
        return PageChecks.run(page.save(), PageFiles.invoice(GROSS, "119.00"));
    }

    private static void found(PageCheckReport report) {
        assertEquals(PageCheckReport.Status.MATCH, report.status(), report::toString);
        assertEquals("119,00", report.values().get(0).occurrences().get(0).text());
    }

    private static void unreadable(PageCheckReport report) {
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status(), report::toString);
        assertEquals(PageCheck.Reason.UNREADABLE_TEXT, report.reason().orElseThrow());
    }

    /** Makes a font a simple one with a font program nobody can read. */
    private static COSDictionary embedded(PageFiles page, COSDictionary font, COSName subtype,
                                          COSName program) {
        font.setItem(COSName.SUBTYPE, subtype);
        font.setItem(COSName.BASE_FONT, COSName.getPDFName("ABCDEF+Some"));
        font.setItem(COSName.FIRST_CHAR, COSInteger.get(0));
        COSArray widths = new COSArray();
        for (int i = 0; i < 256; i++) {
            widths.add(COSInteger.get(500));
        }
        font.setItem(COSName.WIDTHS, widths);
        COSDictionary descriptor = new COSDictionary();
        descriptor.setItem(COSName.FLAGS, COSInteger.get(4));
        descriptor.setItem(program, page.stream("no font at all"));
        font.setItem(COSName.FONT_DESC, descriptor);
        return font;
    }

    private static COSDictionary composite(PageFiles page, COSDictionary font) {
        font.setItem(COSName.SUBTYPE, COSName.TYPE0);
        font.setItem(COSName.ENCODING, COSName.IDENTITY_H);
        COSDictionary descendant = new COSDictionary();
        descendant.setItem(COSName.SUBTYPE, COSName.CID_FONT_TYPE2);
        descendant.setItem(COSName.DW, COSInteger.get(500));
        COSArray widths = new COSArray();
        widths.add(COSInteger.get(1));
        COSArray list = new COSArray();
        list.add(COSInteger.get(500));
        list.add(COSInteger.get(500));
        widths.add(list);
        widths.add(COSInteger.get(3));
        widths.add(COSInteger.get(9));
        widths.add(COSInteger.get(500));
        descendant.setItem(COSName.W, widths);
        COSArray descendants = new COSArray();
        descendants.add(descendant);
        font.setItem(COSName.DESCENDANT_FONTS, descendants);
        return font;
    }

    private static String map(String lines) {
        return "/CIDInit /ProcSet findresource begin 12 dict begin begincmap\n"
                + "1 begincodespacerange <0000> <FFFF> endcodespacerange\n" + lines
                + "\nendcmap end end";
    }

    @Test
    void aStandardFontWithoutWidths() {
        found(check("(119,00)", (page, font) -> PageFiles.helvetica()));
        found(check("(119,00)", (page, font) -> {
            font.setItem(COSName.SUBTYPE, COSName.TYPE1);
            font.setItem(COSName.BASE_FONT, COSName.getPDFName("Times-Roman"));
            return font;
        }));
    }

    @Test
    void namesInTheDifferencesOfAnEncoding() {
        found(check("<0102030405 05>", (page, font) -> {
            COSArray differences = new COSArray();
            differences.add(COSInteger.get(1));
            for (String name : new String[] {"one", "one.tnum", "uni0039", "comma", "u0030"}) {
                differences.add(COSName.getPDFName(name));
            }
            COSDictionary encoding = new COSDictionary();
            encoding.setItem(COSName.DIFFERENCES, differences);
            font.setItem(COSName.ENCODING, encoding);
            return embedded(page, font, COSName.TYPE1, COSName.FONT_FILE);
        }));
    }

    @Test
    void theMapToUnicodeGoesBeforeTheEncoding() {
        found(check("(ABCDEF)", (page, font) -> {
            font.setItem(COSName.ENCODING, COSName.WIN_ANSI_ENCODING);
            font.setItem(COSName.TO_UNICODE, page.stream(map("2 beginbfchar <41> <0031>"
                    + " <42> <0031> endbfchar 1 beginbfrange <43> <46>"
                    + " [<0039> <002C> <0030> <0030>] endbfrange")));
            return embedded(page, font, COSName.TRUE_TYPE, COSName.FONT_FILE2);
        }));
    }

    @Test
    void aFontThatSaysNothingIsReadAsItsCodesAndBelievedOnlyWhereItMatches() {
        BiFunction<PageFiles, COSDictionary, COSDictionary> silent = (page, font) ->
                embedded(page, font, COSName.TYPE1, COSName.FONT_FILE3);
        found(check("(119,00)", silent));
        unreadable(check("(118,00)", silent));
    }

    @Test
    void aCompositeFontWithAMap() {
        found(check("<000100010002000300040004>", (page, font) -> {
            font.setItem(COSName.TO_UNICODE, page.stream(map("1 beginbfrange <0001> <0001>"
                    + " <0031> endbfrange 3 beginbfchar <0002> <0039> <0003> <002C>"
                    + " <0004> <0030> endbfchar")));
            return composite(page, font);
        }));
    }

    @Test
    void aCompositeFontWithoutAMapCannotBeRead() {
        unreadable(check("<000100010002000300040004>", PageFontsTest::composite));
    }

    @Test
    void aMapWithAHoleMakesEveryNumberOfThePageUncertain() {
        // The one is missing in the map, so the page reads "?? 9,00".
        unreadable(check("<000100010002000300040004>", (page, font) -> {
            font.setItem(COSName.TO_UNICODE, page.stream(map("3 beginbfchar <0002> <0039>"
                    + " <0003> <002C> <0004> <0030> endbfchar")));
            return composite(page, font);
        }));
    }

    @Test
    void anIconWithoutACharacterHidesNothing() {
        PageFiles page = PageFiles.page().text(80, 700, "Summe 118,00");
        page.font("F2", composite(page, new COSDictionary()));
        page.draw("BT /F2 10 Tf 50 700 Td <0001> Tj ET");
        assertEquals(PageCheck.Status.MISSING,
                PageFiles.check(page.save(), GROSS, "119.00").status());
    }

    @Test
    void anEncodingWrittenIntoTheFile() {
        found(check("<313139 2C 3030>", (page, font) -> {
            composite(page, font);
            font.setItem(COSName.ENCODING, page.stream(
                    "1 begincodespacerange <00> <7F> endcodespacerange 1 begincodespacerange"
                            + " <8000> <FFFF> endcodespacerange 1 begincidrange <20> <7E> 1"
                            + " endcidrange"));
            font.setItem(COSName.TO_UNICODE,
                    page.stream(map("1 beginbfrange <20> <7E> <0020> endbfrange")));
            return font;
        }));
    }

    @Test
    void anEncodingThatIsUnicode() {
        found(check("<003100310039002C00300030>", (page, font) -> {
            composite(page, font);
            font.setItem(COSName.ENCODING, COSName.getPDFName("UniGB-UCS2-H"));
            return font;
        }));
    }

    @Test
    void aFontOfDrawings() {
        PageFiles page = PageFiles.page();
        COSDictionary font = new COSDictionary();
        font.setItem(COSName.TYPE, COSName.FONT);
        font.setItem(COSName.SUBTYPE, COSName.getPDFName("Type3"));
        font.setItem(COSName.FONT_MATRIX, PageFiles.box(0.01, 0, 0, 0.01, 0, 0));
        font.setItem(COSName.FONT_BBOX, PageFiles.box(0, -20, 100, 80));
        font.setItem(COSName.FIRST_CHAR, COSInteger.get(32));
        COSArray widths = new COSArray();
        for (int i = 32; i < 127; i++) {
            widths.add(COSInteger.get(50));
        }
        font.setItem(COSName.WIDTHS, widths);
        font.setItem(COSName.ENCODING, COSName.WIN_ANSI_ENCODING);
        // The drawings are never run, so it does not matter that these never end.
        font.setItem(COSName.CHAR_PROCS, page.drawings("BT /F2 1 Tf (1) Tj ET", "zero", "one",
                "nine", "comma"));
        page.font("F2", font).draw("BT /F2 10 Tf 50 700 Td (119,00) Tj ET");
        PageCheck check = PageFiles.check(page.save(), GROSS, "119.00");
        assertEquals(PageCheck.Status.FOUND, check.status());
        PageBox box = check.occurrences().get(0).boxes().get(0);
        assertEquals(30, box.right() - box.left(), 0.01);
        assertTrue(box.top() - box.bottom() > 8 && box.top() - box.bottom() < 12);
    }

    /** The letters of this one fill the box of the font, which says nothing below the line. */
    @Test
    void aSpaceInAFontOfDrawingsIsNoColumn() {
        PageFiles page = PageFiles.page();
        COSDictionary font = new COSDictionary();
        font.setItem(COSName.TYPE, COSName.FONT);
        font.setItem(COSName.SUBTYPE, COSName.getPDFName("Type3"));
        font.setItem(COSName.FONT_MATRIX, PageFiles.box(0.001, 0, 0, 0.001, 0, 0));
        font.setItem(COSName.FONT_BBOX, PageFiles.box(0, 0, 600, 700));
        font.setItem(COSName.FIRST_CHAR, COSInteger.get(32));
        COSArray widths = new COSArray();
        for (int i = 32; i < 127; i++) {
            widths.add(COSInteger.get(600));
        }
        font.setItem(COSName.WIDTHS, widths);
        font.setItem(COSName.ENCODING, COSName.WIN_ANSI_ENCODING);
        font.setItem(COSName.CHAR_PROCS, page.drawings("0 0 600 700 re f", "zero", "one",
                "nine", "comma", "space"));
        page.font("F2", font).draw("BT /F2 10 Tf 50 700 Td (1 119,00) Tj ET");
        PageCheck check = PageFiles.check(page.save(), GROSS, "1119.00");
        assertEquals(PageCheck.Status.FOUND, check.status());
        PageBox box = check.occurrences().get(0).boxes().get(0);
        assertTrue(box.top() >= 706.9, "the box is as high as the letters: " + box);
    }

    @Test
    void aSpaceOfAWideFontSetsThousandsApart() {
        // In a typewriter font a space is as wide as a digit.
        COSDictionary courier = PageFiles.helvetica();
        courier.setItem(COSName.BASE_FONT, COSName.getPDFName("Courier"));
        PageFiles page = PageFiles.page().font("F2", courier)
                .draw("BT /F2 10 Tf 50 700 Td (1 119,00) Tj 0 -20 Td (1  119,00) Tj ET");
        byte[] pdf = page.save();
        assertEquals(1, PageFiles.check(pdf, GROSS, "1119.00").count());
        assertEquals(1, PageFiles.check(pdf, GROSS, "119.00").count());
    }
}

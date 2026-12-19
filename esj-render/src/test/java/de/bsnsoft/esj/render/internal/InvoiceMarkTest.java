package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.render.HtmlRenderer;
import de.bsnsoft.esj.render.InvoiceMark;
import de.bsnsoft.esj.render.Layout;
import de.bsnsoft.esj.render.PageSize;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import de.bsnsoft.esj.render.RenderTemplate;
import de.bsnsoft.esj.render.TemplateException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mark of a hybrid invoice: where it stands, what it says, and that it is not there
 * where nobody said that the pages go into a hybrid invoice.
 *
 * <p>The claims about the place are read off the paper. The mark is a block beside a title
 * that can be of any length, under a rule and over another one, and the one thing that must
 * not happen is that it stands on anything — so the case that decides it runs over every
 * instance of the conformance corpus, in both looks and in both layouts.
 */
class InvoiceMarkTest {

    /** What the mark of a document of the default edition says. */
    private static final String WORDS = "EN 16931:2017 via ESJ";

    /** The two looks that are drawn. */
    private static final List<InvoiceMark> DRAWN = List.of(InvoiceMark.FRAMED, InvoiceMark.PLAIN);

    /** The white the mark keeps from a rule over or under it, its own line counted. */
    private static final float RULE_AIR = 2f;

    static List<String> instances() {
        return Corpus.instances();
    }

    // ------------------------------------------------------------ whether it is drawn

    /**
     * A renderer does not know what becomes of its pages, so it claims nothing about them:
     * without the word of the caller the file is the one it always was, whatever look the
     * caller or the template names.
     */
    @Test
    void pagesNobodySaidGoIntoAHybridInvoiceCarryNoMark() {
        SemanticDocument document = Corpus.example("standard-invoice");
        for (Layout layout : Layout.values()) {
            RenderOptions plain = RenderOptions.defaults().withLayout(layout);
            byte[] expected = new PdfRenderer().render(document, plain);

            for (InvoiceMark mark : InvoiceMark.values()) {
                assertArrayEquals(expected,
                        new PdfRenderer().render(document, plain.withMark(mark)),
                        layout + " with " + mark + " and without the word of the caller");
            }
            assertArrayEquals(expected, new PdfRenderer().render(document,
                            plain.withTemplate(template("\"mark\": \"framed\""))),
                    layout + " on a template that asks for the mark");
            assertArrayEquals(expected, new PdfRenderer().render(document,
                            plain.withHybrid(true).withMark(InvoiceMark.OMIT)),
                    layout + " as a hybrid invoice whose mark is left out");
        }
    }

    /** The words are the same in every language, once in the file and on its first page. */
    @ParameterizedTest
    @EnumSource(RenderLanguage.class)
    void aHybridInvoiceSaysSoOnceAndOnItsFirstPage(RenderLanguage language) {
        SemanticDocument document = Corpus.example("multiple-lines");
        for (Layout layout : Layout.values()) {
            byte[] pdf = new PdfRenderer().render(document,
                    RenderOptions.defaults().withLanguage(language).withLayout(layout)
                            .withHybrid(true));

            assertTrue(Pdf.pages(pdf) > 1, layout + " takes more than one page");
            assertEquals(1, marked(pdf, 1).size(), layout + " says it on the first page");
            for (int page = 2; page <= Pdf.pages(pdf); page++) {
                assertEquals(List.of(), marked(pdf, page), layout + ", page " + page);
            }
        }
    }

    /** The caller wins over the template, and the template over the default. */
    @Test
    void theCallerDecidesThenTheTemplateThenTheDefault() {
        assertEquals(InvoiceMark.FRAMED, drawn(hybrid()), "the default");
        assertEquals(InvoiceMark.FRAMED, drawn(hybrid().withTemplate(template(""))),
                "a template that says nothing");
        for (Layout layout : Layout.values()) {
            RenderOptions options = hybrid().withLayout(layout);
            assertEquals(InvoiceMark.FRAMED,
                    drawn(options.withTemplate(template("\"mark\": \"framed\""))));
            assertEquals(InvoiceMark.PLAIN,
                    drawn(options.withTemplate(template("\"mark\": \"plain\""))));
            assertEquals(InvoiceMark.OMIT,
                    drawn(options.withTemplate(template("\"mark\": \"none\""))));
            assertEquals(InvoiceMark.PLAIN, drawn(options.withMark(InvoiceMark.PLAIN)
                    .withTemplate(template("\"mark\": \"none\""))));
            assertEquals(InvoiceMark.OMIT, drawn(options.withMark(InvoiceMark.OMIT)
                    .withTemplate(template("\"mark\": \"framed\""))));
        }
    }

    @Test
    void theTemplateMemberIsOneOfThreeWords() {
        assertEquals(InvoiceMark.FRAMED, template("").mark(), "framed where it says nothing");
        assertEquals(InvoiceMark.PLAIN, template("\"mark\": \"plain\"").mark());
        assertEquals(InvoiceMark.OMIT, template("\"mark\": \"none\"").mark());
        assertEquals(InvoiceMark.FRAMED, Templates.example("letter.json").mark(),
                "the example letter writes the default down");

        for (String written : List.of("\"stamp\"", "\"Framed\"", "\"\"", "true")) {
            TemplateException refused = assertThrows(TemplateException.class,
                    () -> template("\"mark\": " + written), written);
            assertTrue(refused.getMessage().contains("mark is"),
                    "the refusal names the member: " + refused.getMessage());
        }
    }

    /** The two renderings that are not a page of a PDF carry no mark whatever is said. */
    @Test
    void theHtmlPageCarriesNoMark() {
        SemanticDocument document = Corpus.example("minimal");

        assertEquals(new HtmlRenderer().render(document, RenderOptions.defaults()),
                new HtmlRenderer().render(document, hybrid().withMark(InvoiceMark.FRAMED)));
    }

    /** The options keep both members through every other change, and say them. */
    @Test
    void theOptionsCarryTheMark() {
        assertEquals(InvoiceMark.TEMPLATE, RenderOptions.defaults().mark());
        assertFalse(RenderOptions.defaults().hybrid());

        RenderOptions options = RenderOptions.defaults().withMark(InvoiceMark.PLAIN)
                .withHybrid(true).withLanguage(RenderLanguage.ENGLISH)
                .withPageSize(PageSize.LETTER).withMaxPages(7).withLayout(Layout.GENERIC)
                .withMaxHtmlBytes(9).withTemplate(Templates.example("letter.json"))
                .withPaymentCode(de.bsnsoft.esj.render.PaymentCode.OMIT);

        assertEquals(InvoiceMark.PLAIN, options.mark());
        assertTrue(options.hybrid());
        assertTrue(options.toString().contains("mark=PLAIN, hybrid=true"), options.toString());
        assertEquals(options, options.withMark(InvoiceMark.PLAIN));
        assertEquals(options.hashCode(), options.withHybrid(true).hashCode());
        assertFalse(options.equals(options.withHybrid(false)), "hybrid is a member");
        assertFalse(options.equals(options.withMark(InvoiceMark.FRAMED)), "and so is the mark");
        assertThrows(NullPointerException.class, () -> options.withMark(null));
    }

    // ------------------------------------------------------------ what it says and shows

    /** The year is the one of the edition, with and without amendments behind it. */
    @Test
    void theYearIsTheOneOfTheEditionTheDocumentNames() throws IOException {
        try (PDDocument pdf = new PDDocument()) {
            Fonts fonts = Fonts.embeddedIn(pdf);
            assertEquals("EN 16931:2017", TitleMark.of(InvoiceMark.FRAMED,
                    "EN16931-1:2017+A1:2019/AC:2020", RenderLanguage.GERMAN, fonts,
                    Palette.defaults()).standard());
            assertEquals("EN 16931:2031", TitleMark.of(InvoiceMark.PLAIN, "EN16931-1:2031",
                    RenderLanguage.GERMAN, fonts, Palette.defaults()).standard());
            assertNull(TitleMark.of(InvoiceMark.OMIT, "EN16931-1:2017", RenderLanguage.GERMAN,
                    fonts, Palette.defaults()), "a mark that is left out is none");
        }
    }

    /**
     * The mark is drawn in the heading colour of the template as long as small type can be
     * read in it on white paper, and in the text colour where it cannot.
     */
    @Test
    void aHeadingColourTooLightToReadGivesWayToTheTextColour() throws IOException {
        assertEquals(21.0, Ink.BLACK.contrastOnWhite(), 0.001);
        assertEquals(1.0, Ink.WHITE.contrastOnWhite(), 0.001);
        assertEquals(4.54, Ink.parse("#767676", "grey").contrastOnWhite(), 0.01);
        assertEquals(4.48, Ink.parse("#777777", "grey").contrastOnWhite(), 0.01);

        try (PDDocument pdf = new PDDocument()) {
            Fonts fonts = Fonts.embeddedIn(pdf);
            Ink blue = Ink.parse("#123a63", "heading");
            Ink yellow = Ink.parse("#f2c230", "heading");
            assertEquals(blue, TitleMark.of(InvoiceMark.FRAMED, "EN16931-1:2017",
                    RenderLanguage.GERMAN, fonts, headed(blue)).ink(), "a dark heading colour");
            assertEquals(Ink.BLACK, TitleMark.of(InvoiceMark.FRAMED, "EN16931-1:2017",
                    RenderLanguage.GERMAN, fonts, headed(yellow)).ink(), "a light one");
        }
    }

    /** It is set type and paths: no picture and no form. */
    @Test
    void theMarkBringsNoPicture() throws IOException {
        for (InvoiceMark look : DRAWN) {
            for (Layout layout : Layout.values()) {
                byte[] pdf = new PdfRenderer().render(Corpus.example("standard-invoice"),
                        hybrid().withLayout(layout).withMark(look));
                try (PDDocument document = Loader.loadPDF(pdf)) {
                    for (PDPage page : document.getPages()) {
                        assertFalse(page.getResources().getXObjectNames().iterator().hasNext());
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ where it leads

    /**
     * The mark is a link to the project, over the whole of it and no further. That link is
     * the one annotation and the one action in the file. PDF/A-3 wants the annotation printed
     * and not hidden; the page wants it without a border, because the mark is drawn already.
     */
    @Test
    void theMarkIsTheOneLinkOfTheFile() throws IOException {
        for (RenderLanguage language : RenderLanguage.values()) {
            for (Layout layout : Layout.values()) {
                for (InvoiceMark look : DRAWN) {
                    byte[] pdf = new PdfRenderer().render(Corpus.example("standard-invoice"),
                            hybrid().withLanguage(language).withLayout(layout).withMark(look));
                    String what = language + ", " + layout + ", " + look;

                    try (PDDocument document = Loader.loadPDF(pdf)) {
                        List<PDAnnotation> annotations = new ArrayList<>();
                        for (PDPage page : document.getPages()) {
                            annotations.addAll(page.getAnnotations());
                        }
                        assertEquals(1, annotations.size(), what);
                        PDAnnotationLink link = assertInstanceOf(PDAnnotationLink.class,
                                annotations.get(0), what);
                        assertEquals(link.getCOSObject(), document.getPage(0).getAnnotations()
                                .get(0).getCOSObject(), what + ": on the first page");
                        assertEquals("https://github.com/bsnsoft/esj",
                                assertInstanceOf(PDActionURI.class, link.getAction(), what)
                                        .getURI(), what);
                        assertEquals(4, link.getAnnotationFlags(), what + ": printed, no more");
                        assertEquals(List.of(0, 0, 0), link.getBorder().toCOSNumberIntegerList(),
                                what + ": no border");
                        assertEquals(language == RenderLanguage.GERMAN
                                ? "Link zum Projekt ESJ auf GitHub"
                                : "Link to the ESJ project on GitHub", link.getContents(), what);
                        Box mark = box(pdf);
                        PDRectangle over = link.getRectangle();
                        assertEquals(mark.left(), over.getLowerLeftX(), 0.6f, what);
                        assertEquals(mark.right(), over.getUpperRightX(), 0.6f, what);
                        assertTrue(over.getLowerLeftY() <= mark.bottom()
                                && over.getLowerLeftY() > mark.bottom() - 4f, what);
                        assertTrue(over.getUpperRightY() >= mark.top() - 0.1f
                                && over.getUpperRightY() < mark.top() + 4f, what);
                        assertEquals(1, actions(document), what + ": one action");
                    }
                }
            }
        }
    }

    /**
     * Over the whole corpus, and over a document whose values are addresses: a page without
     * the mark carries no annotation and the file no action, and with the mark there is the
     * one that leads to the project, whatever the invoice says.
     */
    @Test
    void noOtherPageAndNoOtherValueIsALink() throws IOException {
        List<SemanticDocument> documents = new ArrayList<>();
        instances().forEach(instance -> documents.add(Corpus.instance(instance)));
        documents.add(Corpus.example("standard-invoice").toBuilder()
                .set(SemanticPath.of("/BT-1"), SemanticValue.of("https://example.invalid/1"))
                .put("/BG-24/0/BT-122", "https://example.invalid/2")
                .put("/BG-24/0/BT-124", "https://example.invalid/3").build());
        for (SemanticDocument document : documents) {
            for (Layout layout : Layout.values()) {
                RenderOptions options = RenderOptions.defaults().withLayout(layout);
                try (PDDocument unmarked = Loader.loadPDF(
                        new PdfRenderer().render(document, options));
                     PDDocument omitted = Loader.loadPDF(new PdfRenderer().render(document,
                             options.withHybrid(true).withMark(InvoiceMark.OMIT)));
                     PDDocument marked = Loader.loadPDF(
                             new PdfRenderer().render(document, options.withHybrid(true)))) {
                    assertEquals(List.of(), addresses(unmarked));
                    assertEquals(0, actions(unmarked));
                    assertEquals(List.of(), addresses(omitted));
                    assertEquals(0, actions(omitted));
                    assertEquals(List.of(TitleMark.PROJECT), addresses(marked));
                    assertEquals(1, actions(marked));
                }
            }
        }
    }

    /** Returns where the annotations of all pages lead, one entry for each annotation. */
    private static List<String> addresses(PDDocument document) throws IOException {
        List<String> found = new ArrayList<>();
        for (PDPage page : document.getPages()) {
            for (PDAnnotation annotation : page.getAnnotations()) {
                found.add(annotation instanceof PDAnnotationLink link
                        && link.getAction() instanceof PDActionURI action
                        ? action.getURI() : annotation.getSubtype());
            }
        }
        return found;
    }

    /**
     * Counts the actions in every object of the file, wherever they hang: at an annotation,
     * at the catalogue as what happens when the file opens, or at a page.
     */
    private static int actions(PDDocument document) {
        int found = 0;
        for (COSObject object : objects(document)) {
            found += actions(object.getObject());
        }
        return found;
    }

    private static List<COSObject> objects(PDDocument document) {
        return document.getDocument().getXrefTable().keySet().stream()
                .map(document.getDocument()::getObjectFromPool).toList();
    }

    /** Counts the actions in a direct value; what it refers to is counted on its own. */
    private static int actions(COSBase value) {
        int found = 0;
        if (value instanceof COSArray array) {
            for (COSBase item : array) {
                found += actions(item);
            }
        } else if (value instanceof COSDictionary dictionary) {
            for (COSName key : List.of(COSName.A, COSName.AA, COSName.OPEN_ACTION)) {
                if (dictionary.containsKey(key)) {
                    found++;
                }
            }
            for (COSBase item : dictionary.getValues()) {
                found += actions(item);
            }
        }
        return found;
    }

    // ------------------------------------------------------------ where it stands

    /**
     * Over the whole corpus, in both looks and both layouts: the mark stands inside the text
     * width and ends with it, no text reaches into it or closer than the white a title
     * keeps, no rule and no filled area touches it, the rest of the page is written as it
     * was, and the rendering has the pages it had.
     */
    @ParameterizedTest
    @MethodSource("instances")
    void theMarkStandsOnNothingAndNothingStandsOnIt(String instance) {
        SemanticDocument document = Corpus.instance(instance);
        for (Layout layout : Layout.values()) {
            RenderOptions options = RenderOptions.defaults().withLayout(layout);
            byte[] unmarked = new PdfRenderer().render(document, options);
            for (InvoiceMark look : DRAWN) {
                byte[] pdf = new PdfRenderer().render(document,
                        options.withHybrid(true).withMark(look));

                String what = instance + ", " + layout + ", " + look;
                assertStandsFree(pdf, what);
                assertEquals(List.of(), Pdf.overprinted(pdf, 1), what);
                assertEquals(Pdf.pages(unmarked), Pdf.pages(pdf), what + ": the pages");
                assertEquals(Pdf.tight(Pdf.text(unmarked)), Pdf.tight(Pdf.text(pdf))
                        .replace(Pdf.tight(WORDS), ""), what + ": every word on them");
            }
        }
    }

    /**
     * The same on paper and in letters that move the title: US letter, the information block
     * in place of the reference line, no address field, a letterhead, a title with the line
     * of a preceding invoice under it, and a text width from that of a page down to one the
     * mark does not fit in.
     */
    @Test
    void theMarkStandsFreeWhereverTheTitleStands() {
        List<SemanticDocument> documents = List.of(Corpus.example("standard-invoice"),
                Corpus.example("credit-note"), titled("326",
                        "AR-2026-0000001234/Projekt Neubau Verwaltungsgebäude, Abschlag 12"));
        List<String> templates = new ArrayList<>(List.of("",
                "\"layout\": \"letter\", \"letter\": {\"information\": \"block\"}",
                "\"layout\": \"letter\", \"letter\": {\"addressWindow\": \"none\"}",
                "\"layout\": \"letter\", \"letter\": {\"addressWindow\": \"none\","
                        + " \"information\": \"block\"}",
                "\"layout\": \"generic\""));
        for (String layout : List.of("letter", "generic")) {
            for (int right = 100; right <= 380; right += 20) {
                templates.add("\"layout\": \"%s\", \"margins\": {\"first\": {\"left\": 60,"
                        .formatted(layout) + " \"right\": " + right + "}, \"following\":"
                        + " {\"left\": 60, \"right\": " + right + "}}");
            }
        }
        for (SemanticDocument document : documents) {
            for (PageSize size : PageSize.values()) {
                for (String members : templates) {
                    for (InvoiceMark look : DRAWN) {
                        byte[] pdf = new PdfRenderer().render(document, hybrid()
                                .withMark(look).withPageSize(size)
                                .withTemplate(template(members)));

                        assertStandsFree(pdf, look + " on " + size + " with " + members);
                        assertEquals(List.of(), Pdf.overprinted(pdf, 1),
                                look + " on " + size + " with " + members);
                    }
                }
            }
        }
    }

    /**
     * A title that does not fit beside the mark goes on under it at the full width, with the
     * white between the two on the first line.
     */
    @Test
    void aLongTitleWrapsBesideTheMarkAndRunsOnUnderIt() {
        SemanticDocument document = titled("386",
                "VR-2026-0000012345 Bauvorhaben Verwaltungsgebäude Nord, Bauabschnitt 2, Los 4");
        for (InvoiceMark look : DRAWN) {
            byte[] pdf = new PdfRenderer().render(document, hybrid().withMark(look));

            assertStandsFree(pdf, "a long title, " + look);
            Box mark = box(pdf);
            List<Pdf.Run> title = Pdf.runs(pdf, 1).stream()
                    .filter(run -> Math.abs(run.size() - 14f) < 0.1f).toList();
            assertEquals(2, title.size(), "the title takes two lines: " + title);
            assertTrue(title.get(0).right() <= mark.left() - TitleMark.TITLE_AIR + 0.1f,
                    "the first keeps its white: " + title.get(0).right() + " before "
                            + mark.left());
            assertTrue(title.get(1).right() > mark.left(),
                    "and the second has the full width: " + title.get(1));
        }
    }

    /**
     * Where the mark would leave the title less than half of the width, it takes a row of
     * its own at the right over the title; and where not even the mark fits, there is none.
     */
    @Test
    void inANarrowTextTheMarkTakesARowOfItsOwn() {
        SemanticDocument document = Corpus.example("standard-invoice");
        RenderOptions narrow = hybrid().withTemplate(template("""
                "margins": {"first": {"left": 60, "right": 300},
                            "following": {"left": 60, "right": 300}}"""));
        byte[] pdf = new PdfRenderer().render(document, narrow);

        Box mark = box(pdf);
        Pdf.Run title = run(pdf, "Rechnung RE-2026-0042");
        assertStandsFree(pdf, "a narrow text");
        assertTrue(mark.bottom() > title.top(), "the mark is over the title: " + mark.bottom()
                + " over " + title.top());
        assertEquals(PageSize.A4.width() - 300f, mark.right(), 0.5f, "at the right");

        RenderOptions tooNarrow = hybrid().withTemplate(template("""
                "margins": {"first": {"left": 60, "right": 420},
                            "following": {"left": 60, "right": 420}}"""));
        assertEquals(List.of(), marked(new PdfRenderer().render(document, tooNarrow), 1),
                "a text of 115 points has no place for the mark");
    }

    /** A first word the mark would cut sends the mark to a row of its own. */
    @Test
    void aNumberWithoutABreakIsNotCutForTheMark() {
        String number = "R".repeat(45);
        byte[] pdf = new PdfRenderer().render(titled("380", number),
                hybrid().withLayout(Layout.GENERIC));

        assertStandsFree(pdf, "a number of one long word");
        assertTrue(box(pdf).bottom() > run(pdf, number).top(), "the mark is over the number");
    }

    /** A document without a title has no title row, and so no mark. */
    @Test
    void aDocumentWithoutATitleHasNoMark() {
        SemanticDocument untitled = Corpus.example("minimal").toBuilder()
                .remove(SemanticPath.of("/BT-1")).remove(SemanticPath.of("/BT-3")).build();
        for (Layout layout : Layout.values()) {
            RenderOptions options = RenderOptions.defaults().withLayout(layout);

            assertArrayEquals(new PdfRenderer().render(untitled, options),
                    new PdfRenderer().render(untitled, options.withHybrid(true)),
                    layout + " of a document without a number and without a type");
        }
    }

    /**
     * The mark of the letter stands on the line of the title: the frame is centred on its
     * capitals, and without a frame the words share its baseline.
     */
    @Test
    void theMarkStandsOnTheLineOfTheTitle() {
        for (Layout layout : Layout.values()) {
            byte[] framed = new PdfRenderer().render(Corpus.example("standard-invoice"),
                    hybrid().withLayout(layout));
            byte[] plain = new PdfRenderer().render(Corpus.example("standard-invoice"),
                    hybrid().withLayout(layout).withMark(InvoiceMark.PLAIN));
            float title = run(framed, "RE-2026-0042").baseline();

            Box mark = box(framed);
            assertEquals(title + 6.7f, (mark.top() + mark.bottom()) / 2f, 0.05f,
                    layout + ": the middle of the frame");
            assertEquals(17f, mark.top() - mark.bottom(), 0.05f, layout + ": its height");
            assertEquals(title, run(plain, WORDS).baseline(), 0.05f,
                    layout + ": the words without a frame");
        }
    }

    // ------------------------------------------------------------ reading the page

    /** The place of the mark on a page, in points from the lower left corner. */
    private record Box(float left, float right, float bottom, float top) {

        /** Tells whether something that is not of the mark comes closer than some white. */
        boolean meets(float otherLeft, float otherRight, float otherBottom, float otherTop,
                      float beside, float over) {
            return otherRight > left - beside && otherLeft < right + beside
                    && otherTop > bottom - over && otherBottom < top + over;
        }
    }

    /** Returns the runs of a page that carry the words of the mark. */
    private static List<Pdf.Run> marked(byte[] pdf, int page) {
        return Pdf.runs(pdf, page).stream().filter(run -> run.text().contains("via ESJ"))
                .toList();
    }

    /** Returns the box of the mark on the first page: its words and the paths around them. */
    private static Box box(byte[] pdf) {
        List<Pdf.Run> words = marked(pdf, 1);
        assertEquals(1, words.size(), "the first page carries one mark: " + words);
        assertEquals(WORDS, words.get(0).text(), "and nothing else on its line of type");
        Pdf.Run run = words.get(0);
        float left = run.left();
        float right = run.right();
        float bottom = run.baseline();
        float top = run.top();
        for (Pdf.Mark path : Pdf.marks(pdf, 1)) {
            if (ofTheMark(path, run)) {
                left = Math.min(left, path.left());
                right = Math.max(right, path.right());
                bottom = Math.min(bottom, path.bottom());
                top = Math.max(top, path.top());
            }
        }
        assertTrue(left < run.left() - 8f, "the symbol stands before the words");
        return new Box(left, right, bottom, top);
    }

    /** Tells whether a path belongs to the mark: a shape of its size around its words. */
    private static boolean ofTheMark(Pdf.Mark path, Pdf.Run words) {
        return path.left() > words.left() - 26f && path.right() < words.right() + 7f
                && path.bottom() > words.baseline() - 7f && path.top() < words.baseline() + 13f
                && path.top() - path.bottom() > 1f;
    }

    /** Checks the one property of this class on the first page of a rendering. */
    private static void assertStandsFree(byte[] pdf, String what) {
        if (marked(pdf, 1).isEmpty()) {
            // A text narrower than the mark has none; what it says is checked elsewhere.
            assertFalse(Pdf.flat(pdf).contains("16931:2017 via"), what);
            return;
        }
        Box mark = box(pdf);
        Pdf.Run words = marked(pdf, 1).get(0);
        List<String> wrong = new ArrayList<>();
        for (Pdf.Run run : Pdf.runs(pdf, 1)) {
            if (!run.equals(words) && mark.meets(run.left(), run.right(), run.baseline(),
                    run.top(), TitleMark.TITLE_AIR - 0.1f, 1f)) {
                wrong.add("'" + run.text() + "' at " + run);
            }
        }
        float textRight = 0;
        for (Pdf.Mark path : Pdf.marks(pdf, 1)) {
            boolean rule = path.stroked() && path.top() - path.bottom() < 0.01f;
            if (rule) {
                textRight = Math.max(textRight, path.right());
            }
            if (!ofTheMark(path, words) && mark.meets(path.left(), path.right(),
                    path.bottom(), path.top(), 0f, RULE_AIR)) {
                wrong.add((rule ? "a rule at " : "an area at ") + path);
            }
        }
        assertEquals(List.of(), wrong, what + ": what the mark at " + mark + " stands on");
        assertEquals(textRight, mark.right(), 0.5f, what + ": it ends with the text");
    }

    /** Returns the one run of the first page that carries a text. */
    private static Pdf.Run run(byte[] pdf, String text) {
        // The number stands in the reference line and in the footer as well; the title is
        // the largest of them.
        return Pdf.runs(pdf, 1).stream().filter(run -> run.text().contains(text))
                .max(java.util.Comparator.comparing(Pdf.Run::size))
                .orElseThrow(() -> new AssertionError("no run says '" + text + "'"));
    }

    /** Returns how the mark of a rendering of the standard example is drawn. */
    private static InvoiceMark drawn(RenderOptions options) {
        byte[] pdf = new PdfRenderer().render(Corpus.example("standard-invoice"), options);
        if (marked(pdf, 1).isEmpty()) {
            return InvoiceMark.OMIT;
        }
        Box mark = box(pdf);
        return mark.right() > marked(pdf, 1).get(0).right() + 3f
                ? InvoiceMark.FRAMED : InvoiceMark.PLAIN;
    }

    private static RenderOptions hybrid() {
        return RenderOptions.defaults().withHybrid(true);
    }

    private static Palette headed(Ink heading) {
        Palette greys = Palette.defaults();
        return new Palette(greys.text(), greys.muted(), greys.rule(), heading,
                greys.tableHeaderFill(), greys.tableHeaderText());
    }

    /** Returns the standard example as a document of a type and a number. */
    private static SemanticDocument titled(String type, String number) {
        return Corpus.example("standard-invoice").toBuilder()
                .set(SemanticPath.of("/BT-3"), SemanticValue.of(type))
                .set(SemanticPath.of("/BT-1"), SemanticValue.of(number)).build();
    }

    private static RenderTemplate template(String members) {
        return Templates.of("{\"template\": \"esj-render-template/0.1\""
                + (members.isEmpty() ? "" : ", " + members) + "}");
    }
}

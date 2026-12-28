package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.render.FurtherDetails;
import de.bsnsoft.esj.render.Layout;
import de.bsnsoft.esj.render.NotPrinted;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import de.bsnsoft.esj.render.RenderTemplate;
import de.bsnsoft.esj.render.Rendering;
import de.bsnsoft.esj.render.TemplateException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The words a template puts over the columns of the invoice lines, and the letter to a
 * consumer they make possible: gross figures in short columns, the gross unit price in place
 * of the net one, and a report of what that leaves out.
 *
 * <p>The document is the consumer invoice of {@link Documents#grossB2cInvoice()}: two lines
 * at net unit prices of 84.03 and 16.80, shown to the buyer as 99.99 and 19.99.
 */
class LineColumnsTest {

    private static final String LETTER = "gross-letter.json";

    @ParameterizedTest
    @EnumSource(Layout.class)
    void aLabelIsWrittenAsItStandsAndTheOthersStay(Layout layout) {
        RenderTemplate template = columns("""
                "netAmount": {"label": {"de": "netto"}}""");

        List<String> header = header(render(Documents.grossB2cInvoice(), template, layout));

        assertTrue(header.contains("netto"), "the column has the template's word: " + header);
        assertFalse(String.join(" ", header).contains("Nettobetrag"),
                "and not the layout's: " + header);
        assertTrue(header.contains("Menge"), "a column left out keeps its word: " + header);
        assertTrue(String.join(" ", header).contains("Einzelpreis, netto (EUR)"),
                "with the currency where it is a column of figures: " + header);
    }

    @Test
    void aLanguageLeftOutKeepsTheWordOfTheLayout() {
        RenderTemplate template = columns("""
                "netAmount": {"label": {"de": "netto"}}""");

        String text = Pdf.flat(new PdfRenderer(Templates.withB2c()).render(
                Documents.grossB2cInvoice(), RenderOptions.defaults().withTemplate(template)
                        .withLanguage(RenderLanguage.ENGLISH)));

        assertTrue(text.contains(Word.COLUMN_NET_AMOUNT.in(RenderLanguage.ENGLISH) + " (EUR)"),
                "the English page has the English word of the layout");
    }

    /** A wider column holds on one line what the proportion of the layout wraps. */
    @Test
    void aWidthMakesRoomForAHeader() {
        String label = "\"label\": {\"de\": \"Einzelpreis ohne Umsatzsteuer\"}";

        List<String> narrow = header(render(Documents.grossB2cInvoice(),
                columns("\"unitPrice\": {" + label + "}"), Layout.LETTER));
        List<String> wide = header(render(Documents.grossB2cInvoice(),
                columns("\"unitPrice\": {" + label + ", \"width\": 4}"), Layout.LETTER));

        assertFalse(narrow.contains("Einzelpreis ohne Umsatzsteuer"), "it wraps: " + narrow);
        assertTrue(wide.contains("Einzelpreis ohne Umsatzsteuer"), "it does not: " + wide);
    }

    @Test
    void theHeaderOfTheLetterToAConsumerIsOneLine() {
        byte[] pdf = render(Documents.grossB2cInvoice(), Templates.example(LETTER),
                Layout.LETTER);

        assertEquals(List.of("Nr.", "Bezeichnung", "Menge", "Preis brutto (€)", "USt.",
                "USt. (€)", "netto (€)", "brutto (€)"), header(pdf),
                "eight short headers, none of them wrapped");
    }

    /** Every figure of the extension has a place on the letter and a name in its language. */
    @ParameterizedTest
    @EnumSource(RenderLanguage.class)
    void theLetterToAConsumerCallsNoFigureByItsRegistryName(RenderLanguage language) {
        Rendering rendering = new PdfRenderer(Templates.withB2c()).renderWithReport(
                Corpus.example("b2c-gross"), RenderOptions.defaults()
                        .withTemplate(Templates.example(LETTER)).withLanguage(language));
        String text = Pdf.flat(rendering.pdf());

        for (String word : List.of("Displayed", "B2C", Word.FURTHER_DETAILS.in(language))) {
            assertFalse(text.contains(word), word + " is not on the page: " + text);
        }
    }

    /** A total a template placed is an amount among amounts, marked or not. */
    @ParameterizedTest
    @ValueSource(strings = {"true", "false"})
    void aPlacedTotalOfALetterHasItsCurrency(String marked) {
        String text = Pdf.flat(render(Documents.grossB2cInvoice(), placed("true", marked),
                Layout.LETTER));

        assertTrue(text.contains("319,96 EUR"), "the currency stands behind it: " + text);
    }

    @Test
    void theDisplayedPriceTakesTheColumnOfTheNetOneAndTheReportSaysSo() {
        Rendering rendering = report(Documents.grossB2cInvoice(), FurtherDetails.NONE);
        String text = Pdf.flat(rendering.pdf());

        for (String figure : List.of("99,99", "299,97", "19,99", "252,09", "16,80", "268,89",
                "51,09", "319,98")) {
            assertTrue(Pdf.shows(text, figure), figure + " is on the page: " + text);
        }
        assertFalse(Pdf.shows(text, "84,03"), "the net unit price is not: " + text);
        assertEquals(List.of("/BG-25/0/BG-29/BT-146", "/BG-25/1/BG-29/BT-146"),
                replaced(rendering), "and the report names it for every line");
    }

    /** What a price is a price for stands in the net column, so the column stays. */
    @ParameterizedTest
    @CsvSource({"100, H87, je 100 Stück", "100, , je 100", "1, KGM, "})
    void aPriceOfMoreThanOneKeepsTheNetColumn(String quantity, String unit, String shown) {
        Rendering rendering = report(priced(quantity, unit), FurtherDetails.NONE);
        String text = Pdf.flat(rendering.pdf());

        assertTrue(Pdf.shows(text, "84,03"), "the net unit price is on the page: " + text);
        assertTrue(Pdf.shows(text, "16,80"), "in every line: " + text);
        assertTrue(shown == null || text.contains(shown), "with its quantity: " + text);
        assertEquals(List.of(), replaced(rendering), "and nothing took its place");
    }

    /** A price of one of the unit of the line is what a unit price is. */
    @ParameterizedTest
    @CsvSource({"1, H87", "1.0, H87", "1, "})
    void aPriceOfOneIsReplacedAndItsQuantityIsNothingToReport(String quantity, String unit) {
        Rendering rendering = report(priced(quantity, unit), FurtherDetails.NONE);

        assertEquals(List.of("/BG-25/0/BG-29/BT-146", "/BG-25/1/BG-29/BT-146"),
                replaced(rendering), "the price is reported, line by line");
        assertTrue(rendering.notPrinted().stream().noneMatch(one ->
                one.path().toString().matches(".*/BT-1(49|50)")),
                "and the quantity of one is not: " + rendering.notPrinted());
    }

    private static SemanticDocument priced(String quantity, String unit) {
        SemanticDocument.Builder builder = SemanticDocument.builder();
        Documents.grossB2cInvoice().values().forEach(builder::put);
        builder.put("/BG-25/0/BG-29/BT-149", quantity);
        if (unit != null) {
            builder.put("/BG-25/0/BG-29/BT-150", unit);
        }
        return builder.build();
    }

    @Test
    void aLetterOfEverythingHangsTheNetPriceUnderItsLine() {
        Rendering rendering = report(Documents.grossB2cInvoice(), FurtherDetails.ALL);

        assertTrue(Pdf.shows(Pdf.text(rendering.pdf()), "84,03"), "the price is on the page");
        assertEquals(List.of(), rendering.notPrinted(), "and nothing is reported");
    }

    @Test
    void theGenericLayoutHangsItThereWithoutBeingAsked() {
        byte[] pdf = render(Documents.grossB2cInvoice(), Templates.example(LETTER),
                Layout.GENERIC);

        assertTrue(Pdf.shows(Pdf.text(pdf), "84,03"), "a proof of the document prints it");
    }

    /** One line without a displayed price keeps the net one for all of them. */
    @Test
    void aLineWithoutADisplayedPriceKeepsTheNetColumn() {
        SemanticDocument.Builder builder = SemanticDocument.builder();
        Documents.grossB2cInvoice().values().forEach((path, value) -> {
            if (!path.equals(SemanticPath.of("/BG-25/1/BT-B2C-001"))) {
                builder.put(path, value);
            }
        });

        Rendering rendering = report(builder.build(), FurtherDetails.NONE);

        assertTrue(Pdf.shows(Pdf.text(rendering.pdf()), "84,03"),
                "the net unit price has its column");
        assertEquals(List.of(), replaced(rendering), "and nothing took its place");
    }

    @Test
    void aBusinessInvoiceOnTheSameTemplateIsNet() {
        Rendering rendering = report(Corpus.example("standard-invoice"), FurtherDetails.NONE);

        assertTrue(Pdf.flat(rendering.pdf()).contains("Einzelpreis, netto"),
                "the net unit price has its column");
        assertEquals(List.of(), replaced(rendering), "and nothing took its place");
    }

    @Test
    void aFigureWithoutAMarkIsCalledByItsLabelAlone() {
        String text = Pdf.flat(render(Documents.grossB2cInvoice(), Templates.example(LETTER),
                Layout.LETTER));

        assertFalse(text.contains("(" + Word.DISPLAYED.in(RenderLanguage.GERMAN)),
                "no column is marked: " + text);
    }

    /** Without a mark the label is what says that a figure was displayed. */
    @ParameterizedTest
    @ValueSource(strings = {"", ", \"label\": {}", ", \"label\": {\"de\": \" \"}"})
    void aFigureWithoutAMarkNeedsALabel(String label) {
        TemplateException refused = assertThrows(TemplateException.class, () -> Templates.of("""
                {"template": "esj-render-template/0.1", "extensionTerms": [
                  {"term": "BT-B2C-002", "position": "line.amount", "marked": false%s}]}"""
                .formatted(label)));

        assertTrue(refused.getMessage().contains("BT-B2C-002")
                && refused.getMessage().contains("label"),
                "the refusal names the term and the member: " + refused.getMessage());
    }

    /** In a language the label leaves out, the word of the registry carries the mark. */
    @Test
    void theMarkStaysInALanguageWithoutALabel() {
        String english = Pdf.text(new PdfRenderer(Templates.withB2c()).render(
                Documents.grossB2cInvoice(), RenderOptions.defaults()
                        .withTemplate(placed("false", "false"))
                        .withLanguage(RenderLanguage.ENGLISH)));

        assertTrue(Pdf.shows(english, "(" + Word.DISPLAYED.in(RenderLanguage.ENGLISH)),
                "the figure is marked: " + english);
        assertTrue(Pdf.shows(english, Word.DISPLAYED_NOTE.in(RenderLanguage.ENGLISH)),
                "and the sentence stands under the block");
    }

    /** The sentence under a block stays as long as one figure of the block is marked. */
    @ParameterizedTest
    @EnumSource(Layout.class)
    void theSentenceStandsUnderABlockWithAMarkedFigureOnly(Layout layout) {
        String note = Word.DISPLAYED_NOTE.in(RenderLanguage.GERMAN);

        assertFalse(Pdf.shows(Pdf.text(render(Documents.grossB2cInvoice(),
                placed("false", "false"), layout)), note), "nothing is marked");
        assertTrue(Pdf.shows(Pdf.text(render(Documents.grossB2cInvoice(),
                placed("false", "true"), layout)), note), "a row of the totals is");
        assertTrue(Pdf.shows(Pdf.text(render(Documents.grossB2cInvoice(),
                placed("true", "false"), layout)), note), "a column of the lines is");
    }

    /** The symbol stands wherever the layout wrote the code, in the headers and the amounts. */
    @ParameterizedTest
    @EnumSource(Layout.class)
    void aTemplateMayAskForTheSymbolOfTheCurrency(Layout layout) {
        SemanticDocument document = Corpus.example("standard-invoice");
        String code = Pdf.flat(render(document, currency("code"), layout));
        String symbol = Pdf.flat(render(document, currency("symbol"), layout));

        assertTrue(code.contains("(EUR)") && !code.contains("€"), "the code: " + code);
        assertTrue(symbol.contains("(€)"), "the header has the symbol: " + symbol);
        assertFalse(symbol.contains("(EUR)"), "and not the code: " + symbol);
        if (layout == Layout.LETTER) {
            assertTrue(symbol.contains("2.915,50 €"), "and so have the totals: " + symbol);
            assertFalse(symbol.contains("EUR"), "the code stands nowhere: " + symbol);
        }
    }

    /** A dollar sign names more than one currency, so a dollar amount keeps its code. */
    @ParameterizedTest
    @ValueSource(strings = {"USD", "CHF", "JPY"})
    void aCurrencyWithoutASymbolOfItsOwnKeepsItsCode(String code) {
        SemanticDocument.Builder builder = SemanticDocument.builder();
        Corpus.example("standard-invoice").values().forEach((path, value) -> {
            if (!path.equals(SemanticPath.of("/BT-5"))) {
                builder.put(path, value);
            }
        });
        builder.put("/BT-5", code);

        String text = Pdf.flat(render(builder.build(), currency("symbol"), Layout.LETTER));

        assertTrue(text.contains("2.915,50 " + code), "the code stands there: " + text);
    }

    @Test
    void theCurrencyIsWrittenInOneOfTwoWays() {
        TemplateException refused = assertThrows(TemplateException.class,
                () -> currency("sign"));

        assertTrue(refused.getMessage().contains("code or symbol"),
                "the refusal names both: " + refused.getMessage());
    }

    private static RenderTemplate currency(String word) {
        return Templates.of("{\"template\": \"esj-render-template/0.1\", \"currency\": \""
                + word + "\"}");
    }

    @Test
    void onlyAFigureAtTheUnitPriceReplacesIt() {
        TemplateException refused = assertThrows(TemplateException.class, () -> Templates.of("""
                {"template": "esj-render-template/0.1", "extensionTerms": [
                  {"term": "BT-B2C-002", "position": "line.amount", "replaces": true}]}"""));

        assertTrue(refused.getMessage().contains("line.unitPrice"),
                "the refusal names the place: " + refused.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "100.5", "1e39"})
    void aWidthIsAProportion(String width) {
        assertThrows(TemplateException.class,
                () -> columns("\"item\": {\"width\": " + width + "}"));
        assertThrows(TemplateException.class, () -> Templates.of("""
                {"template": "esj-render-template/0.1", "extensionTerms": [
                  {"term": "BT-B2C-001", "position": "line.unitPrice", "width": %s}]}"""
                .formatted(width)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"marked", "replaces"})
    void aSwitchOfAPlacementIsTrueOrFalse(String member) {
        TemplateException refused = assertThrows(TemplateException.class, () -> Templates.of("""
                {"template": "esj-render-template/0.1", "extensionTerms": [
                  {"term": "BT-B2C-001", "position": "line.unitPrice", "%s": "no"}]}"""
                .formatted(member)));

        assertTrue(refused.getMessage().contains(member),
                "the refusal names the member: " + refused.getMessage());
    }

    private static RenderTemplate columns(String members) {
        return Templates.of("{\"template\": \"esj-render-template/0.1\", \"lineColumns\": {"
                + members + "}}");
    }

    /** Returns a template with one figure in the lines and one among the totals. */
    private static RenderTemplate placed(String line, String totals) {
        return Templates.of("""
                {"template": "esj-render-template/0.1", "extensionTerms": [
                  {"term": "BT-B2C-002", "position": "line.amount", "type": "Amount",
                   "label": {"de": "brutto"}, "marked": %s},
                  {"term": "BT-B2C-010", "position": "totals", "type": "Amount",
                   "label": {"de": "Bruttogesamtbetrag"}, "marked": %s}]}"""
                .formatted(line, totals));
    }

    private static byte[] render(SemanticDocument document, RenderTemplate template,
                                 Layout layout) {
        return new PdfRenderer(Templates.withB2c()).render(document,
                RenderOptions.defaults().withTemplate(template).withLayout(layout));
    }

    private static Rendering report(SemanticDocument document, FurtherDetails details) {
        return new PdfRenderer(Templates.withB2c()).renderWithReport(document,
                RenderOptions.defaults().withTemplate(Templates.example(LETTER))
                        .withFurtherDetails(details));
    }

    private static List<String> replaced(Rendering rendering) {
        return rendering.notPrinted().stream()
                .filter(one -> one.reason() == NotPrinted.Reason.REPLACED)
                .map(one -> one.path().toString()).toList();
    }

    /** Returns the runs of the column header, from left to right within a row of it. */
    private static List<String> header(byte[] pdf) {
        float heading = 0;
        float firstRow = 0;
        for (Pdf.Run run : Pdf.runs(pdf, 1)) {
            if (run.text().equals(Word.LINES.in(RenderLanguage.GERMAN))) {
                heading = run.baseline();
            } else if (run.text().equals("Shower fitting")) {
                firstRow = run.top();
            }
        }
        List<String> runs = new ArrayList<>();
        for (Pdf.Run run : Pdf.runs(pdf, 1)) {
            if (run.top() < heading && run.top() > firstRow) {
                runs.add(run.text());
            }
        }
        assertFalse(runs.isEmpty(), "the table has a header");
        return runs;
    }
}

package de.bsnsoft.esj.render.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.Codes;
import de.bsnsoft.esj.render.FurtherDetails;
import de.bsnsoft.esj.render.NotPrinted;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * The VAT of a letter and of its text: one row per breakdown among the totals, figures only,
 * and under the block what the VAT is in words.
 */
class LetterVatTest {

    private static final String RATE = "/BG-23/0/BT-119";
    private static final String TEXT = "/BG-23/0/BT-120";
    private static final String CODE = "/BG-23/0/BT-121";

    // ---------------------------------------------------------------- the rows

    /** An invoice with one rate reads as its net total, its VAT and its gross total. */
    @Test
    void anInvoiceWithOneRateNamesNoFigureTwice() {
        for (String text : german(invoice())) {
            assertTrue(text.contains("Gesamtsumme netto 2.450,00 EUR Umsatzsteuer 19 % 465,50 EUR"
                    + " Gesamtsumme brutto 2.915,50 EUR"), text);
            assertFalse(text.contains("Regelsteuersatz"), "the rate says it: " + text);
        }
        for (String text : english(invoice())) {
            assertTrue(text.contains("Invoice total amount without VAT 2,450.00 EUR VAT 19 %"
                    + " 465.50 EUR Invoice total amount with VAT 2,915.50 EUR"), text);
        }
    }

    /** With two rates each row says what it was charged on, and their sum follows. */
    @Test
    void everyOneOfSeveralRatesSaysWhatItWasChargedOn() {
        SemanticDocument document = twoBreakdowns("S", "19", "7");

        for (String text : german(document)) {
            assertTrue(text.contains("Umsatzsteuer 19 % auf 1.000,00 EUR 190,00 EUR Umsatzsteuer"
                    + " 7 % auf 500,00 EUR 35,00 EUR Summe Umsatzsteuer 225,00 EUR"), text);
        }
        for (String text : english(document)) {
            assertTrue(text.contains("VAT 19 % on 1,000.00 EUR 190.00 EUR VAT 7 % on 500.00 EUR"
                    + " 35.00 EUR Invoice total VAT amount 225.00 EUR"), text);
        }
    }

    /**
     * What is left out is a number and not a spelling, and a number that differs from the one
     * beside it is printed: a wrong invoice has to look wrong.
     */
    @Test
    void aFigureThatDiffersIsPrinted() {
        for (String text : german(with("/BG-23/0/BT-116", "2450.00", "/BG-22/BT-110", "465.50"))) {
            assertTrue(text.contains("Umsatzsteuer 19 % 465,50 EUR"), text);
            assertFalse(text.contains("Summe Umsatzsteuer"), text);
        }
        for (String text : german(with("/BG-23/0/BT-116", "2400"))) {
            assertTrue(text.contains("Umsatzsteuer 19 % auf 2.400,00 EUR 465,50 EUR"
                    + " Gesamtsumme brutto"), "the taxable amount alone: " + text);
        }
        for (String text : german(with("/BG-22/BT-110", "465.49"))) {
            assertTrue(text.contains("Umsatzsteuer 19 % 465,50 EUR Summe Umsatzsteuer 465,49 EUR"),
                    "the VAT total alone: " + text);
        }
    }

    /** A breakdown that lacks a value shows the others, and a row never says nothing. */
    @Test
    void aBreakdownWithGapsShowsWhatItHas() {
        for (String text : german(without("/BG-23/0/BT-117"))) {
            assertTrue(text.contains("Umsatzsteuer 19 % auf 2.450,00 EUR Summe Umsatzsteuer"
                    + " 465,50 EUR"), "no tax amount: " + text);
        }
        for (String text : german(without("/BG-23/0/BT-116"))) {
            assertTrue(text.contains("Umsatzsteuer 19 % 465,50 EUR Gesamtsumme brutto"),
                    "no taxable amount: " + text);
        }
        for (String text : german(without("/BG-22/BT-109"))) {
            assertTrue(text.contains("Umsatzsteuer 19 % auf 2.450,00 EUR 465,50 EUR"),
                    "no net total to repeat: " + text);
        }
        for (String text : german(without(RATE))) {
            assertTrue(text.contains("Umsatzsteuer 465,50 EUR"), "no rate: " + text);
            assertTrue(text.contains(" Regelsteuersatz "), "so the category is named: " + text);
        }
        for (String text : german(without("/BG-23/0/BT-118"))) {
            assertTrue(text.contains("Umsatzsteuer 19 % 465,50 EUR"), "no category: " + text);
        }
    }

    /** The category code stands behind the rate in a letter that shows codes. */
    @Test
    void aLetterWithCodesHasTheCategoryBehindTheRate() {
        RenderOptions codes = RenderOptions.defaults().withCodes(Codes.SHOWN);

        assertTrue(letter(invoice(), codes).contains("Umsatzsteuer 19 % (S) 465,50 EUR"));
        String exempt = letter(category("AE", "Reverse charge", null), codes);
        assertTrue(exempt.contains("Umsatzsteuer 0 % (AE) 0,00 EUR"), exempt);
        assertTrue(exempt.contains("Steuerschuldnerschaft des Leistungsempfängers: Reverse"
                + " charge "), "and not in the sentence: " + exempt);
        String several = letter(twoBreakdowns("E", "0", "0"), codes);
        assertTrue(several.contains("Umsatzsteuer 0 % (E) auf 1.000,00 EUR"), several);
        assertTrue(several.contains("Umsatzsteuer 0 % auf 1.000,00 EUR: steuerfrei"), several);
    }

    /** A breakdown in a currency of its own, which the 2026 edition has, is written in it. */
    @Test
    @EnabledIf("carries2026")
    void aBreakdownInItsOwnCurrencyIsWrittenInIt() {
        Registry registry = Registry.forEdition("2026");
        SemanticDocument document = Corpus.example("edition-2026").toBuilder()
                .set(SemanticPath.of("/BT-5"), SemanticValue.of("EUR"))
                .set(SemanticPath.of("/BG-23/0/BT-184"), SemanticValue.of("SEK"))
                .set(SemanticPath.of("/BG-23/0/BT-116"), SemanticValue.of("1234.00"))
                .set(SemanticPath.of("/BG-23/0/BT-117"), SemanticValue.of("308.50"))
                .set(SemanticPath.of("/BG-22/BT-109"), SemanticValue.of("1234.00"))
                .set(SemanticPath.of("/BG-22/BT-110"), SemanticValue.of("308.50")).build();

        String text = Pdf.flat(new PdfRenderer(registry).render(document,
                RenderOptions.defaults().withLanguage(RenderLanguage.ENGLISH)));

        assertTrue(text.contains("on 1,234.00 SEK 308.50 SEK"),
                "the same number in another currency is another amount: " + text);
        assertTrue(text.contains("Invoice total VAT amount 308.50 EUR"), text);
    }

    static boolean carries2026() {
        return Registry.editionKeys().contains("2026");
    }

    // ---------------------------------------------------------------- the sentence

    /**
     * The reason stands alone where it says the name of the category, whatever its case is,
     * and the name where it says the reason: a page says a thing once. Otherwise the name
     * leads, so that a German page has the German words.
     */
    @Test
    void theSentenceCarriesTheNameOfTheCategory() {
        String reverse = "Steuerschuldnerschaft des Leistungsempfängers";
        assertSentence(reverse + " (Reverse Charge)", "VAT Reverse charge: " + reverse
                + " (Reverse Charge)", "AE", reverse + " (Reverse Charge)", "VATEX-EU-AE");
        assertSentence(reverse + ": Reverse charge", "VAT Reverse charge",
                "AE", "Reverse charge", null);
        assertSentence(reverse + ": reverse\ncharge.".replace("\n", " "), "VAT Reverse charge",
                "AE", "reverse\ncharge.", null);
        assertSentence(reverse + ": Reverse charges", "VAT Reverse charge: Reverse charges",
                "AE", "Reverse charges", null);
        assertSentence("Es gilt die STEUERSCHULDNERSCHAFT des Leistungsempfängers.",
                "VAT Reverse charge: Es gilt die STEUERSCHULDNERSCHAFT des Leistungsempfängers.",
                "AE", "Es gilt die STEUERSCHULDNERSCHAFT des\nLeistungsempfängers.", null);
        assertSentence("Steuerfrei: als gemeinnützig anerkannt",
                "Exempt from tax: als gemeinnützig anerkannt", "E", "als gemeinnützig anerkannt",
                null);
        assertSentence("Steuerfrei: steuerfreie Heilbehandlung",
                "Exempt from tax: steuerfreie Heilbehandlung", "E", "steuerfreie Heilbehandlung",
                null);
        assertSentence("Nullsatz", "Zero rated goods", "Z", null, null);
    }

    /** The code of the reason stands in the sentence where no text does, and only there. */
    @Test
    void theCodeOfTheReasonStandsInForItsText() {
        assertSentence("Steuerfrei (VATEX-EU-132-1I)", "Exempt from tax (VATEX-EU-132-1I)", "E",
                null, "VATEX-EU-132-1I");
        assertSentence("Steuerfrei (VATEX-EU-132-1I)", "Exempt from tax (VATEX-EU-132-1I)", "E",
                " ", "VATEX-EU-132-1I");

        SemanticDocument both = category("E", "Heilbehandlung", "VATEX-EU-132-1C");
        assertTrue(new PdfRenderer().renderWithReport(both, RenderOptions.defaults())
                .notPrinted().contains(new NotPrinted(SemanticPath.of(CODE),
                        NotPrinted.Reason.TECHNICAL)), "beside the text it is reported");
        assertFalse(new PdfRenderer().renderWithReport(
                        category("E", null, "VATEX-EU-132-1C"), RenderOptions.defaults())
                .notPrinted().stream().anyMatch(left -> left.path().term().equals("BT-121")),
                "and in the sentence it is not");
        for (String text : german(both)) {
            assertFalse(text.contains("VATEX"), text);
        }
    }

    /** A category no table names is written as its code, and a reason without one stands alone. */
    @Test
    void oddDataStillMakesASentence() {
        assertSentence("x: Some reason", "x: Some reason", "x", "Some reason", null);
        for (String text : german(with("/BG-23/0/BT-120", "Ein Grund"))) {
            assertTrue(text.contains("Regelsteuersatz: Ein Grund"),
                    "a reason beside a standard rate is not lost: " + text);
        }
        SemanticDocument.Builder none = category("E", "Ein Grund", null).toBuilder();
        none.remove(SemanticPath.of("/BG-23/0/BT-118"));
        for (String text : german(none.build())) {
            assertTrue(text.contains("2.450,00 EUR Ein Grund "), text);
        }
    }

    /** Among several breakdowns a sentence says which row it is about, with one colon. */
    @Test
    void aSentenceAmongSeveralSaysWhichRowItIsAbout() {
        SemanticDocument document = twoBreakdowns("E", "19", "0").toBuilder()
                .set(SemanticPath.of("/BG-23/0/BT-118"), SemanticValue.of("S"))
                .put("/BG-23/1/BT-120", "als gemeinnützig anerkannt").build();

        for (String text : german(document)) {
            assertTrue(text.contains("Umsatzsteuer 0 % auf 500,00 EUR: steuerfrei, als"
                    + " gemeinnützig anerkannt"), text);
            assertFalse(text.contains("1.000,00 EUR: "), "none for the standard rate: " + text);
        }
        for (String text : english(document)) {
            assertTrue(text.contains("VAT 0 % on 500.00 EUR: Exempt from tax, als gemeinnützig"
                    + " anerkannt"), text);
        }
    }

    /** A letter of everything writes both figures, and the code under the closing heading. */
    @Test
    void aLetterOfEverythingLeavesNoFigureOut() {
        String text = letter(category("E", "Heilbehandlung", "VATEX-EU-132-1C"),
                RenderOptions.defaults().withFurtherDetails(FurtherDetails.ALL));

        assertTrue(text.contains("Umsatzsteuer 0 % auf 2.450,00 EUR 0,00 EUR Summe Umsatzsteuer"
                + " 0,00 EUR"), text);
        assertTrue(text.contains("(/BG-23/0/BT-121) VATEX-EU-132-1C"), text);
    }

    /**
     * The sentence is a paragraph of the letter: at the left margin, in the size of the notes,
     * under the amount due and over the tax representative and the payment.
     */
    @Test
    void theSentenceStandsUnderTheBlockAtTheLeftMargin() {
        SemanticDocument document = category("E", "Heilbehandlung nach § 4 Nr. 14 UStG", null)
                .toBuilder().put("/BG-11/BT-62", "Fiscalia SARL").build();

        byte[] pdf = new PdfRenderer().render(document, RenderOptions.defaults());

        List<Pdf.Run> runs = new ArrayList<>();
        for (int page = 1; page <= Pdf.pages(pdf); page++) {
            runs.addAll(Pdf.runs(pdf, page));
        }
        Pdf.Run sentence = saying(runs, "Steuerfrei: Heilbehandlung nach § 4 Nr. 14 UStG");
        Pdf.Run note = saying(runs, "Delivery and performance according to contract RV-2025-118.");
        assertEquals(note.left(), sentence.left(), 0.1f, "at the left margin");
        assertEquals(note.size(), sentence.size(), 0.01f, "as large as a note");
        assertTrue(runs.indexOf(sentence) > runs.indexOf(saying(runs, "Fälliger Betrag")));
        assertTrue(runs.indexOf(sentence) < runs.indexOf(saying(runs, "Fiscalia SARL")));
        assertTrue(runs.indexOf(sentence) < runs.indexOf(saying(runs, "Zahlungsanweisungen")));
    }

    /** The sentence stays on the page of the totals, wherever the lines leave them. */
    @Test
    void theSentenceStaysOnThePageOfTheTotals() {
        for (int lines = 1; lines <= 24; lines++) {
            byte[] pdf = new PdfRenderer().render(exempt(Documents.withDetailedLines(lines),
                    "Heilbehandlung"), RenderOptions.defaults());

            for (int page = 1; page <= Pdf.pages(pdf); page++) {
                String text = Pdf.textOfPage(pdf, page);
                assertEquals(text.contains("Fälliger Betrag"),
                        text.contains("Steuerfrei: Heilbehandlung"),
                        lines + " lines, page " + page);
                assertEquals(List.of(), Pdf.overprinted(pdf, page), lines + " lines");
            }
        }
    }

    /** A reason no page can hold runs on over as many as it takes, whole and over nothing. */
    @Test
    void aReasonLongerThanAPageRunsOn() {
        StringBuilder reason = new StringBuilder();
        for (int word = 0; word < 2000; word++) {
            reason.append("Grund").append(word).append(' ');
        }
        byte[] pdf = new PdfRenderer().render(
                exempt(Documents.withDetailedLines(5), reason.toString().strip()),
                RenderOptions.defaults());

        String text = Pdf.flat(pdf);
        for (int word = 0; word < 2000; word++) {
            assertTrue(text.contains("Grund" + word + " "), "word " + word);
        }
        for (int page = 1; page <= Pdf.pages(pdf); page++) {
            assertEquals(List.of(), Pdf.overprinted(pdf, page), "page " + page);
        }
    }

    // ---------------------------------------------------------------- the other sums

    /** Four sums are a row only where they are not zero. Any other total is one at zero too. */
    @Test
    void aSumThatIsZeroIsNoRow() {
        SemanticDocument zero = with("/BG-22/BT-107", "0", "/BG-22/BT-108", "0.00",
                "/BG-22/BT-113", "-0.00", "/BG-22/BT-114", "0.0");
        for (String text : german(zero)) {
            assertFalse(text.contains(" 0,00 EUR"), text);
            assertFalse(text.contains("/BG-22"), text);
        }
        assertEquals(List.of("/BG-22/BT-107", "/BG-22/BT-108", "/BG-22/BT-113", "/BG-22/BT-114"),
                new PdfRenderer().renderWithReport(zero, RenderOptions.defaults()).notPrinted()
                        .stream().filter(left -> left.reason() == NotPrinted.Reason.ZERO)
                        .map(left -> left.path().toString()).toList(), "a caller is told");
        assertEquals(List.of(), new PdfRenderer().renderWithReport(zero, RenderOptions.defaults()
                .withFurtherDetails(FurtherDetails.ALL)).notPrinted(), "unless all is printed");
        assertEquals(4, letter(zero, RenderOptions.defaults()
                .withFurtherDetails(FurtherDetails.ALL)).split("0,00 EUR", -1).length
                - letter(invoice(), RenderOptions.defaults()
                .withFurtherDetails(FurtherDetails.ALL)).split("0,00 EUR", -1).length,
                "a letter of everything has the four");

        for (String text : german(with("/BG-22/BT-113", "0.01", "/BG-22/BT-114", "-0.01"))) {
            assertTrue(text.contains(" 0,01 EUR") && text.contains(" -0,01 EUR"), text);
        }
        for (String text : german(with("/BG-22/BT-112", "0", "/BG-22/BT-115", "0"))) {
            assertTrue(text.contains("Gesamtsumme brutto 0,00 EUR"), text);
            assertTrue(text.contains("Fälliger Betrag 0,00 EUR"), text);
        }
    }

    // ---------------------------------------------------------------- helpers

    private static void assertSentence(String german, String english, String category,
                                       String reason, String code) {
        SemanticDocument document = category(category, reason, code);
        for (String text : german(document)) {
            assertTrue(text.contains("Fälliger Betrag 2.450,00 EUR " + german + " "), text);
        }
        for (String text : english(document)) {
            assertTrue(text.contains("Amount due for payment 2,450.00 EUR " + english + " "), text);
        }
    }

    /** Returns the letter and the text of a document in German, their rules and breaks gone. */
    private static List<String> german(SemanticDocument document) {
        return both(document, RenderLanguage.GERMAN);
    }

    private static List<String> english(SemanticDocument document) {
        return both(document, RenderLanguage.ENGLISH);
    }

    private static List<String> both(SemanticDocument document, RenderLanguage language) {
        return List.of(letter(document, RenderOptions.defaults().withLanguage(language)),
                Pdf.flat(InvoiceText.render(document, Registry.en16931WithXrechnung(), language,
                        100, false).text().replaceAll("={3,}", " ")));
    }

    private static String letter(SemanticDocument document, RenderOptions options) {
        return Pdf.flat(new PdfRenderer().render(document, options));
    }

    private static SemanticDocument invoice() {
        return Corpus.example("standard-invoice");
    }

    private static SemanticDocument with(String... pathsAndValues) {
        SemanticDocument.Builder builder = invoice().toBuilder();
        for (int i = 0; i < pathsAndValues.length; i += 2) {
            builder.set(SemanticPath.of(pathsAndValues[i]),
                    SemanticValue.of(pathsAndValues[i + 1]));
        }
        return builder.build();
    }

    private static SemanticDocument without(String path) {
        SemanticDocument.Builder builder = invoice().toBuilder();
        builder.remove(SemanticPath.of(path));
        return builder.build();
    }

    /** Returns the standard invoice at a rate of zero under one category. */
    private static SemanticDocument category(String category, String reason, String code) {
        SemanticDocument.Builder builder = with("/BG-23/0/BT-118", category, RATE, "0",
                "/BG-23/0/BT-117", "0.00", "/BG-22/BT-110", "0", "/BG-22/BT-112", "2450",
                "/BG-22/BT-115", "2450").toBuilder();
        if (reason != null) {
            builder.put(TEXT, reason);
        }
        if (code != null) {
            builder.put(CODE, code);
        }
        return builder.build();
    }

    private static SemanticDocument exempt(SemanticDocument document, String reason) {
        return document.toBuilder()
                .set(SemanticPath.of("/BG-23/0/BT-118"), SemanticValue.of("E"))
                .set(SemanticPath.of(RATE), SemanticValue.of("0")).put(TEXT, reason).build();
    }

    /** Returns an invoice with two breakdowns, over 1000 and over 500. */
    private static SemanticDocument twoBreakdowns(String category, String first, String second) {
        int tax = 10 * Integer.parseInt(first) + 5 * Integer.parseInt(second);
        return with("/BG-23/0/BT-116", "1000", "/BG-23/0/BT-118", category, RATE, first,
                "/BG-23/0/BT-117", String.valueOf(10 * Integer.parseInt(first)),
                "/BG-23/1/BT-116", "500", "/BG-23/1/BT-118", category, "/BG-23/1/BT-119", second,
                "/BG-23/1/BT-117", String.valueOf(5 * Integer.parseInt(second)),
                "/BG-22/BT-109", "1500", "/BG-22/BT-110", String.valueOf(tax),
                "/BG-22/BT-112", String.valueOf(1500 + tax),
                "/BG-22/BT-115", String.valueOf(1500 + tax));
    }

    private static Pdf.Run saying(List<Pdf.Run> runs, String text) {
        return runs.stream().filter(run -> run.text().equals(text)).findFirst()
                .orElseThrow(() -> new AssertionError("no run says '" + text + "': " + runs));
    }
}

package de.bsnsoft.esj.render.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.render.Codes;
import de.bsnsoft.esj.render.FurtherDetails;
import de.bsnsoft.esj.render.NotPrinted;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import de.bsnsoft.esj.render.Rendering;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * What a letter says of the seller: the line over the address field, and the letter whose
 * letterhead prints the rest.
 */
class SellerDetailsTest {

    private static final String LONG = "Gesellschaft für angewandte Beispieltechnik und"
            + " Musterverfahren mit beschränkter Haftung & Co. Kommanditgesellschaft,"
            + " Zweigniederlassung Musterstadt an der Beispielach, Abteilung für besondere"
            + " Aufgaben und Angelegenheiten";

    /**
     * The letterhead prints the details, so the page has none of them in its foot or behind
     * the payment, and the report names every one. The name and the address stay, and so do
     * the identifiers at the head of the letter.
     */
    @ParameterizedTest
    @EnumSource(RenderLanguage.class)
    void theLetterheadPrintsTheDetailsAndTheReportNamesThem(RenderLanguage language) {
        Rendering rendering = new PdfRenderer().renderWithReport(invoice(),
                none("").withLanguage(language));

        assertEquals(List.of("/BG-4/BT-28", "/BG-4/BT-29/0", "/BG-4/BT-30", "/BG-4/BT-33",
                "/BG-4/BT-34", "/BG-4/BG-5/BT-40", "/BG-4/BG-6/BT-41", "/BG-4/BG-6/BT-42",
                "/BG-4/BG-6/BT-43"), letterhead(rendering));
        String text = Pdf.flat(rendering.pdf());
        for (String gone : List.of("Example Systems", "4399901000018", "HRB 12345",
                "Managing director", "invoices@example.invalid", "Accounts receivable",
                "+49 30 1234567", "billing@example.invalid")) {
            assertFalse(text.contains(gone), "'" + gone + "': " + text);
        }
        assertFalse(Pdf.runs(rendering.pdf(), 1).stream()
                .anyMatch(run -> run.text().strip().equals(Word.SELLER.in(language))),
                "no heading of the seller: " + text);
        assertTrue(text.startsWith("Example GmbH · Musterweg 12 · 10117 Beispielstadt Muster AG"),
                text);
        assertTrue(text.contains("DE123456789"), "the VAT identifier: " + text);
    }

    /** Without an address field no line carries the sender, so one behind the payment does. */
    @Test
    void withoutAnAddressFieldTheNameAndTheAddressStandBehindThePayment() {
        Rendering rendering = new PdfRenderer().renderWithReport(invoice(),
                none(", \"addressWindow\": \"none\""));

        String text = Pdf.flat(rendering.pdf());
        assertTrue(text.contains("Verkäufer Example GmbH · Musterweg 12 · 10117 Beispielstadt ·"
                + " Deutschland"), text);
        assertTrue(text.indexOf("Verkäufer Example") > text.indexOf("IBAN"), text);
        assertFalse(letterhead(rendering).contains("/BG-4/BG-5/BT-40"), "the country is there");
        assertTrue(letterhead(rendering).contains("/BG-4/BT-30"), "the rest is not");
    }

    /** An address the sender line has no room for stands whole behind the payment. */
    @Test
    void aSecondAddressLineIsNotLost() {
        for (String term : List.of("BT-36", "BT-162")) {
            SemanticDocument document = invoice().toBuilder()
                    .put("/BG-4/BG-5/" + term, "Hinterhaus").put("/BG-4/BG-5/BT-39", "Berlin")
                    .build();

            Rendering rendering = new PdfRenderer().renderWithReport(document, none(""));

            assertTrue(Pdf.flat(rendering.pdf()).contains("Verkäufer Example GmbH · Musterweg 12"
                            + " · Hinterhaus · 10117 Beispielstadt · Berlin · Deutschland"),
                    term + ": " + Pdf.flat(rendering.pdf()));
            assertFalse(letterhead(rendering).contains("/BG-4/BG-5/BT-39"), term);
        }
    }

    /** A subdivision alone is a detail the letterhead is left to. */
    @Test
    void aSubdivisionIsReported() {
        SemanticDocument document =
                invoice().toBuilder().put("/BG-4/BG-5/BT-39", "Berlin").build();

        Rendering rendering = new PdfRenderer().renderWithReport(document, none(""));

        assertTrue(letterhead(rendering).contains("/BG-4/BG-5/BT-39"));
        assertFalse(Pdf.flat(rendering.pdf()).contains("Berlin"));
    }

    /**
     * The sender line names the country of a seller in another one than the buyer's, in every
     * letter. A country both share goes without saying.
     */
    @Test
    void theSenderLineNamesACountryThatIsNotTheBuyers() {
        SemanticDocument abroad = to("AT", invoice());

        for (RenderOptions options : List.of(RenderOptions.defaults(), none(""))) {
            assertTrue(Pdf.flat(new PdfRenderer().render(abroad, options)).startsWith(
                    "Example GmbH · Musterweg 12 · 10117 Beispielstadt · Deutschland Muster AG"));
            assertTrue(Pdf.flat(new PdfRenderer().render(invoice(), options)).startsWith(
                    "Example GmbH · Musterweg 12 · 10117 Beispielstadt Muster AG"));
        }
        assertTrue(Pdf.flat(new PdfRenderer().render(abroad,
                none("").withLanguage(RenderLanguage.ENGLISH).withCodes(Codes.SHOWN)))
                .startsWith("Example GmbH · Musterweg 12 · 10117 Beispielstadt · Germany (DE)"));
        Rendering rendering = new PdfRenderer().renderWithReport(abroad, none(""));
        assertFalse(letterhead(rendering).contains("/BG-4/BG-5/BT-40"),
                "what the line says is not reported");
        assertFalse(Pdf.flat(rendering.pdf()).contains(" Verkäufer "),
                "and needs no line behind the payment");
    }

    /**
     * A sender line takes two rows and no more, which is the room the address field has over
     * the recipient. What does not fit gives way in the middle; a letter that leaves the
     * details to its letterhead then has the name and the address whole behind the payment.
     */
    @Test
    void aLongSenderLineDoesNotRunOverTheRecipient() {
        for (SemanticDocument document : List.of(named(LONG), to("AT", named(LONG)))) {
            for (RenderOptions options : List.of(RenderOptions.defaults(), none(""))) {
                byte[] pdf = new PdfRenderer().render(document, options);

                for (int page = 1; page <= Pdf.pages(pdf); page++) {
                    assertEquals(List.of(), Pdf.overprinted(pdf, page));
                }
                String text = Pdf.flat(pdf);
                assertTrue(text.indexOf("…") < text.indexOf("Muster AG"), text);
                assertTrue(text.substring(0, text.indexOf("Muster AG"))
                        .contains("10117 Beispielstadt"), "the town stays: " + text);
                assertTrue(text.contains(LONG), "the name is whole once: " + text);
            }
        }
        assertTrue(Pdf.flat(new PdfRenderer().render(named(LONG), none("")))
                .contains("Verkäufer " + LONG + " · Musterweg 12 · 10117 Beispielstadt"));
    }

    /** A letter asked for everything prints the details where a letter with them in it does. */
    @Test
    void aLetterOfEverythingPrintsThem() {
        RenderOptions details = RenderOptions.defaults().withTemplate(Templates.of("""
                {"template": "esj-render-template/0.1", "layout": "letter",
                 "letter": {"sellerDetails": "details"}}"""));
        Rendering rendering = new PdfRenderer().renderWithReport(invoice(),
                none("").withFurtherDetails(FurtherDetails.ALL));

        assertEquals(List.of(), rendering.notPrinted());
        assertArrayEquals(new PdfRenderer().render(invoice(),
                details.withFurtherDetails(FurtherDetails.ALL)), rendering.pdf());
    }

    /** A value of the seller nobody thought of is printed, as any other is. */
    @Test
    void aTermNobodyExpectedIsPrinted() {
        SemanticDocument document = invoice().toBuilder()
                .put("/BG-4/BT-ACME-001", "Tax office 7").build();

        String text = Pdf.flat(new PdfRenderer().render(document, none("")));

        assertTrue(text.indexOf("Tax office 7")
                > text.indexOf(Word.FURTHER_DETAILS.in(RenderLanguage.GERMAN)), text);
        assertTrue(text.contains("/BG-4/BT-ACME-001"), text);
    }

    // ---------------------------------------------------------------- helpers

    private static SemanticDocument invoice() {
        return Corpus.example("standard-invoice");
    }

    private static SemanticDocument named(String seller) {
        return invoice().toBuilder()
                .set(SemanticPath.of("/BG-4/BT-27"), SemanticValue.of(seller)).build();
    }

    private static SemanticDocument to(String country, SemanticDocument document) {
        return document.toBuilder()
                .set(SemanticPath.of("/BG-7/BG-8/BT-55"), SemanticValue.of(country)).build();
    }

    /** Returns the options of a letter that leaves the seller's details to its letterhead. */
    private static RenderOptions none(String members) {
        return RenderOptions.defaults().withTemplate(Templates.of(
                "{\"template\": \"esj-render-template/0.1\", \"layout\": \"letter\","
                        + " \"letter\": {\"sellerDetails\": \"none\"" + members + "}}"));
    }

    private static List<String> letterhead(Rendering rendering) {
        return rendering.notPrinted().stream()
                .filter(left -> left.reason() == NotPrinted.Reason.LETTERHEAD)
                .map(left -> left.path().toString()).toList();
    }
}

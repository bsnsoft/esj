package de.bsnsoft.esj.render.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.render.Codes;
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
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What a letter leaves out, what it says about that, and the places the values stand in that
 * would otherwise be rows under a closing heading.
 *
 * <p>{@link LetterCoverageTest} holds every document of the corpus to the whole claim. The
 * cases here are the places one by one, read off the page, and the two settings.
 */
class FurtherDetailsTest {

    static List<String> instances() {
        return Corpus.instances();
    }

    // ---------------------------------------------------------------- what is left out

    /** The report names the values of the list in canonical order, each with its reason. */
    @Test
    void aLetterSaysWhatItLeftOut() {
        Rendering rendering = new PdfRenderer()
                .renderWithReport(invoice(), RenderOptions.defaults());

        assertEquals(List.of(
                left("/BG-2/BT-24", NotPrinted.Reason.TECHNICAL),
                left("/BG-7/BT-49", NotPrinted.Reason.TECHNICAL),
                left("/BG-7/BG-9/BT-56", NotPrinted.Reason.BUYER_ORGANIZATION),
                left("/BG-7/BG-9/BT-57", NotPrinted.Reason.BUYER_ORGANIZATION),
                left("/BG-7/BG-9/BT-58", NotPrinted.Reason.BUYER_ORGANIZATION)),
                rendering.notPrinted());
        String text = Pdf.flat(rendering.pdf());
        for (String gone : List.of("rechnung@muster.invalid", "Purchasing", "+49 40 7654321",
                "urn:cen.eu:en16931:2017", "H87", "/BG-", "/BT-")) {
            assertFalse(text.contains(gone), "'" + gone + "' is not on the page: " + text);
        }
        assertArrayEquals(rendering.pdf(), new PdfRenderer()
                .render(invoice(), RenderOptions.defaults()), "the pages are the same");
        rendering.pdf()[0] = 0;
        assertEquals('%', rendering.pdf()[0], "the array is a copy");
    }

    /** A letter asked for everything and the generic layout leave nothing out. */
    @Test
    void aRenderingOfEverythingReportsNothing() {
        for (RenderOptions options : List.of(
                RenderOptions.defaults().withFurtherDetails(FurtherDetails.ALL),
                RenderOptions.defaults().withLayout(Layout.GENERIC))) {
            Rendering rendering = new PdfRenderer().renderWithReport(invoice(), options);
            assertEquals(List.of(), rendering.notPrinted(), "nothing is missing: " + options);
            assertTrue(Pdf.flat(rendering.pdf()).contains("+49 40 7654321"), "so it is there");
        }
    }

    /**
     * No particular § 14 (4) or § 14a UStG asks for is on the list: the parties with their
     * addresses, the tax number and the VAT identifiers of both, the number and the date, what
     * was supplied, how much and when, the payment by date, the amounts by rate, the reason for
     * an exemption, and what says that the buyer owes the tax or issued the document.
     *
     * <p>A few that are such a particular are on it for the case that the page says them in
     * another place, or that they are zero: the seller's country, the taxable amount and the
     * VAT total of a single breakdown, the code of an exemption and the paid amount.
     * {@link LetterVatTest} and {@link SellerDetailsTest} hold the letter to those cases.
     */
    @Test
    void noParticularTheVatActAsksForIsOnTheList() {
        for (String path : List.of("/BG-4/BT-27", "/BG-4/BG-5/BT-35", "/BG-4/BG-5/BT-37",
                "/BG-4/BG-5/BT-38", "/BG-7/BT-44", "/BG-7/BG-8/BT-50",
                "/BG-7/BG-8/BT-52", "/BG-7/BG-8/BT-53", "/BG-7/BG-8/BT-55", "/BG-4/BT-31",
                "/BG-4/BT-32", "/BG-7/BT-48", "/BG-11/BT-62", "/BG-11/BT-63",
                "/BG-11/BG-12/BT-64", "/BT-1", "/BT-2", "/BT-3", "/BT-7", "/BT-8",
                "/BG-13/BT-72", "/BG-13/BG-14/BT-73", "/BG-13/BG-14/BT-74",
                "/BG-25/0/BG-26/BT-134", "/BG-25/0/BG-26/BT-135", "/BG-25/0/BT-129",
                "/BG-25/0/BT-130", "/BG-25/0/BT-131", "/BG-25/0/BG-29/BT-146",
                "/BG-25/0/BG-30/BT-151", "/BG-25/0/BG-30/BT-152", "/BG-25/0/BG-31/BT-153",
                "/BG-25/0/BG-31/BT-154", "/BG-20/0/BT-92", "/BG-20/0/BT-97", "/BT-20",
                "/BG-22/BT-109", "/BG-22/BT-112", "/BG-22/BT-115",
                "/BG-23/0/BT-117", "/BG-23/0/BT-118", "/BG-23/0/BT-119",
                "/BG-23/0/BT-120", "/BG-1/0/BT-22", "/BG-3/0/BT-25",
                "/BG-3/0/BT-26", "/BG-25/0/BG-32/0/BT-160", "/BG-25/0/BG-32/0/BT-161")) {
            assertEquals(Optional.empty(), Omission.of(SemanticPath.of(path)), path);
        }
    }

    /**
     * The net under the list: a value the letter has no place for and the list does not name
     * is printed under the closing heading, with its label and its path, and nothing else is.
     */
    @Test
    void aValueNobodyThoughtOfIsPrinted() {
        SemanticDocument document = Documents.grossB2cInvoice();

        Rendering rendering = new PdfRenderer(Templates.withB2c())
                .renderWithReport(document, RenderOptions.defaults());

        String text = Pdf.flat(rendering.pdf());
        int heading = text.indexOf(Word.FURTHER_DETAILS.in(RenderLanguage.GERMAN));
        assertTrue(heading > 0, "the section is there: " + text);
        assertTrue(text.indexOf("BT-B2C-010", heading) > 0,
                "with the displayed total of the extension: " + text);
        assertFalse(text.substring(heading).contains("/BT-5"), "and with that alone: " + text);
    }

    /**
     * The data an application keeps in the document is not the invoice's, and a letter does not
     * mention it. A letter asked for everything names who keeps some, as the generic layout.
     */
    @Test
    void theDataOfAnApplicationIsNotMentioned() {
        SemanticDocument document = Corpus.example("extended");

        assertFalse(letter(document, RenderOptions.defaults()).contains("de.example.archive"));
        assertTrue(letter(document, RenderOptions.defaults()
                .withFurtherDetails(FurtherDetails.ALL)).contains("de.example.archive"));
    }

    /**
     * The currency is left out because the amounts carry it. A document whose pages carry no
     * amount states it under the closing heading.
     */
    @Test
    void aCurrencyNoAmountCarriesIsPrinted() {
        SemanticDocument document = SemanticDocument.builder()
                .put("/BT-1", "A-1").put("/BT-3", "380").put("/BT-5", "CHF").build();

        assertTrue(letter(document, RenderOptions.defaults()).contains("(/BT-5) CHF"),
                "a currency said nowhere else is said");
    }

    // ---------------------------------------------------------------- the two settings

    /** The template may ask for the section, and the caller's own choice wins both ways. */
    @Test
    void theTemplateAsksForFurtherDetailsAndTheCallerOverrulesIt() {
        String heading = Word.FURTHER_DETAILS.in(RenderLanguage.GERMAN);
        RenderOptions all = RenderOptions.defaults().withTemplate(template("all"));
        RenderOptions none = RenderOptions.defaults().withTemplate(template("none"));

        assertTrue(letter(invoice(), all).contains(heading), "the template decides");
        assertFalse(letter(invoice(), none).contains(heading), "either way");
        assertFalse(letter(invoice(), all.withFurtherDetails(FurtherDetails.NONE))
                .contains(heading), "and the caller against it");
        assertTrue(letter(invoice(), none.withFurtherDetails(FurtherDetails.ALL))
                .contains(heading), "either way");
    }

    /** The codes follow the same rule. */
    @Test
    void theTemplateAsksForCodesAndTheCallerOverrulesIt() {
        RenderOptions shown = RenderOptions.defaults().withTemplate(
                Templates.of(with("\"codes\": \"shown\"")));
        RenderOptions hidden = RenderOptions.defaults().withTemplate(
                Templates.of(with("\"codes\": \"hidden\"")));

        assertTrue(letter(invoice(), shown).contains("Rechnung (380) RE-2026-0042"));
        assertFalse(letter(invoice(), hidden).contains("(380)"));
        assertFalse(letter(invoice(), shown.withCodes(Codes.HIDDEN)).contains("(380)"));
        assertTrue(letter(invoice(), hidden.withCodes(Codes.SHOWN)).contains("(380)"));
    }

    /** A value the template format does not know is refused under the member it stands at. */
    @Test
    void aSettingTheFormatDoesNotKnowIsRefused() {
        for (String member : List.of("furtherDetails", "codes")) {
            TemplateException refused = assertThrows(TemplateException.class,
                    () -> Templates.parse(with("\"" + member + "\": \"some\"")));
            assertTrue(refused.getMessage().contains("letter: " + member + " is "),
                    refused.getMessage());
        }
    }

    // ---------------------------------------------------------------- the period

    /**
     * The two dates of a period are one field with one name. A period stated by one date says
     * so, and a period of one day is that day.
     */
    @Test
    void aPeriodIsOneField() {
        for (RenderLanguage language : RenderLanguage.values()) {
            boolean german = language == RenderLanguage.GERMAN;
            String name = german ? "Leistungszeitraum " : "Service period ";
            String first = german ? "05.01.2026" : "2026-01-05";
            String last = german ? "30.01.2026" : "2026-01-30";

            assertTrue(period(language, "2026-01-05", "2026-01-30")
                    .contains(name + first + " – " + last), "both days");
            assertTrue(period(language, "2026-01-05", null)
                    .contains(name + (german ? "ab " : "from ") + first), "the first alone");
            assertTrue(period(language, null, "2026-01-30")
                    .contains(name + (german ? "bis " : "until ") + last), "the last alone");
            String day = period(language, "2026-01-05", "2026-01-05");
            assertTrue(day.contains(name + first), "one day: " + day);
            assertFalse(day.contains(first + " –") || day.contains("– " + first),
                    "is written once: " + day);
        }
    }

    /** The period of an invoice line and of a sub line of the extension reads the same. */
    @Test
    void thePeriodOfALineAndOfASubLineIsOneFieldToo() {
        SemanticDocument document = Documents.withSubLines().toBuilder()
                .put("/BG-25/0/BG-26/BT-134", "2026-01-05")
                .put("/BG-25/0/BG-26/BT-135", "2026-01-07")
                .put("/BG-25/0/BG-DEX-01/0/BG-DEX-03/BT-134", "2026-01-08").build();

        String text = letter(document, RenderOptions.defaults());

        assertTrue(text.contains("Leistungszeitraum: 05.01.2026 – 07.01.2026"), text);
        assertTrue(text.contains("ab 08.01.2026"), text);
        assertFalse(text.contains("/BT-134"), text);
    }

    /** The generic layout shows the two dates as the two values they are. */
    @Test
    void theGenericLayoutKeepsTheTwoDatesApart() {
        String text = Pdf.flat(new PdfRenderer().render(invoice().toBuilder()
                        .put("/BG-13/BG-14/BT-73", "2026-01-05")
                        .put("/BG-13/BG-14/BT-74", "2026-01-30").build(),
                RenderOptions.defaults().withLayout(Layout.GENERIC)));

        assertFalse(text.contains(Word.SERVICE_PERIOD.in(RenderLanguage.GERMAN)), text);
        assertTrue(text.contains("05.01.2026") && text.contains("30.01.2026"), text);
    }

    // ---------------------------------------------------------------- places of their own

    /**
     * The references of the invoice, the buyer's VAT identifier and the VAT point stand at the
     * head of the letter, in the reference line and in the information block alike.
     *
     * @param information which of the two the letter has
     */
    @ParameterizedTest
    @ValueSource(strings = {"line", "block"})
    void theHeadOfTheLetterCarriesTheReferences(String information) {
        SemanticDocument document = invoice().toBuilder()
                .set(SemanticPath.of("/BG-7/BT-48"), SemanticValue.of("ATU98765432"))
                .put("/BT-8", "432").put("/BT-15", "WE-77").put("/BT-16", "LS-1204")
                .put("/BT-17", "LOS-3").set(SemanticPath.of("/BT-18"),
                        SemanticValue.identifier("OBJ-9", "AAJ")).build();

        byte[] pdf = new PdfRenderer().render(document, RenderOptions.defaults().withTemplate(
                Templates.of(with("\"information\": \"" + information + "\""))));

        String page = Pdf.flat(Pdf.textOfPage(pdf, 1));
        String head = page.substring(0, page.indexOf(Word.LINES.in(RenderLanguage.GERMAN)));
        for (String value : List.of("USt-IdNr. des Kunden", "ATU98765432",
                "Entstehung der Umsatzsteuer", "Zahlungsdatum",
                "WE-77", "LS-1204", "LOS-3", "OBJ-9 (AAJ)", "Cost centre 4711")) {
            assertTrue(head.contains(value), "'" + value + "' in the " + information + ": "
                    + head);
        }
        assertFalse(head.contains(" 432 "), "the event by its name and not by its code: " + head);
        assertUnspoiled(pdf, information);
    }

    /**
     * Where the VAT identifiers of both parties stand at the head of the letter, each says
     * whose it is. The seller's alone needs no such word.
     */
    @Test
    void twoVatIdentifiersSayWhoseTheyAre() {
        String both = letter(invoice(), RenderOptions.defaults());
        String alone = letter(invoice().toBuilder().remove("/BG-7/BT-48").build(),
                RenderOptions.defaults());
        String english = letter(invoice(), RenderOptions.defaults()
                .withLanguage(RenderLanguage.ENGLISH));

        assertTrue(both.contains("USt-IdNr. des Verkäufers"), both);
        assertTrue(both.contains("USt-IdNr. des Kunden"), both);
        assertTrue(english.contains("Seller VAT ID") && english.contains("Customer VAT ID"),
                english);
        assertTrue(alone.contains("USt-IdNr. DE123456789"), alone);
        assertFalse(alone.contains("des Verkäufers"), alone);
    }

    /** Where the goods went stands between the title and the table, on one line. */
    @Test
    void theDeliveryAddressStandsAboveTheTable() {
        SemanticDocument document = invoice().toBuilder()
                .put("/BG-13/BT-70", "Muster AG, Werk Süd")
                .set(SemanticPath.of("/BG-13/BT-71"),
                        SemanticValue.identifier("4399902000031", "0088"))
                .put("/BG-13/BG-15/BT-75", "Werkstraße 9").put("/BG-13/BG-15/BT-77", "Südstadt")
                .put("/BG-13/BG-15/BT-78", "80331").put("/BG-13/BG-15/BT-80", "DE").build();

        String text = letter(document, RenderOptions.defaults());

        int address = text.indexOf("Lieferanschrift Muster AG, Werk Süd · Werkstraße 9 ·"
                + " 80331 Südstadt · Deutschland · 4399902000031 (0088)");
        assertTrue(address > text.indexOf("Rechnung RE-2026-0042") && address < text.indexOf(
                Word.LINES.in(RenderLanguage.GERMAN)), "under the title: " + text);
    }

    /** The tax representative stands with the totals, with the identifier the VAT goes by. */
    @Test
    void theTaxRepresentativeStandsUnderTheTotals() {
        SemanticDocument document = invoice().toBuilder()
                .put("/BG-11/BT-62", "Fiscalia SARL").put("/BG-11/BT-63", "FR12345678901")
                .put("/BG-11/BG-12/BT-64", "1 rue Exemple").put("/BG-11/BG-12/BT-66", "Lyon")
                .put("/BG-11/BG-12/BT-67", "69001").put("/BG-11/BG-12/BT-69", "FR").build();

        String text = letter(document, RenderOptions.defaults());

        int party = text.indexOf("Fiscalia SARL · 1 rue Exemple · 69001 Lyon · Frankreich ·"
                + " USt-IdNr. FR12345678901");
        assertTrue(party > text.indexOf("Fälliger Betrag")
                && party < text.indexOf(" " + Word.PAYMENT.in(RenderLanguage.GERMAN) + " "),
                "between the totals and the payment: " + text);
    }

    /** A payee who is not the seller is named where the payment is. */
    @Test
    void thePayeeStandsInThePaymentBlock() {
        SemanticDocument document = invoice().toBuilder()
                .put("/BG-10/BT-59", "Factoring GmbH")
                .set(SemanticPath.of("/BG-10/BT-60"), SemanticValue.identifier("9912", "0088"))
                .put("/BG-10/BT-61", "HRB 7").build();

        String text = letter(document, RenderOptions.defaults());

        int payee = text.indexOf(Word.PAYEE.in(RenderLanguage.GERMAN)
                + " Factoring GmbH · 9912 (0088) · HRB 7 (Registernummer)");
        assertTrue(payee > text.indexOf(" " + Word.PAYMENT.in(RenderLanguage.GERMAN) + " ")
                && payee < text.indexOf("IBAN"), "over the account: " + text);
    }

    /** The supporting documents close the letter as a list of their own. */
    @Test
    void theAttachmentsAreAListAtTheEnd() {
        SemanticDocument document = invoice().toBuilder()
                .put("/BG-24/0/BT-122", "A-1").put("/BG-24/0/BT-123", "Time sheet")
                .set(SemanticPath.of("/BG-24/0/BT-125"), new SemanticValue("JVBERi0=", null,
                        null, "application/pdf", "time-sheet.pdf"))
                .put("/BG-24/1/BT-122", "A-2")
                .put("/BG-24/1/BT-124", "https://example.invalid/plan").build();

        byte[] pdf = new PdfRenderer().render(document, RenderOptions.defaults());

        String text = Pdf.flat(pdf);
        String list = text.substring(text.indexOf(" "
                + Word.ATTACHMENTS.in(RenderLanguage.GERMAN) + " "));
        assertTrue(list.contains("A-1 · Time sheet · time-sheet.pdf"), list);
        assertTrue(list.contains("application/pdf"), list);
        assertTrue(list.contains("A-2 · https://example.invalid/plan"), list);
        assertUnspoiled(pdf, "a letter with attachments");
    }

    /** A text that is the reference, the description and the file name at once stands once. */
    @Test
    void anAttachmentNamesAThingOnce() {
        SemanticDocument document = invoice().toBuilder()
                .put("/BG-24/0/BT-122", "Beleg.pdf").put("/BG-24/0/BT-123", "Beleg.pdf")
                .set(SemanticPath.of("/BG-24/0/BT-125"), new SemanticValue("JVBERi0=", null,
                        null, "application/pdf", "Beleg.pdf"))
                .put("/BG-24/1/BT-122", "A-2").put("/BG-24/1/BT-123", "plan.pdf")
                .set(SemanticPath.of("/BG-24/1/BT-125"), new SemanticValue("JVBERi0=", null,
                        null, "application/pdf", "plan.pdf")).build();

        String text = letter(document, RenderOptions.defaults());

        assertTrue(text.contains(" Beleg.pdf · application/pdf, "), text);
        assertFalse(text.contains("Beleg.pdf · Beleg.pdf"), text);
        assertTrue(text.contains("A-2 · plan.pdf · application/pdf, "), text);
    }

    /**
     * The claims of third parties a German construction invoice may collect stand before the
     * amount due, which is the total with them.
     */
    @Test
    void aClaimOfAThirdPartyStandsAmongTheTotals() {
        SemanticDocument document = invoice().toBuilder()
                .put("/BG-DEX-09/0/BT-DEX-001", "TP-1")
                .put("/BG-DEX-09/0/BT-DEX-002", "100.00")
                .put("/BG-DEX-09/0/BT-DEX-003", "City tax").build();

        String text = letter(document, RenderOptions.defaults());

        int claim = text.indexOf("100,00 EUR City tax · TP-1");
        assertTrue(claim > 0 && claim < text.indexOf("Fälliger Betrag"), text);
        assertFalse(text.contains("/BG-DEX-09"), text);
    }

    // ---------------------------------------------------------------- codes beside names

    /**
     * A letter that shows codes writes each behind its name, and under the unit in the column
     * of the quantity, smaller than the name and in the muted colour.
     */
    @Test
    void aCodeStandsSmallBesideItsName() {
        byte[] pdf = new PdfRenderer().render(invoice(),
                RenderOptions.defaults().withCodes(Codes.SHOWN));

        String text = Pdf.flat(pdf);
        for (String one : List.of("Rechnung (380) RE-2026-0042", "Deutschland (DE)",
                "10 Stück H87", "8 Stunden HUR", "SEPA-Überweisung (58)", "19 % (S)", "19 % S")) {
            assertTrue(text.contains(one), "'" + one + "': " + text);
        }
        Pdf.Run unit = run(pdf, "H87");
        Pdf.Run quantity = run(pdf, "10 Stück");
        assertEquals(quantity.right(), unit.right(), 0.1f, "under the figure, flush with it");
        assertTrue(unit.baseline() < quantity.baseline(), "on a line of its own");
        assertEquals(quantity.size() * Aside.SCALE, unit.size(), 0.05f, "smaller");
        assertFalse(text.contains(" = "), "no list says it again: " + text);
        assertFalse(text.contains(Word.FURTHER_DETAILS.in(RenderLanguage.GERMAN)), text);
    }

    /**
     * A code the document explains in words beside it is for programs: the codes of the
     * reasons of allowances and charges, and the subject code of a note. The letter prints the
     * words and reports the code. A letter with codes has it behind the words, and one of
     * everything under its label.
     */
    @Test
    void aCodeBesideTheSendersOwnWordsIsLeftOut() {
        SemanticDocument document = explained(true);
        Rendering rendering = new PdfRenderer()
                .renderWithReport(document, RenderOptions.defaults());
        List<String> codes = List.of("/BG-1/0/BT-21", "/BG-20/0/BT-98", "/BG-21/0/BT-105",
                "/BG-25/0/BG-27/0/BT-140", "/BG-25/0/BG-28/0/BT-145");

        assertEquals(codes, rendering.notPrinted().stream()
                .filter(left -> left.reason() == NotPrinted.Reason.TECHNICAL)
                .map(left -> left.path().toString()).filter(codes::contains).toList());
        String text = Pdf.flat(rendering.pdf());
        for (String words : List.of("Please note.", "Volume rebate", "Freight by road",
                "· Damaged goods", "· Packing in wood")) {
            assertTrue(text.contains(words), "'" + words + "': " + text);
        }
        for (String code : List.of("AAI", "ABL", "PC", "grund", "Betreff")) {
            assertFalse(text.contains(code), "'" + code + "': " + text);
        }

        String shown = letter(document, RenderOptions.defaults().withCodes(Codes.SHOWN));
        for (String both : List.of("Please note. (AAI)", "Volume rebate (100)",
                "Freight by road (FC)", "Damaged goods (ABL)", "Packing in wood (PC)")) {
            assertTrue(shown.contains(both), "'" + both + "': " + shown);
        }
        String all = letter(document, RenderOptions.defaults()
                .withFurtherDetails(FurtherDetails.ALL));
        for (String one : List.of("Betreff: AAI", "Kennung für den Nachlassgrund: 100",
                "Kennung für den Zuschlagsgrund: FC", "Code für den Nachlassgrund ABL",
                "Code für den Zuschlagsgrund PC")) {
            assertTrue(all.contains(one), "'" + one + "': " + all);
        }
    }

    /** Where the document has the code alone, the code is what it says, and it is printed. */
    @Test
    void aCodeWithoutWordsIsPrinted() {
        Rendering rendering = new PdfRenderer()
                .renderWithReport(explained(false), RenderOptions.defaults());

        String text = Pdf.flat(rendering.pdf());
        for (String one : List.of("Betreff: AAI", "Kennung für den Nachlassgrund: 100",
                "Kennung für den Zuschlagsgrund: FC", "Code für den Nachlassgrund ABL",
                "Code für den Zuschlagsgrund PC")) {
            assertTrue(text.contains(one), "'" + one + "': " + text);
        }
        assertFalse(rendering.notPrinted().stream().anyMatch(left -> List.of("BT-21", "BT-98",
                "BT-105", "BT-140", "BT-145").contains(left.path().term())));
    }

    /**
     * A code that hangs under a line is written by its name as anywhere in the letter: the
     * country an item comes from, and the unit and the VAT category of a sub line, the unit in
     * the number its quantity asks for. One no table names keeps its label and its code.
     */
    @Test
    void aCodeUnderALineIsWrittenByItsName() {
        SemanticDocument document = Documents.withSubLines().toBuilder()
                .put("/BG-25/0/BG-31/BT-159", "DE").build();

        String text = letter(document, RenderOptions.defaults());
        for (String one : List.of("Herkunftsland: Deutschland", "1 · Einheit: Stück",
                "2 · Einheit: Stunden", "Einheit: Stunde ",
                "Umsatzsteuerkategorie: Regelsteuersatz")) {
            assertTrue(text.contains(one), "'" + one + "': " + text);
        }
        for (String code : List.of("H87", "HUR", "Code des Herkunftslandes", ": DE", ": S ")) {
            assertFalse(text.contains(code), "'" + code + "': " + text);
        }
        assertTrue(letter(document, RenderOptions.defaults().withCodes(Codes.SHOWN))
                .contains("Herkunftsland: Deutschland (DE)"), "and with its code where asked");
        assertTrue(letter(document, RenderOptions.defaults()
                .withLanguage(RenderLanguage.ENGLISH)).contains("Country of origin: Germany"));
        assertTrue(letter(document.toBuilder().set(SemanticPath.of("/BG-25/0/BG-31/BT-159"),
                        SemanticValue.of("QQ")).build(), RenderOptions.defaults())
                .contains("Code des Herkunftslandes: QQ"), "a code without a name");
    }

    /** With codes beside the names, a letter of everything lists no code a second time. */
    @Test
    void aLetterOfEverythingListsNoCodeItShows() {
        String text = letter(invoice(), RenderOptions.defaults().withCodes(Codes.SHOWN)
                .withFurtherDetails(FurtherDetails.ALL));

        assertTrue(text.contains(Word.FURTHER_DETAILS.in(RenderLanguage.GERMAN)), text);
        assertFalse(text.contains("H87 = "), "the code stands beside its name already: " + text);
    }

    /** A document cannot set its own text aside by writing the characters that do it. */
    @Test
    void aDocumentCannotSetItsOwnTextAside() {
        SemanticDocument document = invoice().toBuilder()
                .set(SemanticPath.of("/BG-7/BT-44"), SemanticValue.of("Mus\uFDD0ter\uFDD1 AG"))
                .build();

        byte[] pdf = new PdfRenderer().render(document,
                RenderOptions.defaults().withCodes(Codes.SHOWN));

        assertTrue(Pdf.flat(pdf).contains("Mus?ter? AG"),
                "a character no font has a glyph for is a question mark: " + Pdf.flat(pdf));
    }

    /** Codes shown in columns of every width stand in them, and over nothing. */
    @Test
    void codesNeverBreakAColumn() {
        for (int right = 40; right <= 300; right += 20) {
            RenderTemplate narrow = Templates.of("""
                    {"template": "esj-render-template/0.1", "layout": "letter",
                     "letter": {"codes": "shown"},
                     "margins": {"first": {"left": 60, "right": %d},
                                 "following": {"left": 60, "right": %d}}}"""
                    .formatted(right, right));
            for (SemanticDocument document : List.of(invoice(), Documents.withSubLines(),
                    Corpus.example("allowances"), basedOnAHundred())) {
                assertUnspoiled(new PdfRenderer().render(document,
                        RenderOptions.defaults().withTemplate(narrow)), "right " + right);
            }
        }
    }

    // ---------------------------------------------------------------- nothing on anything

    /**
     * Nothing of a letter is printed over anything else of it, in any of the forms the new
     * places can take: over the corpus, with the codes beside the names, with everything
     * listed, and with the information block and the seller's details out of the foot.
     */
    @ParameterizedTest
    @MethodSource("instances")
    void nothingIsPrintedOverAnythingElse(String instance) {
        SemanticDocument document = Corpus.instance(instance);
        RenderTemplate block = Templates.of(with(
                "\"information\": \"block\", \"sellerDetails\": \"details\""));
        for (RenderLanguage language : RenderLanguage.values()) {
            RenderOptions options = RenderOptions.defaults().withLanguage(language);
            for (RenderOptions one : List.of(options, options.withCodes(Codes.SHOWN),
                    options.withFurtherDetails(FurtherDetails.ALL),
                    options.withTemplate(block).withCodes(Codes.SHOWN))) {
                assertUnspoiled(new PdfRenderer().render(document, one),
                        instance + " with " + one);
            }
        }
    }

    /**
     * A number too long for the footer gives way to the count of the pages. It stands whole in
     * the title, so the footer loses nothing but its end.
     */
    @Test
    void aLongNumberGivesWayToTheCountOfThePages() {
        String number = "AR-2026-0000001234/Projekt Neubau Verwaltungsgebäude/Abschlag 12";
        SemanticDocument document = Documents.withDetailedLines(30).toBuilder()
                .set(SemanticPath.of("/BT-1"), SemanticValue.of(number)).build();
        for (Layout layout : List.of(Layout.LETTER, Layout.GENERIC)) {
            for (int right = 60; right <= 360; right += 20) {
                byte[] pdf = new PdfRenderer().render(document, RenderOptions.defaults()
                        .withLayout(layout).withTemplate(Templates.of("""
                                {"template": "esj-render-template/0.1",
                                 "margins": {"first": {"left": 60, "right": %d},
                                             "following": {"left": 60, "right": %d}}}"""
                                .formatted(right, right))));

                int pages = Pdf.pages(pdf);
                for (int page = 1; page <= pages; page++) {
                    String where = layout + ", right " + right + ", page " + page;
                    assertTrue(Pdf.flat(Pdf.textOfPage(pdf, page))
                            .contains("Seite " + page + " von " + pages), where);
                }
                assertUnspoiled(pdf, layout + ", right " + right);
                assertTrue(Pdf.tight(Pdf.textOfPage(pdf, 1)).contains(Pdf.tight(number)),
                        "the title has it whole: " + Pdf.textOfPage(pdf, 1));
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private static SemanticDocument invoice() {
        return Corpus.example("standard-invoice");
    }

    /** Returns an invoice whose unit price is a price for a hundred pieces. */
    private static SemanticDocument basedOnAHundred() {
        return Documents.oneLineAtNineteenPerCent().toBuilder()
                .put("/BG-25/0/BG-29/BT-149", "100").put("/BG-25/0/BG-29/BT-150", "H87").build();
    }

    /**
     * Returns an invoice with a note, an allowance and a charge, on the document and on a line,
     * each with its code and, where asked, with the words for it.
     */
    private static SemanticDocument explained(boolean words) {
        SemanticDocument.Builder builder = Documents.oneLineAtNineteenPerCent().toBuilder()
                .put("/BG-1/0/BT-21", "AAI")
                .put("/BG-20/0/BT-92", "1.00").put("/BG-20/0/BT-95", "S")
                .put("/BG-20/0/BT-96", "19").put("/BG-20/0/BT-98", "100")
                .put("/BG-21/0/BT-99", "1.00").put("/BG-21/0/BT-102", "S")
                .put("/BG-21/0/BT-103", "19").put("/BG-21/0/BT-105", "FC")
                .put("/BG-25/0/BG-27/0/BT-136", "1.00").put("/BG-25/0/BG-27/0/BT-140", "ABL")
                .put("/BG-25/0/BG-28/0/BT-141", "1.00").put("/BG-25/0/BG-28/0/BT-145", "PC");
        if (words) {
            builder.put("/BG-1/0/BT-22", "Please note.")
                    .put("/BG-20/0/BT-97", "Volume rebate")
                    .put("/BG-21/0/BT-104", "Freight by road")
                    .put("/BG-25/0/BG-27/0/BT-139", "Damaged goods")
                    .put("/BG-25/0/BG-28/0/BT-144", "Packing in wood");
        }
        return builder.build();
    }

    private static NotPrinted left(String path, NotPrinted.Reason reason) {
        return new NotPrinted(SemanticPath.of(path), reason);
    }

    /** Returns the text of a letter, its whitespace collapsed. */
    private static String letter(SemanticDocument document, RenderOptions options) {
        return Pdf.flat(new PdfRenderer().render(document, options));
    }

    private static String period(RenderLanguage language, String from, String until) {
        SemanticDocument.Builder builder = invoice().toBuilder();
        if (from != null) {
            builder.put("/BG-13/BG-14/BT-73", from);
        }
        if (until != null) {
            builder.put("/BG-13/BG-14/BT-74", until);
        }
        return letter(builder.build(), RenderOptions.defaults().withLanguage(language));
    }

    private static RenderTemplate template(String details) {
        return Templates.of(with("\"furtherDetails\": \"" + details + "\""));
    }

    /** Returns a letter template with members of its letter object. */
    private static String with(String members) {
        return "{\"template\": \"esj-render-template/0.1\", \"layout\": \"letter\","
                + " \"letter\": {" + members + "}}";
    }

    /** Returns the first run of a rendering that says exactly a text. */
    private static Pdf.Run run(byte[] pdf, String text) {
        for (Pdf.Run run : Pdf.runs(pdf, 1)) {
            if (run.text().equals(text)) {
                return run;
            }
        }
        throw new AssertionError("no run says '" + text + "': " + Pdf.runs(pdf, 1));
    }

    /** Asserts that no two characters of any page of a rendering reach into one another. */
    private static void assertUnspoiled(byte[] pdf, String what) {
        List<String> over = new ArrayList<>();
        for (int page = 1; page <= Pdf.pages(pdf); page++) {
            for (String one : Pdf.overprinted(pdf, page)) {
                over.add("page " + page + ": " + one);
            }
        }
        assertEquals(List.of(), over, what);
    }
}

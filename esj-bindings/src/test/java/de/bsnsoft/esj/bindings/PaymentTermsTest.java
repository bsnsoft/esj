package de.bsnsoft.esj.bindings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.imports.ImportNote;
import de.bsnsoft.esj.imports.ImportResult;
import de.bsnsoft.esj.imports.InvoiceReader;
import de.bsnsoft.esj.xr.XrImporter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The payment due date (BT-9) and the payment terms (BT-20) of a document that states more
 * than one payment term, read by both importers.
 *
 * <p>The documents are {@code conformance/factur-x/extended-sub-lines.xml} with its one
 * payment term replaced, the credit note of {@code conformance/creditnote/} with a second
 * payment means, and an invoice of the corpus with a second payment term. Every value in them
 * is made up.
 */
class PaymentTermsTest {

    private static final String EXTENDED = "factur-x/extended-sub-lines.xml";

    private static final String CREDIT_NOTE = "creditnote/credit-note_ubl.xml";

    private static final String UBL_INVOICE =
            "kosit/business-cases/extension/04.02a-INVOICE_ubl.xml";

    /** The one payment term of the document, which the tests replace. */
    private static final String TERMS = "      <ram:SpecifiedTradePaymentTerms>\n"
            + "        <ram:DueDateDateTime>\n"
            + "          <udt:DateTimeString format=\"102\">20270214</udt:DateTimeString>\n"
            + "        </ram:DueDateDateTime>\n"
            + "      </ram:SpecifiedTradePaymentTerms>\n";

    private static final LocalDate FIRST = LocalDate.of(2027, 1, 24);

    static Stream<InvoiceReader> readers() {
        return Stream.of(new StreamingReader(), new XrImporter());
    }

    /** One payment term of a generated document. */
    private record Term(boolean discount, boolean dated, LocalDate date) {

        String xml(int number) {
            StringBuilder xml = new StringBuilder("<ram:SpecifiedTradePaymentTerms>\n")
                    .append("  <ram:Description>Bedingung ").append(number)
                    .append("</ram:Description>\n");
            if (dated) {
                xml.append("  <ram:DueDateDateTime><udt:DateTimeString format=\"102\">")
                        .append(date.toString().replace("-", ""))
                        .append("</udt:DateTimeString></ram:DueDateDateTime>\n");
            }
            if (discount) {
                xml.append("  <ram:ApplicableTradePaymentDiscountTerms>\n")
                        .append("    <ram:CalculationPercent>2.00</ram:CalculationPercent>\n")
                        .append("  </ram:ApplicableTradePaymentDiscountTerms>\n");
            }
            return xml.append("</ram:SpecifiedTradePaymentTerms>\n").toString();
        }
    }

    /**
     * Every combination of cash discount and due date over two and three terms, in every
     * position, with distinct dates and with the same date throughout.
     */
    static Stream<Arguments> combinations() {
        List<Arguments> all = new ArrayList<>();
        for (int count = 2; count <= 3; count++) {
            for (int mask = 0; mask < 1 << (2 * count); mask++) {
                for (boolean sameDate : new boolean[] {false, true}) {
                    List<Term> terms = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        int bits = mask >> (2 * i);
                        terms.add(new Term((bits & 1) != 0, (bits & 2) != 0,
                                sameDate ? FIRST : FIRST.plusDays(10L * i)));
                    }
                    all.add(Arguments.of(terms));
                }
            }
        }
        return all.stream();
    }

    /** What the rule of {@code PaymentTerms} says, written out once more. */
    private static LocalDate expected(List<Term> terms) {
        List<Term> dated = terms.stream().filter(Term::dated).toList();
        if (dated.isEmpty() || discountOnly(terms)) {
            return null;
        }
        if (dated.stream().map(Term::date).distinct().count() == 1) {
            return dated.get(0).date();
        }
        List<Term> without = dated.stream().filter(term -> !term.discount()).toList();
        return without.size() == 1 ? without.get(0).date() : null;
    }

    /**
     * Whether every date is the deadline of a cash discount while a term without one states
     * its text and no date. Every generated term states a text.
     */
    private static boolean discountOnly(List<Term> terms) {
        List<Term> dated = terms.stream().filter(Term::dated).toList();
        return !dated.isEmpty() && dated.stream().allMatch(Term::discount)
                && terms.stream().anyMatch(term -> !term.dated() && !term.discount());
    }

    @ParameterizedTest
    @MethodSource("combinations")
    void bothReadersSettleEveryCombinationAlike(List<Term> terms) {
        StringBuilder xml = new StringBuilder();
        for (int i = 0; i < terms.size(); i++) {
            xml.append(terms.get(i).xml(i + 1));
        }
        byte[] source = extended(xml.toString());

        ImportResult streaming = new StreamingReader().read(source);
        ImportResult xslt = new XrImporter().read(source);

        LocalDate date = expected(terms);
        for (ImportResult result : List.of(streaming, xslt)) {
            assertEquals(date == null ? null : date.toString(), content(result, "/BT-9"),
                    terms.toString());
            StringBuilder text = new StringBuilder();
            for (int i = 1; i <= terms.size(); i++) {
                text.append(i == 1 ? "" : "\n").append("Bedingung ").append(i);
            }
            assertEquals(text.toString(), content(result, "/BT-20"));
            List<ImportNote> several = result.report().notes(ImportNote.Kind.SEVERAL_VALUES);
            long distinct = terms.stream().filter(Term::dated).map(Term::date).distinct()
                    .count();
            if (discountOnly(terms)) {
                assertEquals(1, several.size(), terms.toString());
                assertEquals(ImportNote.Level.WARNING, several.get(0).level());
                assertTrue(several.get(0).message().contains("deadline of a cash discount"),
                        several.get(0).message());
            } else if (distinct <= 1) {
                assertEquals(List.of(), several, terms.toString());
            } else {
                assertEquals(1, several.size(), terms.toString());
                assertEquals(date == null ? ImportNote.Level.WARNING
                        : ImportNote.Level.INFORMATION, several.get(0).level());
                assertEquals("/BT-9", several.get(0).location());
            }
            assertEquals(List.of(), result.report().notes(ImportNote.Kind.DUPLICATE_PATH));
            assertEquals(List.of(), result.report().notes(ImportNote.Kind.MALFORMED));
        }
        assertEquals(streaming.document().values(), xslt.document().values());
        assertEquals(aboutTheTerms(streaming), aboutTheTerms(xslt));
    }

    /** The form the profile EXTENDED is written in, with the words of the note. */
    @ParameterizedTest
    @MethodSource("readers")
    void theDateOfTheTermWithoutADiscountIsTheDueDate(InvoiceReader reader) {
        ImportResult result = reader.read(extended(
                new Term(true, true, FIRST).xml(1)
                        + new Term(false, true, FIRST.plusDays(20)).xml(2)));

        assertEquals("2027-02-13", content(result, "/BT-9"));
        List<ImportNote> notes = result.report().notes(ImportNote.Kind.SEVERAL_VALUES);
        assertEquals(List.of(new ImportNote(ImportNote.Kind.SEVERAL_VALUES,
                ImportNote.Level.INFORMATION, "/BT-9", "2 payment terms of the document state"
                + " different due dates; BT-9 is 2027-02-13, the date of the only one without"
                + " a cash discount, and the others state 2027-01-24 with a cash discount")),
                notes);
        assertEquals(List.of(), result.report().notes(ImportNote.Level.WARNING).stream()
                .filter(note -> note.kind() != ImportNote.Kind.LINE_NOT_COUNTED).toList());
    }

    @ParameterizedTest
    @MethodSource("readers")
    void twoTermsWithoutADiscountLeaveTheDueDateOut(InvoiceReader reader) {
        ImportResult result = reader.read(extended(
                new Term(false, true, FIRST).xml(1)
                        + new Term(false, true, FIRST.plusDays(20)).xml(2)));

        assertNull(content(result, "/BT-9"));
        assertEquals(List.of(new ImportNote(ImportNote.Kind.SEVERAL_VALUES, "/BT-9",
                "2 payment terms of the document state different due dates (2027-01-24,"
                        + " 2027-02-13), and more than one of them carries no cash discount,"
                        + " so no date was written for BT-9")),
                result.report().notes(ImportNote.Kind.SEVERAL_VALUES));
    }

    /** One term is read as it always was, a cash discount or not. */
    @ParameterizedTest
    @MethodSource("readers")
    void oneTermWithADiscountStatesTheDueDate(InvoiceReader reader) {
        ImportResult result = reader.read(extended(new Term(true, true, FIRST).xml(1)));

        assertEquals("2027-01-24", content(result, "/BT-9"));
        assertEquals("Bedingung 1", content(result, "/BT-20"));
        assertEquals(List.of(), result.report().notes(ImportNote.Kind.SEVERAL_VALUES));
    }

    /**
     * The deadline of a cash discount beside "30 days net" without a date is no due date of
     * the invoice.
     */
    @ParameterizedTest
    @MethodSource("readers")
    void theDeadlineOfADiscountBesideANetTermWithoutADateIsNoDueDate(InvoiceReader reader) {
        ImportResult result = reader.read(extended(new Term(true, true, FIRST).xml(1)
                + new Term(false, false, FIRST).xml(2)));

        assertNull(content(result, "/BT-9"));
        assertEquals("Bedingung 1\nBedingung 2", content(result, "/BT-20"));
        assertEquals(List.of(new ImportNote(ImportNote.Kind.SEVERAL_VALUES, "/BT-9",
                "every due date the payment terms of the document state is the deadline of a"
                        + " cash discount (2027-01-24 with a cash discount), and a term without"
                        + " a cash discount states a text but no date, so no date was written"
                        + " for BT-9")),
                result.report().notes(ImportNote.Kind.SEVERAL_VALUES));
    }

    /** So also where two discounts state the same deadline. */
    @ParameterizedTest
    @MethodSource("readers")
    void twoDiscountsWithOneDeadlineBesideANetTermStateNoDueDate(InvoiceReader reader) {
        ImportResult result = reader.read(extended(new Term(true, true, FIRST).xml(1)
                + new Term(true, true, FIRST).xml(2) + new Term(false, false, FIRST).xml(3)));

        assertNull(content(result, "/BT-9"));
        assertEquals(ImportNote.Level.WARNING,
                result.report().notes(ImportNote.Kind.SEVERAL_VALUES).get(0).level());
    }

    /**
     * A term without text and date, here one of a mandate reference only, and a term of text
     * with a cash discount of its own leave the one date alone.
     */
    @ParameterizedTest
    @MethodSource("readers")
    void aTermWithoutTextOrWithADiscountLeavesTheOneDateAlone(InvoiceReader reader) {
        String mandate = "<ram:SpecifiedTradePaymentTerms>\n"
                + "  <ram:DirectDebitMandateID>MANDAT-7</ram:DirectDebitMandateID>\n"
                + "</ram:SpecifiedTradePaymentTerms>\n";
        for (String beside : List.of(mandate, new Term(true, false, FIRST).xml(2))) {
            ImportResult result = reader.read(withDirectDebit(
                    new Term(true, true, FIRST).xml(1) + beside));

            assertEquals("2027-01-24", content(result, "/BT-9"), beside);
            assertEquals(List.of(), result.report().notes(ImportNote.Kind.SEVERAL_VALUES));
        }
    }

    /** A note names at most ten dates, however many terms the document has. */
    @ParameterizedTest
    @MethodSource("readers")
    void aNoteNamesAtMostTenDates(InvoiceReader reader) {
        StringBuilder terms = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            terms.append(new Term(false, true, FIRST.plusDays(i)).xml(i + 1));
        }

        ImportResult result = reader.read(extended(terms.toString()));

        assertNull(content(result, "/BT-9"));
        String message = result.report().notes(ImportNote.Kind.SEVERAL_VALUES).get(0).message();
        assertTrue(message.startsWith("12 payment terms of the document state different due"
                + " dates (2027-01-24, 2027-01-25, "), message);
        assertTrue(message.contains("2027-02-02 and 2 more), "), message);
        assertEquals(10, message.split("2027-", -1).length - 1, message);
    }

    /** A penalty is no cash discount. */
    @ParameterizedTest
    @MethodSource("readers")
    void aPenaltyIsNoDiscount(InvoiceReader reader) {
        String penalty = """
                <ram:SpecifiedTradePaymentTerms>
                  <ram:DueDateDateTime><udt:DateTimeString format="102">20270303</udt:DateTimeString></ram:DueDateDateTime>
                  <ram:ApplicableTradePaymentPenaltyTerms>
                    <ram:CalculationPercent>1.00</ram:CalculationPercent>
                  </ram:ApplicableTradePaymentPenaltyTerms>
                </ram:SpecifiedTradePaymentTerms>
                """;

        ImportResult beside = reader.read(extended(new Term(true, true, FIRST).xml(1)
                + penalty));
        assertEquals("2027-03-03", content(beside, "/BT-9"));

        ImportResult two = reader.read(extended(new Term(false, true, FIRST).xml(1)
                + penalty));
        assertNull(content(two, "/BT-9"));
        assertEquals(ImportNote.Level.WARNING,
                two.report().notes(ImportNote.Kind.SEVERAL_VALUES).get(0).level());
    }

    /** The dates of partial payments are no due date of the whole invoice. */
    @ParameterizedTest
    @MethodSource("readers")
    void partialPaymentsLeaveTheDueDateOut(InvoiceReader reader) {
        String partial = """
                <ram:SpecifiedTradePaymentTerms>
                  <ram:Description>Rate %d</ram:Description>
                  <ram:DueDateDateTime><udt:DateTimeString format="102">%s</udt:DateTimeString></ram:DueDateDateTime>
                  <ram:PartialPaymentAmount>89.25</ram:PartialPaymentAmount>
                </ram:SpecifiedTradePaymentTerms>
                """;

        ImportResult result = reader.read(extended(partial.formatted(1, "20270124")
                + partial.formatted(2, "20270224")));

        assertNull(content(result, "/BT-9"));
        assertEquals("Rate 1\nRate 2", content(result, "/BT-20"));
        ImportNote note = result.report().notes(ImportNote.Kind.SEVERAL_VALUES).get(0);
        assertEquals(ImportNote.Level.WARNING, note.level());
        assertTrue(note.message().contains("2027-01-24 with a partial payment, 2027-02-24 with"
                + " a partial payment"), note.message());
        assertTrue(note.message().contains("some of them are dates of a partial payment"),
                note.message());

        ImportResult same = reader.read(extended(partial.formatted(1, "20270124")
                + partial.formatted(2, "20270124")));
        assertEquals("2027-01-24", content(same, "/BT-9"));
    }

    /** A date that is no date is reported as ever, and decides nothing. */
    @ParameterizedTest
    @MethodSource("readers")
    void aDateThatIsNoDateStaysMalformed(InvoiceReader reader) {
        String broken = new Term(false, true, FIRST).xml(2).replace("20270124", "20271345");

        ImportResult alone = reader.read(extended(broken));
        assertNull(content(alone, "/BT-9"));
        assertEquals(1, alone.report().notes(ImportNote.Kind.MALFORMED).size());
        assertEquals(List.of(), alone.report().notes(ImportNote.Kind.SEVERAL_VALUES));

        ImportResult beside = reader.read(extended(new Term(true, true, FIRST).xml(1) + broken));
        assertNull(content(beside, "/BT-9"));
        assertEquals(List.of(new ImportNote(ImportNote.Kind.MALFORMED, "/BT-9",
                "the content of BT-9 is no value of the registry datatype Date: the eight"
                        + " digits name no day of the calendar")),
                beside.report().notes(ImportNote.Kind.MALFORMED));
        assertTrue(beside.report().notes(ImportNote.Kind.SEVERAL_VALUES).get(0).message()
                .contains("the date of the only one without a cash discount is no date"));
    }

    @Test
    void aStrictReaderRefusesADateThatIsNoDateAmongSeveral() {
        byte[] source = extended(new Term(true, true, FIRST).xml(1)
                + new Term(false, true, FIRST).xml(2).replace("20270124", "2027-01-24"));

        assertThrows(BindingFormatException.class, () -> new StreamingReader(
                ReaderOptions.defaults().withMode(ReaderMode.STRICT)).read(source));
    }

    /** The structured cash discount of XRechnung is a text of lines, and stays one. */
    @ParameterizedTest
    @MethodSource("readers")
    void theCashDiscountOfXRechnungStaysIntact(InvoiceReader reader) {
        String skonto = """
                <ram:SpecifiedTradePaymentTerms>
                  <ram:Description>#SKONTO#TAGE=%d#PROZENT=%s#&#10;</ram:Description>
                </ram:SpecifiedTradePaymentTerms>
                """;

        ImportResult result = reader.read(extended(skonto.formatted(10, "2.00")
                + skonto.formatted(20, "1.00") + new Term(false, true, FIRST).xml(3)));

        assertEquals("#SKONTO#TAGE=10#PROZENT=2.00#\n#SKONTO#TAGE=20#PROZENT=1.00#\n"
                + "Bedingung 3", content(result, "/BT-20"));
        assertEquals("2027-01-24", content(result, "/BT-9"));
    }

    /** The mandate reference said in each term is one value; two of them stay two. */
    @ParameterizedTest
    @MethodSource("readers")
    void aMandateReferenceRepeatedInEachTermIsOneValue(InvoiceReader reader) {
        String mandate = """
                <ram:SpecifiedTradePaymentTerms>
                  <ram:DirectDebitMandateID>%s</ram:DirectDebitMandateID>
                </ram:SpecifiedTradePaymentTerms>
                """;

        ImportResult same = reader.read(withDirectDebit(mandate.formatted("MANDAT-7")
                + mandate.formatted("MANDAT-7")));
        assertEquals("MANDAT-7", content(same, "/BG-16/BG-19/BT-89"));
        assertEquals(List.of(), same.report().notes(ImportNote.Kind.DUPLICATE_PATH));

        ImportResult two = reader.read(withDirectDebit(mandate.formatted("MANDAT-7")
                + mandate.formatted("MANDAT-8")));
        assertEquals("MANDAT-7", content(two, "/BG-16/BG-19/BT-89"));
        assertEquals(1, two.report().notes(ImportNote.Kind.DUPLICATE_PATH).size());
    }

    /** A UBL credit note writes its due date into each payment means. */
    @ParameterizedTest
    @MethodSource("readers")
    void theDueDatesOfTheMeansOfACreditNote(InvoiceReader reader) {
        String second = """
                   <cac:PaymentMeans>
                      <cbc:PaymentMeansCode>58</cbc:PaymentMeansCode>
                      <cbc:PaymentDueDate>%s</cbc:PaymentDueDate>
                      <cac:PayeeFinancialAccount>
                         <cbc:ID>DE02120300000000202051</cbc:ID>
                      </cac:PayeeFinancialAccount>
                   </cac:PaymentMeans>
                   <cac:TaxTotal>""";

        ImportResult differ = reader.read(replace(CREDIT_NOTE, "   <cac:TaxTotal>",
                second.formatted("2026-04-20")));
        assertNull(content(differ, "/BT-9"));
        assertEquals(List.of(new ImportNote(ImportNote.Kind.SEVERAL_VALUES, "/BT-9",
                "2 payment means of the document state different due dates (2026-03-20,"
                        + " 2026-04-20), and the semantic model holds one due date, so no date"
                        + " was written for BT-9")),
                differ.report().notes(ImportNote.Kind.SEVERAL_VALUES));
        assertEquals("DE02120300000000202051", content(differ, "/BG-16/BG-17/1/BT-84"));

        ImportResult same = reader.read(replace(CREDIT_NOTE, "   <cac:TaxTotal>",
                second.formatted("2026-03-20")));
        assertEquals("2026-03-20", content(same, "/BT-9"));
        assertEquals(List.of(), same.report().notes(ImportNote.Kind.SEVERAL_VALUES));
        assertEquals(List.of(), aboutTheTerms(same));
    }

    /** The notes of several payment terms of a UBL invoice are joined, none is lost. */
    @ParameterizedTest
    @MethodSource("readers")
    void theNotesOfSeveralTermsOfAUblInvoiceAreJoined(InvoiceReader reader) {
        String original = "  <cac:PaymentTerms>\n"
                + "    <cbc:Note>Zahlbar innerhalb 14 Tagen nach Erhalt der Rechnung.</cbc:Note>\n"
                + "  </cac:PaymentTerms>";
        ImportResult result = reader.read(replace(UBL_INVOICE, original, original
                + "\n  <cac:PaymentTerms>\n    <cbc:Note>2 % Skonto bis zum 10. Tag</cbc:Note>"
                + "\n    <cbc:Note>Rest netto</cbc:Note>\n  </cac:PaymentTerms>"));

        assertEquals("Zahlbar innerhalb 14 Tagen nach Erhalt der Rechnung.\n"
                + "2 % Skonto bis zum 10. Tag\nRest netto", content(result, "/BT-20"));
        assertEquals(List.of(), result.report().notes(ImportNote.Kind.DUPLICATE_PATH));
    }

    /**
     * The settled document is written back to CII as any other: one payment term with the
     * due date and the joined text, which reads back into the same document.
     */
    @Test
    void theSettledDocumentIsWrittenBackAndReadAgainAlike() {
        SemanticDocument read = new StreamingReader().read(extended(
                new Term(true, true, FIRST).xml(1)
                        + new Term(false, true, FIRST.plusDays(20)).xml(2))).document();

        byte[] written = CiiWriter.write(read);
        String xml = new String(written, StandardCharsets.UTF_8);
        assertEquals(1, xml.split("<ram:SpecifiedTradePaymentTerms>", -1).length - 1, xml);

        SemanticDocument again = new StreamingReader().read(written).document();
        assertEquals(read.values(), again.values());
    }

    /** The notes about the due date and the payment terms, which both readers make alike. */
    private static List<ImportNote> aboutTheTerms(ImportResult result) {
        return result.report().notes().stream()
                .filter(note -> note.location().equals("/BT-9")
                        || note.location().equals("/BT-20"))
                .toList();
    }

    /**
     * The document with a direct debit as its means of payment: the XSLT path writes the
     * mandate reference only inside the payment instructions (BG-16) of a payment means.
     */
    private static byte[] withDirectDebit(String terms) {
        String xml = new String(extended(terms), StandardCharsets.UTF_8);
        String currency = "      <ram:InvoiceCurrencyCode>EUR</ram:InvoiceCurrencyCode>\n";
        assertTrue(xml.contains(currency));
        return xml.replace(currency, currency
                + "      <ram:SpecifiedTradeSettlementPaymentMeans>\n"
                + "        <ram:TypeCode>59</ram:TypeCode>\n"
                + "      </ram:SpecifiedTradeSettlementPaymentMeans>\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] extended(String terms) {
        return replace(EXTENDED, TERMS, terms.indent(6));
    }

    private static byte[] replace(String resource, String from, String to) {
        String xml = Corpus.text(Corpus.ROOT + resource);
        assertTrue(xml.contains(from), from);
        return xml.replace(from, to).getBytes(StandardCharsets.UTF_8);
    }

    private static String content(ImportResult result, String path) {
        return result.document().value(SemanticPath.of(path))
                .map(value -> value.canonicalContent()).orElse(null);
    }
}

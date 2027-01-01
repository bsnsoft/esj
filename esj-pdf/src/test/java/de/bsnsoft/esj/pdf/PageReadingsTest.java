package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What a person sees on a page and the check now says as well: an invoice number with a short
 * word joined to it, the date a page names for a date of the invoice, and the day the
 * longer period beside a cash discount ends on. All values are made up.
 */
class PageReadingsTest {

    private static final String NUMBER = "/BT-1";
    private static final String ISSUED = "/BT-2";
    private static final String DUE = "/BT-9";
    private static final String DELIVERY = "/BG-13/BT-72";

    private static PageCheckReport run(List<String> lines, String... values) {
        PageFiles page = PageFiles.page();
        for (int i = 0; i < lines.size(); i++) {
            page.text(50, 700 - 14 * i, lines.get(i));
        }
        return PageChecks.run(page.save(), PageFiles.invoice(values));
    }

    private static PageCheck value(PageCheckReport report, PageCheck.Kind kind) {
        return report.values().stream().filter(check -> check.kind() == kind).findFirst()
                .orElseThrow();
    }

    private static List<String> onPage(PageCheck check) {
        return check.onPage().stream().map(PageReading::value).toList();
    }

    // ---- an invoicing period by its months ----------------------------------------------

    private static final String START = "/BG-14/BT-73";
    private static final String END = "/BG-14/BT-74";

    private static PageCheckReport period(List<String> lines) {
        return run(lines, ISSUED, "2027-03-25", START, "2026-03-01", END, "2027-03-20");
    }

    /**
     * A page that names a period by the months of its days: each line of the overview, and
     * once the whole of it, the second month often in the next line of the cell.
     */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            03/2026 - 03/2027      | ''
            03/2026 -              | 03/2027
            03/2026                | 03/2027
            Zeitraum 03/2026 bis   | 03/2027
            März 2026 – März 2027  | ''
            """)
    void aPeriodIsFoundByTheMonthsOfItsDays(String line, String next) {
        List<String> lines = new java.util.ArrayList<>(List.of("Rechnungsdatum 25.03.2027",
                "Pos. 1 Wartung 03/2026", "Pos. 2 Wartung 03/2026", line));
        if (!next.isEmpty()) {
            lines.add(next);
        }
        PageCheckReport report = period(lines);
        for (PageCheck.Kind kind : List.of(PageCheck.Kind.PERIOD_START,
                PageCheck.Kind.PERIOD_END)) {
            PageCheck check = value(report, kind);
            assertEquals(PageCheck.Status.FOUND, check.status(), kind + " " + line);
            assertEquals(PageCheck.Reason.MONTH, check.reason().orElseThrow(), line);
            assertFalse(check.occurrences().get(0).boxes().isEmpty(), line);
        }
        assertEquals("03/2027", value(report, PageCheck.Kind.PERIOD_END).occurrences().get(0)
                .text().replace("März 2027", "03/2027"));
        assertEquals(PageCheckReport.Status.MATCH, report.status(), () -> report.findings()
                .toString());
    }

    /** A month one off is not the month of the day, before or after. */
    @ParameterizedTest
    @ValueSource(strings = {"02/2026 - 02/2027", "04/2026 - 04/2027", "03/2025 - 03/2028",
        "03/2024 - 03/2029", "Februar 2026 – Februar 2027", "2026-04 - 2027-04"})
    void aMonthOneOffIsNotTheMonthOfTheDay(String printed) {
        PageCheckReport report = period(List.of("Rechnungsdatum 25.03.2027", printed));
        for (PageCheck.Kind kind : List.of(PageCheck.Kind.PERIOD_START,
                PageCheck.Kind.PERIOD_END)) {
            assertTrue(value(report, kind).status() != PageCheck.Status.FOUND,
                    kind + " " + printed);
        }
    }

    /** Another day at the period stays a mismatch, and the check names it. */
    @ParameterizedTest
    @ValueSource(strings = {"Leistungszeitraum 01.03.2026 bis 31.03.2027",
        "Leistungszeitraum: 01.03.2026 – 31.03.2027", "Abrechnungszeitraum 01.03.2026 - 31.03.2027",
        "Billing period 01.03.2026 to 31.03.2027"})
    void anotherLastDayOfThePeriodIsNamed(String printed) {
        PageCheckReport report = period(List.of("Rechnungsdatum 25.03.2027", printed));
        assertEquals(PageCheck.Status.FOUND, value(report, PageCheck.Kind.PERIOD_START)
                .status(), printed);
        PageCheck end = value(report, PageCheck.Kind.PERIOD_END);
        assertEquals(PageCheck.Status.MISSING, end.status(), printed);
        assertEquals(List.of("2027-03-31"), onPage(end), printed);
        assertTrue(report.findings().stream().anyMatch(finding -> finding.toString().endsWith(
                "the pages name 2027-03-31")), () -> report.findings().toString());
    }

    @Test
    void anotherFirstDayOfThePeriodIsNamed() {
        PageCheckReport report = period(List.of("Rechnungsdatum 25.03.2027",
                "Leistungszeitraum vom 02.03.2026 bis 20.03.2027"));
        PageCheck start = value(report, PageCheck.Kind.PERIOD_START);
        assertEquals(PageCheck.Status.MISSING, start.status());
        assertEquals(List.of("2026-03-02"), onPage(start));
        assertEquals(PageCheck.Status.FOUND, value(report, PageCheck.Kind.PERIOD_END).status());
    }

    /** Without a word for the period, a range of other days names nothing. */
    @ParameterizedTest
    @ValueSource(strings = {"01.03.2026 bis 31.03.2027", "Bestellung 01.03.2026 - 31.03.2027",
        "Leistungszeitraum 01.03.2026, Bestellung 31.03.2027"})
    void aRangeWithoutAWordForThePeriodNamesNothing(String printed) {
        PageCheck end = value(period(List.of("Rechnungsdatum 25.03.2027", printed)),
                PageCheck.Kind.PERIOD_END);
        assertEquals(PageCheck.Status.MISSING, end.status(), printed);
        assertTrue(end.onPage().isEmpty(), () -> printed + ": " + onPage(end));
    }

    // ---- the invoice number with a word joined to it -------------------------------------

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            4711008    | 4711008/T             | 4711008/T
            4711008    | Rechnung 4711008-DE   | 4711008-DE
            4711008    | RE-4711008            | RE-4711008
            4711008    | Nr. RE-4711008/T      | RE-4711008/T
            4711008    | 4711008_AB            | 4711008_AB
            4711008    | 4711008.x             | 4711008.x
            RE-2026-17 | RE-2026-17/K          | RE-2026-17/K
            """)
    void aShortWordOfLettersLeavesTheNumber(String value, String printed, String place) {
        PageCheck check = PageFiles.check(printed, NUMBER, value);
        assertEquals(PageCheck.Status.FOUND, check.status(), printed);
        assertEquals(place, check.occurrences().get(0).text(), printed);
        assertFalse(check.occurrences().get(0).boxes().isEmpty(), printed);
        assertTrue(check.onPage().isEmpty(), printed);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            4711008 | 4711008/2           | 4711008/2
            4711008 | 2026-4711008        | 2026-4711008
            4711008 | 4711008-01          | 4711008-01
            4711008 | RE-4711008/2        | RE-4711008/2
            4711008 | 4711008-Kopie       | 4711008-Kopie
            4711008 | 4711008-DE-2        | 4711008-DE-2
            4711008 | Art.-Nr. 4711008-12 | 4711008-12
            2026-17 | 2026-17-2           | 2026-17-2
            4711008 | 4711008/ABCD9       | 4711008/ABCD9
            """)
    void moreThanAWordMayBeAnotherInvoice(String value, String printed, String named) {
        PageCheckReport report = run(List.of(printed), NUMBER, value);
        PageCheck check = value(report, PageCheck.Kind.INVOICE_NUMBER);
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
        assertEquals(List.of(named), onPage(check), printed);
        assertEquals(named, check.onPage().get(0).text(), printed);
        assertEquals(1, check.onPage().get(0).page());
        assertEquals("WARNING PAGE-VALUE-MISSING: the invoice number " + value + " is not in"
                + " the text of the pages; the pages name " + named,
                report.findings().get(0).toString());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            471     | 471/T
            471     | RE-471
            0815    | 0815a
            0815    | 20260815
            0815    | X0815
            """)
    void aNumberThatIsTooShortOrGluedStaysMissingAndNamesNothing(String value,
                                                                 String printed) {
        PageCheck check = PageFiles.check(printed, NUMBER, value);
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
        assertTrue(check.onPage().isEmpty(), printed);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Rechnungsnummer 4711008", "Rechnungsnummer: 4711008",
        "Rechnung Nr. 4711008", "Rechnungs-Nr.: 4711008", "Rechnungsnr. 4711008",
        "Beleg-Nr. 4711008", "Belegnummer 4711008", "Invoice no. 4711008",
        "Invoice number: 4711008", "RECHNUNG 4711008", "Invoice #4711008"})
    void aNumberOfTheInvoiceWithAWordIsFoundWithoutItBehindAWordForIt(String printed) {
        for (String value : List.of("4711008/T", "4711008-DE", "RE-4711008")) {
            PageCheck check = PageFiles.check(printed, NUMBER, value);
            assertEquals(PageCheck.Status.FOUND, check.status(), printed + " / " + value);
            assertEquals("4711008", check.occurrences().get(0).text(), printed);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"4711008", "Kundennummer 4711008", "Kunden-Nr. 4711008",
        "Artikel 4711008", "Auftrag 4711008", "Lfs.-Nr. 4711008", "Rechnung 12 4711008"})
    void withoutAWordForItTheNumberWithoutTheWordIsNotTheNumber(String printed) {
        PageCheck check = PageFiles.check(printed, NUMBER, "4711008/T");
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
    }

    @Test
    void theNumberOfTheInvoiceWithAnotherWordIsNamed() {
        PageCheck check = value(run(List.of("4711008/X"), NUMBER, "4711008/T"),
                PageCheck.Kind.INVOICE_NUMBER);
        assertEquals(PageCheck.Status.MISSING, check.status());
        assertEquals(List.of("4711008/X"), onPage(check));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Rechnungsnummer 4711009", "Rechnungs-Nr.: RE-4711009",
        "Invoice no. 4711009"})
    void anotherNumberBehindAWordForTheInvoiceNumberIsNamed(String printed) {
        PageCheck check = value(run(List.of(printed), NUMBER, "4711008"),
                PageCheck.Kind.INVOICE_NUMBER);
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
        assertEquals(1, check.onPage().size(), printed);
        assertTrue(check.onPage().get(0).value().endsWith("4711009"), printed);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Kundennummer 4711009", "Artikel 4711009",
        "Rechnungsdatum 4711009"})
    void aNumberBehindAnotherWordIsNotNamed(String printed) {
        PageCheck check = value(run(List.of(printed), NUMBER, "4711008"),
                PageCheck.Kind.INVOICE_NUMBER);
        assertTrue(check.onPage().isEmpty(), printed);
    }

    /**
     * A word that ends in {@code rechnung} or {@code gutschrift}, with {@code Nr} or
     * {@code Nummer} behind it, names the invoice number as well.
     */
    @ParameterizedTest
    @ValueSource(strings = {"SAMMELRECHNUNG Nr. 2027-0042", "EINKAUFSGUTSCHRIFT Nr: G-17",
        "Abschlagsrechnung Nummer 815", "Gutschrift Nr 12", "Sammelrechnung Nr.: 2027-0042",
        "Einkaufsgutschrift Nummer: G-17"})
    void aWordThatEndsInInvoiceOrCreditNoteWithANumberWordNamesTheNumber(String printed) {
        PageCheck check = value(run(List.of(printed), NUMBER, "9999-0001"),
                PageCheck.Kind.INVOICE_NUMBER);
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
        assertEquals(1, check.onPage().size(), printed);
        assertTrue(printed.endsWith(check.onPage().get(0).value()), printed);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SAMMELRECHNUNG Nr. 4711008", "EINKAUFSGUTSCHRIFT Nr: 4711008",
        "Abschlagsrechnung Nummer 4711008", "Gutschrift Nr 4711008"})
    void behindSuchAWordTheNumberWithoutItsWordIsFound(String printed) {
        PageCheck check = PageFiles.check(printed, NUMBER, "4711008/T");
        assertEquals(PageCheck.Status.FOUND, check.status(), printed);
        assertEquals("4711008", check.occurrences().get(0).text(), printed);
    }

    /**
     * The word must end in {@code rechnung} or {@code gutschrift}, and a word for a number
     * must follow; {@code Rechnung} alone names what it named before.
     */
    @ParameterizedTest
    @ValueSource(strings = {"Rechnungsbetrag 12,00", "Rechnungsstellung Nr 5",
        "Gutschriftsbetrag Nr 5", "Sammelrechnung 5", "Rechnung 5"})
    void aWordThatOnlyContainsInvoiceNamesNoNumber(String printed) {
        PageCheck check = value(run(List.of(printed), NUMBER, "9999-0001"),
                PageCheck.Kind.INVOICE_NUMBER);
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
        assertTrue(check.onPage().isEmpty(), printed);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Rechnungsstellung Nr 4711008", "Sammelrechnung 4711008"})
    void withoutSuchAWordTheNumberWithoutItsWordIsNotTheNumber(String printed) {
        PageCheck check = PageFiles.check(printed, NUMBER, "4711008/T");
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
    }

    /** A line of 100 000 characters full of such words is read in time. */
    @Test
    void aLongLineOfSuchWordsIsReadInTime() {
        String line = "Sammelrechnungsammelrechnung Nr. 1 ".repeat(2_900);
        assertTrue(line.length() >= 100_000);
        long start = System.nanoTime();
        PageCheck check = value(run(List.of(line), NUMBER, "9999-0001"),
                PageCheck.Kind.INVOICE_NUMBER);
        assertEquals(PageCheck.Status.MISSING, check.status());
        assertFalse(check.onPage().isEmpty());
        assertTrue(System.nanoTime() - start < 20_000_000_000L,
                () -> (System.nanoTime() - start) / 1_000_000 + " ms");
    }

    /** The digits of an account number are no invoice number, with a word joined or not. */
    @Test
    void thePartsOfAnAccountAreNoNumber() {
        for (String printed : List.of("IBAN DE89 3704 0044 0532 0130 00",
                "IBAN DE89-3704-0044-0532-0130-00", "DE89370400440532013000")) {
            for (String value : List.of("0532", "0044-0532", "3704/DE")) {
                PageCheck check = PageFiles.check(printed, NUMBER, value);
                assertEquals(PageCheck.Status.MISSING, check.status(), printed + " " + value);
                assertTrue(check.onPage().isEmpty(), printed + " " + value);
            }
        }
    }

    // ---- a date the page names for a date of the invoice ---------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"Leistungsdatum ist der 15.05.2026", "Lieferdatum: 15.05.2026",
        "Lieferdatum 15.5.26", "geliefert am 15.05.2026", "Leistung vom 15.05.2026",
        "Datum der Lieferung: 15.05.2026", "Liefer-/Leistungsdatum 15.05.2026",
        "Delivery date: May 15, 2026", "Date of supply 2026-05-15", "delivered on 15 May 2026",
        "Liefertag 15. Mai 2026"})
    void aDeliveryDateBehindAWordForItIsNamed(String printed) {
        PageCheckReport report = run(List.of("Rechnungsdatum 20.05.2026", printed), ISSUED,
                "2026-05-20", DELIVERY, "2026-05-14");
        PageCheck check = value(report, PageCheck.Kind.DELIVERY_DATE);
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
        assertEquals(List.of("2026-05-15"), onPage(check), printed);
        assertEquals("WARNING PAGE-VALUE-MISSING: the delivery date 2026-05-14 is not in the"
                + " text of the pages; the pages name 2026-05-15",
                report.findings().get(0).toString(), printed);
        assertTrue(value(report, PageCheck.Kind.INVOICE_DATE).onPage().isEmpty(), printed);
    }

    @Test
    void aDeliveryDateBelowAColumnHeadIsNamed() {
        PageFiles page = PageFiles.page().text(50, 700, "Rechnungsdatum").text(200, 700,
                "Lieferdatum").text(50, 686, "20.05.2026").text(200, 686, "15.05.2026");
        PageCheckReport report = PageChecks.run(page.save(), PageFiles.invoice(ISSUED,
                "2026-05-20", DELIVERY, "2026-05-14"));
        PageCheck check = value(report, PageCheck.Kind.DELIVERY_DATE);
        assertEquals(PageCheck.Status.MISSING, check.status());
        assertEquals(List.of("2026-05-15"), onPage(check));
        PageBox box = check.onPage().get(0).boxes().get(0);
        assertTrue(box.left() >= 199 && box.top() < 700, box::toString);
    }

    @Test
    void aColumnHeadFarAboveOrBesideNamesNothing() {
        PageFiles page = PageFiles.page().text(200, 700, "Lieferdatum")
                .text(50, 686, "15.05.2026").text(200, 600, "16.05.2026");
        PageCheck check = value(PageChecks.run(page.save(), PageFiles.invoice(ISSUED,
                "2026-05-20", DELIVERY, "2026-05-14")), PageCheck.Kind.DELIVERY_DATE);
        assertEquals(PageCheck.Status.MISSING, check.status());
        assertTrue(check.onPage().isEmpty(), () -> onPage(check).toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Lfd. 15.05.2026", "Lfs.-Nr. 815 vom 15.05.2026",
        "Lieferschein vom 15.05.2026", "15.05.2026", "Lieferscheindatum 15.05.2026",
        "Lieferdatum siehe Lieferschein 815 vom 15.05.2026", "Bestellung vom 15.05.2026",
        "Delivery date 05/06/2026"})
    void aDateWithoutAWordForTheDeliveryIsNotNamed(String printed) {
        PageCheck check = value(run(List.of("Rechnungsdatum 20.05.2026", printed), ISSUED,
                "2026-05-20", DELIVERY, "2026-05-14"), PageCheck.Kind.DELIVERY_DATE);
        assertTrue(check.onPage().isEmpty(), () -> printed + ": " + onPage(check));
    }

    @Test
    void severalDatesAreNamedUpToThree() {
        PageCheck check = value(run(List.of("Lieferdatum 15.05.2026", "Lieferdatum 16.05.2026",
                "Lieferdatum 15.05.2026", "Lieferdatum 17.05.2026", "Lieferdatum 18.05.2026"),
                ISSUED, "2026-05-20", DELIVERY, "2026-05-14"), PageCheck.Kind.DELIVERY_DATE);
        assertEquals(List.of("2026-05-15", "2026-05-16", "2026-05-17"), onPage(check));
    }

    @Test
    void aDeliveryDateThatIsFoundNamesNothing() {
        PageCheck check = value(run(List.of("Lieferdatum 15.05.2026", "Lieferdatum 14.05.2026"),
                ISSUED, "2026-05-20", DELIVERY, "2026-05-14"), PageCheck.Kind.DELIVERY_DATE);
        assertEquals(PageCheck.Status.FOUND, check.status());
        assertTrue(check.onPage().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Rechnungsdatum: 21.05.2026", "Belegdatum 21.05.2026",
        "Invoice date: 2026-05-21"})
    void anInvoiceDateBehindAWordForItIsNamed(String printed) {
        PageCheckReport report = run(List.of(printed), ISSUED, "2026-05-20");
        PageCheck check = value(report, PageCheck.Kind.INVOICE_DATE);
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
        assertEquals(List.of("2026-05-21"), onPage(check), printed);
        assertTrue(report.findings().get(0).message().endsWith("; the pages name 2026-05-21"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"f\u00e4llig am 25.06.2026", "zahlbar bis 25.06.2026",
        "Due date: 2026-06-25", "F\u00e4lligkeitsdatum 25.06.2026"})
    void aDueDateBehindAWordForItIsNamed(String printed) {
        PageCheckReport report = run(List.of("Rechnungsdatum 20.05.2026", printed), ISSUED,
                "2026-05-20", DUE, "2026-06-19");
        PageCheck check = value(report, PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status(), printed);
        assertEquals(List.of("2026-06-25"), onPage(check), printed);
        assertEquals(OptionalInt.of(30), check.days(), printed);
        assertTrue(check.pageDays().isEmpty(), printed);
        assertTrue(report.findings().stream().anyMatch(finding -> finding.message()
                .endsWith("; the pages name 2026-06-25")), printed);
    }

    /** A value of another kind than a date says nothing about the date behind its word. */
    @Test
    void theValuesOfOtherKindsNameNothing() {
        PageCheckReport report = run(List.of("Lieferdatum 15.05.2026"), ISSUED, "2026-05-20",
                NUMBER, "4711008", "/BG-22/BT-112", "119.00");
        for (PageCheck check : report.values()) {
            assertTrue(check.onPage().isEmpty(), check.kind()::toString);
        }
    }

    // ---- the payment period --------------------------------------------------------------

    @Test
    void aDueDateAsAPaymentPeriodCarriesItsDays() {
        PageCheck check = value(run(List.of("Rechnungsdatum 20.05.2026",
                "Zahlbar innerhalb von 30 Tagen netto"), ISSUED, "2026-05-20", DUE,
                "2026-06-19"), PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Reason.PAYMENT_PERIOD, check.reason().orElseThrow());
        assertEquals(OptionalInt.of(30), check.days());
        assertEquals(OptionalInt.of(30), check.pageDays());
        assertTrue(check.onPage().isEmpty());
    }

    @Test
    void theOtherValuesCarryNoDays() {
        for (PageCheck check : run(List.of("Lieferdatum 15.05.2026"), ISSUED, "2026-05-20",
                DELIVERY, "2026-05-14").values()) {
            assertTrue(check.days().isEmpty() && check.pageDays().isEmpty());
        }
    }

    // ---- bounds ----------------------------------------------------------------------------

    /** A page full of words for dates and of dates costs what its length costs. */
    @Test
    void aPageFullOfWordsForDatesNamesAtMostThree() {
        PageFiles page = PageFiles.page();
        StringBuilder operators = new StringBuilder();
        for (int line = 0; line < 200; line++) {
            operators.append(PageFiles.line(10, 830 - 4 * line, 2,
                    ("Lieferdatum " + (1 + line % 28) + ".02.2026 Rechnungsnummer 4711" + line
                            + " ").repeat(4))).append('\n');
        }
        page.draw(operators.toString());
        PageCheckReport report = PageChecks.run(page.save(), PageFiles.invoice(ISSUED,
                "2026-02-20", DELIVERY, "2026-03-14", NUMBER, "4711008"));
        assertEquals(3, value(report, PageCheck.Kind.DELIVERY_DATE).onPage().size());
        assertEquals(3, value(report, PageCheck.Kind.INVOICE_NUMBER).onPage().size());
    }
}

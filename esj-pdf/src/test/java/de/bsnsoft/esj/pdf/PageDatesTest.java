package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The delivery date, the invoicing period and the due date: how a page may write them, and
 * what a page says about a due date when it names a payment period instead.
 */
class PageDatesTest {

    private static final String ISSUED = "/BT-2";
    private static final String DUE = "/BT-9";
    private static final String DELIVERY = "/BG-13/BT-72";
    private static final String START = "/BG-14/BT-73";
    private static final String END = "/BG-14/BT-74";

    /** The invoice date of the tests of the due date. */
    private static final String INVOICE_DAY = "2026-12-01";

    private static PageCheckReport run(byte[] pdf, String... values) {
        return PageChecks.run(pdf, PageFiles.invoice(values));
    }

    private static PageCheckReport run(List<String> lines, String... values) {
        PageFiles page = PageFiles.page();
        for (int i = 0; i < lines.size(); i++) {
            page.text(50, 700 - 14 * i, lines.get(i));
        }
        return run(page.save(), values);
    }

    private static PageCheck value(PageCheckReport report, PageCheck.Kind kind) {
        return report.values().stream().filter(check -> check.kind() == kind).findFirst()
                .orElseThrow();
    }

    /** Returns what became of a due date so many days after the invoice date. */
    private static PageCheckReport due(int days, String... lines) {
        return run(List.of(lines), ISSUED, INVOICE_DAY, DUE,
                java.time.LocalDate.parse(INVOICE_DAY).plusDays(days).toString());
    }

    // ---- the delivery date ---------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"Lieferdatum: 03.12.2026", "03.12.26", "3. Dezember 2026",
        "2026-12-03", "Delivery date: Dec 3, 2026", "12/03/2026", "20261203"})
    void aDeliveryDateIsFoundAsADate(String printed) {
        PageCheck check = value(run(List.of(printed), DELIVERY, "2026-12-03"),
                PageCheck.Kind.DELIVERY_DATE);
        assertEquals(PageCheck.Status.FOUND, check.status(), printed);
        assertEquals("/BG-13/BT-72", check.path().toString());
    }

    @Test
    void anotherDeliveryDateIsMissing() {
        PageCheckReport report = run(List.of("Rechnungsdatum 01.12.2026",
                "Lieferdatum 04.12.2026"), ISSUED, "2026-12-01", DELIVERY, "2026-12-03");
        PageCheck delivery = value(report, PageCheck.Kind.DELIVERY_DATE);
        assertEquals(PageCheck.Status.MISSING, delivery.status());
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
        assertEquals("WARNING PAGE-VALUE-MISSING: the delivery date 2026-12-03 is not in the"
                + " text of the pages", report.findings().get(0).toString());
    }

    /** One date on the page is both, where the invoice was written on the day of delivery. */
    @Test
    void aDeliveryOnTheInvoiceDateNeedsNoSecondDate() {
        PageCheckReport report = run(List.of("Datum 01.12.2026"), ISSUED, "2026-12-01",
                DELIVERY, "2026-12-01");
        assertEquals(PageCheck.Status.FOUND,
                value(report, PageCheck.Kind.DELIVERY_DATE).status());
        assertEquals(PageCheckReport.Status.MATCH, report.status());
    }

    @Test
    void anInvoiceWithoutADeliveryDateHasNone() {
        PageCheckReport report = run(List.of("Datum 01.12.2026"), ISSUED, "2026-12-01");
        assertTrue(report.values().stream()
                .noneMatch(check -> check.kind() == PageCheck.Kind.DELIVERY_DATE));
    }

    /** What stands where nobody can read it is not compared, as the invoice date is not. */
    @Test
    void aDeliveryDateBesideAScanIsNotCompared() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17 01.12.2026").next()
                .picture(0, 0, 595, 842).save();
        PageCheckReport report = run(pdf, "/BT-1", "R-17", ISSUED, "2026-12-01", DELIVERY,
                "2026-12-03");
        PageCheck delivery = value(report, PageCheck.Kind.DELIVERY_DATE);
        assertEquals(PageCheck.Status.NOT_COMPARED, delivery.status());
        assertEquals(PageCheck.Reason.NO_TEXT, delivery.reason().orElseThrow());
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
    }

    // ---- the invoicing period ------------------------------------------------------------

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            2026-12-05 | 2026-12-17 | Leistungszeitraum 05.12.2026 - 17.12.2026
            2026-12-05 | 2026-12-17 | Leistungszeitraum 05.12.2026 \u2013 17.12.2026
            2026-12-05 | 2026-12-17 | vom 05.12.2026 bis 17.12.2026
            2026-12-05 | 2026-12-17 | 05.12. \u2013 17.12.2026
            2026-12-05 | 2026-12-17 | 5.12. bis 17.12.2026
            2026-12-05 | 2026-12-17 | Period: Dec 5, 2026 to Dec 17, 2026
            2026-12-01 | 2026-12-31 | Leistungszeitraum Dezember 2026
            2026-12-01 | 2026-12-31 | Leistungszeitraum Dez. 2026
            2026-12-01 | 2026-12-31 | Service period December 2026
            2026-12-01 | 2026-12-31 | Zeitraum 12/2026
            2026-12-01 | 2026-12-31 | Zeitraum 12.2026
            2026-12-01 | 2026-12-31 | Period 2026-12
            2026-12-01 | 2026-12-31 | 01.12. \u2013 31.12.2026
            2026-12-01 | 2026-12-31 | Miete Dezember 2026
            2026-02-01 | 2026-02-28 | Februar 2026
            2026-11-01 | 2026-12-31 | November \u2013 Dezember 2026
            2026-11-01 | 2026-12-31 | November 2026 - Dezember 2026
            2026-11-01 | 2026-12-31 | 11/2026 - 12/2026
            2026-11-01 | 2026-12-31 | 01.11. \u2013 31.12.2026
            2026-12-01 | 2027-01-31 | Dezember 2026 \u2013 Januar 2027
            """)
    void aPeriodIsFound(String start, String end, String printed) {
        PageCheckReport report = run(List.of(printed), START, start, END, end);
        assertEquals(PageCheck.Status.FOUND, value(report, PageCheck.Kind.PERIOD_START).status(),
                () -> printed + " begins on " + start);
        assertEquals(PageCheck.Status.FOUND, value(report, PageCheck.Kind.PERIOD_END).status(),
                () -> printed + " ends on " + end);
        assertEquals(PageCheckReport.Status.MATCH, report.status());
    }

    /** A month stands for a period only where the period is the whole month. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            2026-12-02 | 2026-12-31 | Dezember 2026
            2026-12-01 | 2026-12-30 | Dezember 2026
            2026-12-01 | 2026-12-31 | November 2026
            2026-12-01 | 2026-12-31 | Dezember 2025
            2026-12-01 | 2026-12-31 | 11/2026
            2026-12-01 | 2026-12-31 | 12/2025
            2026-12-01 | 2026-12-31 | 12/20261
            2026-12-01 | 2026-12-31 | 2026-12-15
            2026-12-01 | 2026-12-31 | 15.12.2026
            2026-12-01 | 2026-12-31 | 02.12. \u2013 31.12.2026
            2026-11-01 | 2026-12-31 | Dezember 2026
            """)
    void aMonthIsNoPeriodThatIsNotTheWholeMonth(String start, String end, String printed) {
        PageCheckReport report = run(List.of(printed), START, start, END, end);
        assertTrue(value(report, PageCheck.Kind.PERIOD_START).status()
                != PageCheck.Status.FOUND, () -> printed + " does not begin on " + start);
    }

    /** The last day of a month is a date, and no month on its own. */
    @Test
    void aDayInTheMonthIsNoFirstDay() {
        PageCheckReport report = run(List.of("31. Dezember 2026"), START, "2026-12-01", END,
                "2026-12-31");
        assertEquals(PageCheck.Status.MISSING,
                value(report, PageCheck.Kind.PERIOD_START).status());
        assertEquals(PageCheck.Status.FOUND, value(report, PageCheck.Kind.PERIOD_END).status());
        assertEquals(PageCheckReport.Status.MISMATCH, report.status());
    }

    @Test
    void theLinesOfAnInvoiceHaveTheirOwnPeriods() {
        PageCheckReport report = run(List.of("Dezember 2026"), START, "2026-12-01", END,
                "2026-12-31", "/BG-25/0/BG-26/BT-134", "2026-11-01", "/BG-25/0/BG-26/BT-135",
                "2026-11-30");
        assertEquals(2, report.values().size());
        assertEquals(PageCheckReport.Status.MATCH, report.status());
    }

    // ---- the due date --------------------------------------------------------------------

    @Test
    void aDueDateIsFoundAsADate() {
        PageCheckReport report = due(14, "Rechnungsdatum 01.12.2026",
                "Bitte zahlen Sie bis zum 15.12.2026.");
        PageCheck check = value(report, PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.FOUND, check.status());
        assertTrue(check.reason().isEmpty());
        assertEquals(PageCheckReport.Status.MATCH, report.status());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Zahlbar innerhalb von 30 Tagen ohne Abzug.", "Zahlungsziel: 30 Tage netto",
        "Zahlbar innerhalb von 30 Tagen", "30 Tage netto Kasse", "Zahlungsbedingungen: 30 T. netto",
        "Zahlbar innerhalb 30 Kalendertagen nach Rechnungsdatum", "zahlbar binnen 30 Tagen",
        "Payment due within 30 days", "Terms: net 30", "Payable within 30 calendar days.",
        "Net 30 days", "F\u00e4llig in 30 Tagen"})
    void aDueDateIsFoundAsAPaymentPeriod(String printed) {
        PageCheckReport report = due(30, "Rechnungsdatum 01.12.2026", printed);
        PageCheck check = value(report, PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.FOUND, check.status(), printed);
        assertEquals(PageCheck.Reason.PAYMENT_PERIOD, check.reason().orElseThrow(), printed);
        assertTrue(check.occurrences().get(0).text().startsWith("30"), printed);
        assertEquals(PageCheckReport.Status.MATCH, report.status(), printed);
    }

    /** Thirty days from the first of December are the last day of the year. */
    @Test
    void theDaysAreCountedOnTheCalendar() {
        PageCheckReport report = run(List.of("Zahlbar innerhalb von 30 Tagen"), ISSUED,
                "2026-12-01", DUE, "2026-12-31");
        assertEquals(PageCheck.Status.FOUND, value(report, PageCheck.Kind.DUE_DATE).status());
        report = run(List.of("Zahlbar innerhalb von 30 Tagen"), ISSUED, "2026-12-01", DUE,
                "2027-01-01");
        assertEquals(PageCheck.Status.NOT_COMPARED,
                value(report, PageCheck.Kind.DUE_DATE).status());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Zahlbar innerhalb von 10 Tagen mit 2 % Skonto oder innerhalb von 30 Tagen netto.",
        "Zahlbar innerhalb von 10 Tagen mit 2 % Skonto, 30 Tage netto",
        "2 % Skonto bei Zahlung innerhalb von 10 Tagen, 30 Tage ohne Abzug",
        "Zahlungsziel 30 Tage netto, bei Zahlung innerhalb 10 Tagen 2 % Skonto",
        "2% discount if paid within 10 days, net 30 days",
        "Payment: 10 days 2 % discount, 30 days net"})
    void aDueDateAtTheEndOfACashDiscountIsNotWhatThePageGrants(String printed) {
        PageCheckReport report = due(10, "Rechnungsdatum 01.12.2026", printed);
        PageCheck check = value(report, PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.MISSING, check.status(), printed);
        assertEquals(PageCheck.Reason.CASH_DISCOUNT, check.reason().orElseThrow(), printed);
        assertEquals(PageCheckReport.Status.MISMATCH, report.status(), printed);
        assertEquals(List.of("WARNING PAGE-DUE-DATE-DISCOUNT: the due date 2026-12-11 is the"
                + " last day of the cash discount: the XML is due after 10 days, the pages grant"
                + " 30 days without discount"),
                report.findings().stream().map(PageFinding::toString).toList(), printed);
    }

    /** A statement may go over two lines, and two lines may be one statement. */
    @ParameterizedTest
    @ValueSource(strings = {
        "Zahlbar innerhalb von 10 Tagen mit 2 % Skonto oder|innerhalb von 30 Tagen netto.",
        "Zahlbar innerhalb 10 Tagen abz\u00fcglich 2 % Skonto|Zahlbar innerhalb 30 Tagen ohne"
                + " Abzug",
        "Zahlungsbedingungen:|10 Tage 2 % Skonto|30 Tage netto"})
    void aStatementGoesOverLines(String printed) {
        PageCheck check = value(due(10, printed.split("\\|")), PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Reason.CASH_DISCOUNT, check.reason().orElseThrow(), printed);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            10 | cash-discount
            20 | cash-discount
            30 | payment-period
            15 | no-payment-period
            """)
    void twoStepsOfDiscount(int days, String reason) {
        PageCheck check = value(due(days, "Zahlungsbedingungen: 10 Tage 3 %, 20 Tage 2 %,"
                + " 30 Tage netto"), PageCheck.Kind.DUE_DATE);
        assertEquals(reason, check.reason().orElseThrow().id(), () -> days + " days");
    }

    /** A page that grants nothing but the discount period gives the due date with it. */
    @Test
    void aDiscountAloneIsThePeriod() {
        PageCheck check = value(due(10, "Zahlbar innerhalb 10 Tagen abz\u00fcglich 2 % Skonto"),
                PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.FOUND, check.status());
        assertEquals(PageCheck.Reason.PAYMENT_PERIOD, check.reason().orElseThrow());
    }

    /** A number of days that is about something else is no period of payment. */
    @ParameterizedTest
    @ValueSource(strings = {
        "Zahlbar innerhalb 10 Tagen mit 2 % Skonto|Reklamationen innerhalb von 30 Tagen",
        "Zahlbar innerhalb 10 Tagen mit 2 % Skonto.|Widerrufsrecht: 30 Tage",
        "Zahlbar innerhalb 10 Tagen mit 2 % Skonto, Reklamationen innerhalb von 30 Tagen",
        "Zahlbar innerhalb 10 Tagen mit 2 % Skonto|Sie haben ein Widerrufsrecht von 30 Tagen",
        "Zahlbar innerhalb 10 Tagen mit 2 % Skonto|R\u00fcckgabe binnen 30 Tagen nach Zahlung",
        "Payment within 10 days 2 % discount|Returns accepted within 30 days",
        "Zahlbar innerhalb 10 Tagen mit 2 % Skonto|Lieferung in 30 Tagen"})
    void aComplaintPeriodIsNoPaymentPeriod(String printed) {
        PageCheck check = value(due(10, printed.split("\\|")), PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.FOUND, check.status(), printed);
        assertEquals(PageCheck.Reason.PAYMENT_PERIOD, check.reason().orElseThrow(), printed);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Reklamationen innerhalb von 30 Tagen",
        "Widerrufsrecht: 30 Tage", "Lieferung innerhalb von 30 Tagen"})
    void aComplaintPeriodAloneSaysNothingOfTheDueDate(String printed) {
        PageCheckReport report = due(30, "Rechnung R-17", printed);
        PageCheck check = value(report, PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status(), printed);
        assertEquals(PageCheck.Reason.NO_PAYMENT_PERIOD, check.reason().orElseThrow(), printed);
    }

    /** What the page does not say about the due date is no difference. */
    @Test
    void aDueDateThePageDoesNotStateChangesNothing() {
        PageCheckReport report = run(List.of("Rechnung R-17 vom 01.12.2026",
                "Zahlbar nach Erhalt der Ware."), "/BT-1", "R-17", ISSUED, "2026-12-01", DUE,
                "2026-12-15");
        PageCheck check = value(report, PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status());
        assertEquals(PageCheck.Reason.NO_PAYMENT_PERIOD, check.reason().orElseThrow());
        assertEquals(PageCheckReport.Status.MATCH, report.status());
        assertEquals(List.of("INFO PAGE-NOT-COMPARED: the due date 2026-12-15 was not compared"
                + " with the pages: the pages state the terms of payment in other words than"
                + " this date or a number of days"),
                report.findings().stream().map(PageFinding::toString).toList());
    }

    @Test
    void aDueDateOnTheInvoiceDateIsNotCompared() {
        PageCheckReport report = run(List.of("Rechnung R-17 vom 01.12.2026", "sofort f\u00e4llig"),
                "/BT-1", "R-17", ISSUED, "2026-12-01", DUE, "2026-12-01");
        PageCheck check = value(report, PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status());
        assertEquals(PageCheck.Reason.INVOICE_DAY, check.reason().orElseThrow());
        assertEquals(0, check.count());
        assertEquals(PageCheckReport.Status.MATCH, report.status());
    }

    @Test
    void aDueDateWithoutAnInvoiceDateIsLookedForAsADate() {
        PageCheckReport report = run(List.of("Zahlbar innerhalb von 14 Tagen"), DUE,
                "2026-12-15");
        assertEquals(PageCheck.Reason.NO_PAYMENT_PERIOD,
                value(report, PageCheck.Kind.DUE_DATE).reason().orElseThrow());
        report = run(List.of("F\u00e4llig am 15.12.2026"), DUE, "2026-12-15");
        assertEquals(PageCheck.Status.FOUND, value(report, PageCheck.Kind.DUE_DATE).status());
    }

    /** Where a page could not be read, the due date is not compared, and weighs nothing. */
    @Test
    void aDueDateBesideAScanWeighsNothing() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17 01.12.2026").next()
                .picture(0, 0, 595, 842).save();
        PageCheckReport report = run(pdf, "/BT-1", "R-17", ISSUED, "2026-12-01", DUE,
                "2026-12-15");
        PageCheck check = value(report, PageCheck.Kind.DUE_DATE);
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status());
        assertEquals(PageCheck.Reason.NO_TEXT, check.reason().orElseThrow());
        assertEquals(PageCheckReport.Status.MATCH, report.status());
    }

    /** A period that stands only in text nobody sees says nothing. */
    @Test
    void aPeriodInTheTextNobodySeesDoesNotCount() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17")
                .draw("BT /F1 10 Tf 3 Tr 1 0 0 1 50 650 Tm "
                        + PageFiles.literal("Zahlbar innerhalb von 14 Tagen") + " Tj ET")
                .save();
        PageCheckReport report = run(pdf, "/BT-1", "R-17", ISSUED, "2026-12-01", DUE,
                "2026-12-15");
        assertEquals(PageCheck.Reason.NO_PAYMENT_PERIOD,
                value(report, PageCheck.Kind.DUE_DATE).reason().orElseThrow());
    }

    @Test
    void anEnglishPage() {
        PageCheckReport report = run(List.of("Invoice INV-7 of December 1, 2026",
                "Delivered on December 3, 2026", "Service period: November 2026",
                "Payment is due within 14 days."), "/BT-1", "INV-7", ISSUED, "2026-12-01", DUE,
                "2026-12-15", DELIVERY, "2026-12-03", START, "2026-11-01", END, "2026-11-30");
        assertEquals(List.of(PageCheck.Kind.INVOICE_NUMBER, PageCheck.Kind.INVOICE_DATE,
                PageCheck.Kind.DELIVERY_DATE, PageCheck.Kind.PERIOD_START,
                PageCheck.Kind.PERIOD_END, PageCheck.Kind.DUE_DATE),
                report.values().stream().map(PageCheck::kind).toList());
        assertEquals(List.of(), report.values().stream()
                .filter(check -> check.status() != PageCheck.Status.FOUND).toList());
        assertEquals(PageCheckReport.Status.MATCH, report.status());
    }

    // ---- the marked copy -----------------------------------------------------------------

    /** The copy draws a box around a date and a period that were found, as around the rest. */
    @Test
    void theMarkedCopyBoxesTheNewValues() throws IOException {
        byte[] pdf = PageFiles.page().text(50, 700, "Leistungszeitraum Dezember 2026")
                .text(50, 650, "Zahlbar innerhalb von 14 Tagen").save();
        PageCheckReport with = run(pdf, ISSUED, "2026-12-01", DUE, "2026-12-15", START,
                "2026-12-01", END, "2026-12-31");
        PageCheck due = value(with, PageCheck.Kind.DUE_DATE);
        assertEquals(1, due.occurrences().get(0).boxes().size());
        PageBox box = due.occurrences().get(0).boxes().get(0);
        assertTrue(box.bottom() < 652 && box.top() > 652, box::toString);
        assertEquals(1, value(with, PageCheck.Kind.PERIOD_START).occurrences().size());
        PageCheckReport without = run(pdf, ISSUED, "2026-12-01");
        assertFalse(Arrays.equals(copy(pdf, with), copy(pdf, without)));
    }

    private static byte[] copy(byte[] pdf, PageCheckReport report) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MarkedCopy.write(pdf, report, out);
        return out.toByteArray();
    }
}

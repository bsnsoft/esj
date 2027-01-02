package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import java.util.List;
import java.util.Random;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Every way to write a value that is accepted, and those that are another value. */
class PageSpellingsTest {

    private static final String GROSS = "/BG-22/BT-112";
    private static final String RATE = "/BG-23/0/BT-119";
    private static final String DATE = "/BT-2";
    private static final String NUMBER = "/BT-1";
    private static final String IBAN = "/BG-16/BG-17/0/BT-84";

    private static void found(String printed, String path, String value) {
        PageCheck check = PageFiles.check(printed, path, value);
        assertEquals(PageCheck.Status.FOUND, check.status(),
                () -> "\"" + printed + "\" is " + value);
        assertEquals(1, check.count(), printed);
        assertEquals(1, check.occurrences().get(0).page());
    }

    private static void missing(String printed, String path, String value) {
        assertEquals(PageCheck.Status.MISSING, PageFiles.check(printed, path, value).status(),
                () -> "\"" + printed + "\" is not " + value);
    }

    // ---- amounts -------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
        "1.190,00", "1,190.00", "1190,00", "1190.00", "1 190,00", "1\u00a0190,00", "1'190.00",
        "1\u2019190.00", "1'190,00", "1'190.\u2013", "1190,-", "1190,--", "1.190,\u2014",
        "1.190,-- EUR", "EUR 1.190,00", "EUR1.190,00", "\u20ac1.190,00", "1.190,00\u20ac",
        "1.190,00 \u20ac", "-1.190,00", "\u20131.190,00", "1.190,00-", "(1.190,00)",
        "Summe: 1.190,00", "Summe:1.190,00 inkl. MwSt.", "zu zahlen 1.190,00.",
        "2026 1.190,00", "19 % 1.190,00", "7 1.190,00",
        "1.190 \u20ac", "\u20ac 1.190", "\u20ac1190", "1,190 Euro", "1190 EUR", "EUR 1190",
        "EUR -1.190", "1 190 EUR", "Euro 1'190", "1190 euro"})
    void anAmountIsFound(String printed) {
        found(printed, GROSS, "1190.00");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "11.190,00", "1.190,001", "1.190,01", "119,00", "1.190,10", "1.190,00 %", "1190 %",
        "21.190,00", "1.1.190,00", "1.190,0", "1.190.00", "1,190,00", "1 190 000,00",
        "2 190,00", "1190 USD", "$ 1190", "\u00a31,190", "1190 Franken", "RE-1190", "1190XX",
        "1.19", "11 90,00", "1190/2026", "1.190,00,1", "01190,00", "01190", "19.11.1190"})
    void anotherNumberIsNotTheAmount(String printed) {
        missing(printed, GROSS, "1190.00");
    }

    /** It may be the amount, a quantity or a year, and the page does not say which. */
    @ParameterizedTest
    @ValueSource(strings = {"1.190", "1190", "1,190", "1 190", "1'190", "-1190", "DE 1190",
        "1190 Eurocent", "1190 St.", "Summe 1190"})
    void aWholeAmountWithoutACurrencyIsNotCompared(String printed) {
        PageCheck check = PageFiles.check(printed, GROSS, "1190.00");
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status(), printed);
        assertEquals(PageCheck.Reason.NO_CURRENCY, check.reason().orElseThrow(), printed);
        missing(printed, GROSS, "1190.50");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            1000.00    | 1.000,00
            1000.00    | 1,000.00
            1000.00    | 1000,00
            1000.00    | 1 000,00
            1000       | 1.000,00
            1000.0     | 1.000,00
            1000000.32 | 1,000,000.32
            1000000.32 | 1.000.000,32
            1000000.32 | 1 000 000,32
            1000000.32 | 1'000'000.32
            1000000.32 | 1000000,32
            100000.00  | 1,00,000.00
            1234567.89 | 12,34,567.89
            10000000   | 1,00,00,000 EUR
            -119.00    | 119,00
            119.00     | R-17 119,00
            119.00     | 30.12.26 119,00
            119.00     | 5,50 119,00
            0.50       | 0,50
            0.05       | 0.05 EUR
            119        | EUR 119,-
            """)
    void otherAmountsAreFound(String value, String printed) {
        found(printed, GROSS, value);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            1000.00    | 1,000.10
            1000.00    | 1.000,1
            1000000.32 | 1.000,000.32
            1000000.32 | 1,000.000,32
            1000000.32 | 1 000.000,32
            100000.00  | 1,00,00.00
            100000.00  | 100,00,0.00
            1000000.00 | 100,00,00.00
            100000.00  | 1,00.000,00
            119.00     | 1.119,00
            119.50     | 119 EUR
            119.50     | 119,5
            19.00      | 19,00 %
            19.00      | 19,00%
            19.00      | % 19,00
            """)
    void otherNumbersAreNotTheAmount(String value, String printed) {
        missing(printed, GROSS, value);
    }

    @Test
    void aColumnGapIsNoThousandsSeparator() {
        // The quantity one and the amount of 119 in two columns.
        byte[] pdf = PageFiles.page().text(50, 700, "1").text(90, 700, "119,00").save();
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(pdf, GROSS, "119.00").status());
        assertEquals(PageCheck.Status.MISSING, PageFiles.check(pdf, GROSS, "1119.00").status());
        // The same with a gap no wider than a space: eleven hundred and nineteen.
        pdf = PageFiles.page().text(50, 700, "1").text(58, 700, "119,00").save();
        assertEquals(PageCheck.Status.FOUND, PageFiles.check(pdf, GROSS, "1119.00").status());
        // Or the quantity one right before the amount, which nobody can tell.
        PageCheck behind = PageFiles.check(pdf, GROSS, "119.00");
        assertEquals(PageCheck.Status.NOT_COMPARED, behind.status());
        assertEquals(PageCheck.Reason.NUMBER_BEFORE, behind.reason().orElseThrow());
        assertEquals(PageCheck.Reason.NUMBER_BEFORE, PageFiles.check("Menge 1 336,90", GROSS,
                "336.90").reason().orElseThrow());
        missing("1 336,90", GROSS, "6.90");
        missing("1 336,90", GROSS, "36.90");
    }

    @Test
    void theCurrencyIsTheOneOfTheInvoice() {
        SemanticDocument francs = SemanticDocument.builder().put("/BT-5", "CHF")
                .put(GROSS, "1190.00").build();
        for (String printed : new String[] {"CHF 1'190", "Fr. 1190", "1190 Franken"}) {
            assertEquals(PageCheckReport.Status.MATCH, PageChecks.run(
                    PageFiles.page().text(50, 700, printed).save(), francs).status(), printed);
        }
        assertEquals(PageCheckReport.Status.MISMATCH, PageChecks.run(
                PageFiles.page().text(50, 700, "EUR 1190").save(), francs).status());
        SemanticDocument dinars = SemanticDocument.builder().put("/BT-5", "KWD")
                .put(GROSS, "1190.250").build();
        assertEquals(PageCheckReport.Status.MATCH, PageChecks.run(
                PageFiles.page().text(50, 700, "1,190.250").save(), dinars).status());
    }

    @Test
    void aZeroIsNotLookedFor() {
        PageCheckReport report = PageChecks.run(PageFiles.page().text(50, 700, "Text").save(),
                PageFiles.invoice(GROSS, "0.00", RATE, "0"));
        assertTrue(report.values().isEmpty());
        assertEquals(PageCheckReport.Status.NOT_COMPARED, report.status());
        assertEquals(PageCheck.Reason.NO_VALUES, report.reason().orElseThrow());
    }

    // ---- rates ---------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"19 %", "19%", "19,00 %", "19.0%", "MwSt. 19 % auf 100,00",
        "% 19", "19\u00a0%", "USt (19 %)"})
    void aRateIsFound(String printed) {
        found(printed, RATE, "19.00");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            19  | 119 %
            19  | 19,5 %
            19  | 7 %
            19  | 1.19 %
            5.5 | 55 %
            """)
    void anotherRateIsMissing(String value, String printed) {
        missing(printed, RATE, value);
    }

    @Test
    void aRateWithoutItsSignIsNotCompared() {
        // A column headed "USt %" with a bare 19 in it, or an item number.
        PageCheck check = PageFiles.check("Pos 19", RATE, "19");
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status());
        assertEquals(PageCheck.Reason.NO_PERCENT_SIGN, check.reason().orElseThrow());
        found("5,5 %", RATE, "5.5");
    }

    // ---- dates ---------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
        "19.11.2025", "19.11.25", "19. 11. 2025", "19/11/2025", "19-11-2025", "2025-11-19",
        "2025/11/19", "2025.11.19", "11/19/2025", "11/19/25", "25-11-19",
        "19. November 2025", "19.November 2025", "19 November 2025", "November 19, 2025",
        "Nov 19, 2025", "Nov. 19, 2025", "19. Nov. 2025", "19 Nov 2025", "19-Nov-2025",
        "19-Nov-25", "19/NOV/2025", "NOVEMBER 19 2025", "November 19th, 2025",
        "19th November 2025", "Mittwoch, 19.11.2025", "2025-11-19T10:00:00", "vom 19.11.2025.",
        "Datum:19.11.2025", "19 11 2025", "2025 11 19", "20251119", "Datum 20251119 Seite 1",
        "11 19 2025"})
    void aDateIsFound(String printed) {
        found(printed, DATE, "2025-11-19");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            2026-03-02 | 2. M\u00e4rz 2026
            2026-03-02 | 02. Mrz. 2026
            2026-03-02 | 02.03.2026
            2026-03-02 | 2.3.26
            2026-03-02 | March 2nd, 2026
            2026-01-05 | 5. J\u00e4nner 2026
            2026-05-01 | 1. Mai 2026
            2026-10-31 | 31. Okt. 2026
            2026-12-24 | 24. Dez 2026
            2026-12-24 | Dec 24, 2026
            2026-12-24 | 24 of December 2026
            2026-12-24 | 2026 December 24
            2026-12-24 | 2026-Dec-24
            """)
    void monthsAreKnownInGermanAndEnglish(String value, String printed) {
        found(printed, DATE, value);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "18.11.2025", "19.12.2025", "19.11.2024", "119.11.2025", "19.11.20251", "19.11.",
        "1.19.11.2025", "19.11.2025.1", "2025-11-191", "19. Oktober 2025", "Dec 19, 2025",
        "19-11/2025", "19112025", "11.2025", "12025-11-19", "2025 Oktober 19",
        "20251118", "A20251119", "20251119-1", "202511191", "1 19 11 2025", "19 11 2025 7",
        "19 11 2025-3", "19 11 25", "9 11 2025",
        "19 Miete November 2025", "19 de octubre", "2025 novembre", "19 November und Dezember 2025"})
    void anotherDateIsNotTheDate(String printed) {
        missing(printed, DATE, "2025-11-19");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            2025-11-19 | 19 novembre 2025
            2025-11-19 | Paris, le 19 novembre 2025
            2016-04-04 | 4 de abril de 2016
            2016-04-04 | 2016. \u00e1prilis 4.
            2016-04-04 | 4. dubna 2016
            2016-04-04 | 4 \u0430\u043f\u0440\u0435\u043b\u044f 2016
            2016-04-01 | 1er avril 2016
            2016-04-04 | 2016 m. baland\u017eio 4 d.
            """)
    void aMonthInAnotherLanguageIsNotCompared(String value, String printed) {
        PageFiles page = PageFiles.page();
        COSDictionary font = PageFiles.helvetica();
        StringBuilder map = new StringBuilder("begincmap 1 beginbfchar ");
        for (int i = 0; i < printed.length(); i++) {
            map.append(String.format("<%02X> <%04X> ", i + 1, (int) printed.charAt(i)));
        }
        font.setItem(COSName.TO_UNICODE, page.stream(map + "endbfchar"));
        StringBuilder codes = new StringBuilder("<");
        for (int i = 0; i < printed.length(); i++) {
            codes.append(String.format("%02X", i + 1));
        }
        PageCheck check = PageFiles.check(page.font("F2", font).draw(
                "BT /F2 10 Tf 50 700 Td " + codes + "> Tj ET").save(), DATE, value);
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status(), printed);
        assertEquals(PageCheck.Reason.UNKNOWN_MONTH, check.reason().orElseThrow());
    }

    // ---- the invoice number --------------------------------------------------------------

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            RE-2026-0815 | RE-2026-0815
            RE-2026-0815 | Rechnung RE-2026-0815 vom
            RE-2026-0815 | RE\u20132026\u20130815
            RE-2026-0815 | RE - 2026 - 0815
            RE 2026 0815 | RE20260815
            RE20260815   | RE 2026 0815
            2026/17      | Nr. 2026/17
            2026/17      | Nr.:2026/17,
            471102       | #471102
            471102       | Rechnungs-Nr.471102
            471102       | 471102/04.04.2016
            471102       | 471102/4.4.16
            471102       | 471102/2016-04-04 Seite 1
            RE-2026-0815 | re-2026-0815
            re-2026-0815 | RECHNUNG RE-2026-0815
            471102xx     | 471102XX
            2026-17      | A-2026-17
            0815         | RE-0815
            0815         | 0815.A
            """)
    void aNumberIsFound(String value, String printed) {
        found(printed, NUMBER, value);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            RE-2026-0815 | RE-2026-0816
            RE-2026-0815 | RE20260815
            RE-2026-0815 | RE-2026-08151
            RE-2026-0815 | XRE-2026-0815
            2026-17      | 2026-17-2
            0815         | 20260815
            0815         | 0815a
            0815         | 0815/2
            0815         | 12.0815
            0815         | 0815/04.2016
            0815         | 0815/04.04.20161
            0815         | 0815/4/4/16
            RE20260815   | RE-2026-0815
            """)
    void anotherNumberIsNotTheNumber(String value, String printed) {
        missing(printed, NUMBER, value);
    }

    // ---- account numbers -----------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
        "DE75512108001245126199", "DE75 5121 0800 1245 1261 99", "IBAN:DE75512108001245126199",
        "IBANDE75512108001245126199", "IBAN DE75 5121 0800 1245 1261 99 BIC SOLADEST",
        "de75 5121 0800 1245 1261 99", "DE75 512108001245126199",
        "IBAN:DE75512108001245126199BIC:SOLADEST", "D E 7 5 5121080012451261 9 9",
        "DE75-5121-0800-1245-1261-99", "DE75.5121.0800.1245.1261.99",
        "DE75/5121/0800/1245/1261/99", "DE75_5121_0800_1245_1261_99",
        "DE75\u00b75121\u00b70800\u00b71245\u00b71261\u00b799", "DE75 - 5121 0800 1245 1261 99",
        "KontoDE75512108001245126199", "DE75512108001245126199SOLADEST"})
    void anAccountIsFound(String printed) {
        found(printed, IBAN, "DE75512108001245126199");
    }

    @Test
    void theInvoiceMayWriteItsAccountInBlocks() {
        found("DE75512108001245126199", IBAN, "DE75 5121 0800 1245 1261 99");
    }

    @ParameterizedTest
    @ValueSource(strings = {"DE75 5121 0800 1245 1261 98", "DE75 5121 0800 1245 1261",
        "DE755121080012451261991", "75 5121 0800 1245 1261 99", "DE75--5121 0800 1245 1261 99",
        "DE75 51-21 0800 1245 1261 99", "DE75+5121 0800 1245 1261 99"})
    void anotherAccountIsNotTheAccount(String printed) {
        missing(printed, IBAN, "DE75512108001245126199");
    }

    private static final String OWN = "DE75512108001245126199";

    /** The other accounts a page names beside that of the invoice, which is not on it. */
    private static List<String> others(PageFiles page) {
        return PageFiles.check(page.save(), IBAN, OWN).otherIbans();
    }

    /** An account nobody expects is reported in every way a page writes one. */
    @ParameterizedTest
    @ValueSource(strings = {
        "DE89370400440532013000", "IBAN DE89 3704 0044 0532 0130 00", "de89 3704 0044 0532 0130 00",
        "DE89-3704-0044-0532-0130-00", "DE89.3704.0044.0532.0130.00",
        "DE89/3704/0044/0532/0130/00", "DE89_3704_0044_0532_0130_00",
        "DE89\u00b73704\u00b70044\u00b70532\u00b70130\u00b700", "DE 89 3704 0044 0532 0130 00",
        "DE 89370400440532013000", "DE89 37040044 0532013000", "DE89 370400440532013000",
        "KontoDE89 3704 0044 0532 0130 00", "IBANDE89370400440532013000",
        "DE89 3704 0044 0532 0130 00BIC", "DE89370400440532013000COBADEFFXXX",
        "D E 8 9 3 7 0 4 0 0 4 4 0 5 3 2 0 1 3 0 0 0", "(DE89370400440532013000)"})
    void anotherAccountIsReported(String printed) {
        assertEquals(List.of("DE89370400440532013000"),
                others(PageFiles.page().text(50, 700, printed)), printed);
    }

    /** One example of every kind of number: with letters, with an odd length, the shortest. */
    @ParameterizedTest
    @ValueSource(strings = {
        "AT61 1904 3002 3457 3201", "BE68 5390 0754 7034", "BE68539007547034",
        "CH93 0076 2011 6238 5295 7", "CH9300762011623852957BIC", "GB29 NWBK 6016 1331 9268 19",
        "GB29 NWBK 601613 31926819", "FR14 2004 1010 0505 0001 3M02 606",
        "FR14 20041 01005 0500013M026 06", "NL91ABNA0417164300", "NL91 ABNA 0417 1643 00",
        "NO93 8601 1117 947", "NO9386011117947", "IT60 X054 2811 1010 0000 0123 456",
        "IT60 X 05428 11101 000000123456", "ES91 2100 0418 45 0200051332",
        "LU28 0019 4006 4475 0000", "MT84 MALT 0110 0001 2345 MTLC AST0 01S",
        "SA03 8000 0000 6080 1016 7519", "PL61 1090 1014 0000 0712 1981 2874"})
    void theAccountsOfOtherCountriesAreReported(String printed) {
        assertEquals(List.of(printed.replace(" ", "").replace("BIC", "")),
                others(PageFiles.page().text(50, 700, printed)), printed);
    }

    /** A line or a cell may end where a block does, and nowhere else. */
    @Test
    void anotherAccountIsReportedOverTwoLines() {
        String[] blocks = "DE89 3704 0044 0532 0130 00".split(" ");
        for (int broken = 1; broken < blocks.length; broken++) {
            assertEquals(1, others(PageFiles.page()
                    .text(50, 700, String.join(" ", List.of(blocks).subList(0, broken)))
                    .text(50, 688, String.join(" ", List.of(blocks).subList(broken, 6)))).size(),
                    "after block " + broken);
        }
        assertEquals(1, others(PageFiles.page().text(50, 700, "DE").text(90, 700,
                "89 3704 0044 0532 0130 00")).size());
        PageFiles cells = PageFiles.page();
        for (int i = 0; i < blocks.length; i++) {
            cells.text(50 + 80 * i, 700, blocks[i]);
        }
        assertEquals(1, others(cells).size());
        assertEquals(1, others(PageFiles.page().text(50, 700, "IBAN DE8937040044")
                .text(50, 688, "0532013000")).size());
        for (String[] rows : new String[][] {{"DE89 37", "04 0044 0532 0130 00"},
            {"DE893704004", "40532013000"}, {"BE6853900754", "7034"}}) {
            assertEquals(List.of(), others(PageFiles.page().text(50, 700, rows[0])
                    .text(50, 688, rows[1])), String.join(" | ", rows));
        }
    }

    /** Letters that are set apart one and all end where the account begins. */
    @Test
    void theSpacingOfAWordBeforeAnAccountIsNoPartOfIt() {
        for (String before : new String[] {"40 Tc (o) Tj", "10 Tc (o) Tj", "40 Tc (:) Tj",
            "(Konto Nr) Tj 40 Tc (1) Tj"}) {
            assertEquals(1, others(PageFiles.page().draw("BT /F1 10 Tf 50 700 Td " + before
                    + " 0 Tc (DE89 3704 0044 0532 0130 00) Tj ET")).size(), before);
        }
        assertEquals(List.of(), others(PageFiles.page().text(50, 700,
                "1DE89 3704 0044 0532 0130 00")));
    }

    /** A digit more, a letter where the country has none, a country that has no accounts. */
    @ParameterizedTest
    @ValueSource(strings = {"DE893704004405320130001", "1DE89370400440532013000",
        "A1DE89370400440532013000", "DE89 3704 0044 0532 0130 01", "US64SVBKUS6S3300958879",
        "XX89370400440532013000", "GB82 1234 1234 5698 7654 32", "De89370400440532013000bic",
        "DE98ZZZ09999999999", "No 4012345678901", "NO 9386011117947", "no 9386011117947",
        "BE 68539007547034"})
    void whatIsNoAccountIsNotReported(String printed) {
        assertEquals(List.of(), others(PageFiles.page().text(50, 700, printed)), printed);
    }

    /**
     * One in ninety-seven numbers of the right length has check digits that are right, so
     * what guards an honest page is how an account looks: a VAT number and what stands behind
     * it, a digest, a serial number, a telephone number.
     */
    @ParameterizedTest
    @ValueSource(strings = {"vat", "hex", "code", "phone", "article"})
    void nothingElseIsTakenForAnAccount(String kind) {
        Random random = new Random(20261231);
        int written = 0;
        while (written < 20_000) {
            PageFiles file = PageFiles.page();
            for (int page = 0; page < 40; page++) {
                for (int line = 0; line < 100; line++, written++) {
                    double y = 830 - 8 * line;
                    String first = something(kind, random);
                    String second = kind.equals("vat") ? "" + digits(random,
                            1 + random.nextInt(26)) : something(kind, random);
                    // Behind a space, in the next cell, or at the beginning of the next line.
                    switch (random.nextInt(3)) {
                        case 0 -> file.draw(PageFiles.line(20, y, 4, first + " " + second));
                        case 1 -> file.draw(PageFiles.line(20, y, 4, first))
                                .draw(PageFiles.line(300, y, 4, second));
                        default -> file.draw(PageFiles.line(20, y, 4, first))
                                .draw(PageFiles.line(20, y - 4, 4, second));
                    }
                }
                file.next();
            }
            assertEquals(List.of(), others(file));
        }
    }

    private static String something(String kind, Random random) {
        String hex = random.nextBoolean() ? "0123456789abcdef" : "0123456789ABCDEF";
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        return switch (kind) {
            case "vat" -> switch (random.nextInt(14)) {
                case 0 -> "BE0" + digits(random, 9);
                case 1 -> "FR" + digits(random, 2) + " " + digits(random, 9);
                case 2 -> "FR" + digits(random, 11);
                case 3 -> "SE" + digits(random, 10) + "01";
                case 4 -> "SK" + digits(random, 10);
                case 5 -> "DK" + digits(random, 8);
                case 6 -> "FI" + digits(random, 8);
                case 7 -> "NO" + digits(random, 9);
                case 8 -> "HR" + digits(random, 11);
                case 9 -> "LU" + digits(random, 8);
                case 10 -> "PL " + digits(random, 10);
                case 11 -> "LT" + digits(random, 12);
                default -> "DE" + digits(random, 9);
            };
            case "hex" -> switch (random.nextInt(3)) {
                case 0 -> text(random, hex, 64);
                case 1 -> text(random, hex, 32);
                default -> text(random, hex, 8) + "-" + text(random, hex, 4) + "-"
                        + text(random, hex, 4) + "-" + text(random, hex, 4) + "-"
                        + text(random, hex, 12);
            };
            case "code" -> {
                String code = text(random, letters, 8 + random.nextInt(26));
                yield random.nextBoolean() ? code
                        : code.replaceAll("(.{4})(?=.)", random.nextBoolean() ? "$1-" : "$1 ");
            }
            case "phone" -> "+" + digits(random, 2) + " " + digits(random, 3) + " "
                    + digits(random, 4) + "-" + digits(random, 1 + random.nextInt(4));
            default -> List.of("No", "no", "NO", "de", "DE", "be", "BE", "at", "is", "it", "es")
                    .get(random.nextInt(11)) + " " + digits(random, 8 + random.nextInt(7));
        };
    }

    private static String digits(Random random, int count) {
        return text(random, "0123456789", count);
    }

    private static String text(Random random, String of, int length) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++) {
            text.append(of.charAt(random.nextInt(of.length())));
        }
        return text.toString();
    }

    /** Thirteen digits of an account are the same digits as a number, an amount or a rate. */
    @Test
    void theDigitsOfAnAccountAreNothingElse() {
        String account = "IBAN DE79 0000 0000 1234 5678 90";
        for (String printed : new String[] {account, account + " BIC", "de79 0000000012345678 90"}) {
            missing(printed, NUMBER, "1234567890");
            missing(printed, NUMBER, "5678");
            missing(printed, GROSS, "1234");
            missing(printed, RATE, "90");
        }
        // Digits that are no account number are, and so is what stands behind the account.
        found("DE78 0000 0000 1234 5678 90", NUMBER, "1234567890");
        found(account + " 1234567890", NUMBER, "1234567890");
        found(account + " 119,00", GROSS, "119.00");
        assertEquals(PageCheck.Reason.INVISIBLE, PageFiles.check(PageFiles.page()
                .text(50, 700, account).draw("BT 3 Tr /F1 10 Tf 50 600 Td (1234567890) Tj ET")
                .save(), NUMBER, "1234567890").reason().orElseThrow());
    }

    @Test
    void whatIsNoIbanIsNotCompared() {
        PageCheck check = PageFiles.check("Konto 1234567", IBAN, "1234567");
        assertEquals(PageCheck.Status.NOT_COMPARED, check.status());
        assertEquals(PageCheck.Reason.NOT_AN_IBAN, check.reason().orElseThrow());
    }

    // ---- characters ----------------------------------------------------------------------

    @Test
    void digitsAndSpacesOfOtherScriptsFallTogether() {
        assertFolded("1190,00", "\uff11\uff11\uff19\uff10\uff0c\uff10\uff10");
        assertFolded("1190", "\u0661\u0661\u0669\u0660");
        assertFolded("1 190", "1\u202f190");
        assertFolded("1 190", "1\u2009190");
        assertFolded("office", "o\ufb03ce");
        assertFolded("a-b-c-d", "a\u2010b\u2011c\u2212d");
        assertFolded("ab", "a\u200bb");
        assertFolded("1'190", "1\u2019190");
        // The mark of a footnote is no digit of the amount before it.
        assertFolded("119,00\u00b9", "119,00\u00b9");
    }

    /** Eight characters are more than any ligature. What is longer is not cut but unknown. */
    @Test
    void aGlyphSaysNoMoreThanALigature() {
        assertFolded("abcdefgh", "abcdefgh");
        assertSame(GlyphText.NONE, GlyphText.of("abcdefghi", true));
        // One character that folds to eighteen.
        assertSame(GlyphText.NONE, GlyphText.of("\ufdfa", true));
        assertSame(GlyphText.NONE, GlyphText.of("\ufdfa".repeat(64), true));
    }

    private static void assertFolded(String expected, String text) {
        int[] folded = GlyphText.of(text, true).folded();
        assertEquals(expected, new String(folded, 0, folded.length));
    }
}

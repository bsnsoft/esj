package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.check.internal.Deadline;
import de.bsnsoft.esj.json.EsjReader;
import de.bsnsoft.esj.json.EsjWriter;
import de.bsnsoft.esj.pdf.PageBox;
import de.bsnsoft.esj.pdf.PageCheck;
import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.pdf.PageChecks;
import de.bsnsoft.esj.pdf.PageOccurrence;
import de.bsnsoft.esj.pdf.PdfContainer;
import de.bsnsoft.esj.pdf.PdfLimits;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The esj checks on the command line: a hybrid invoice whose page and whose data are of two
 * invoices, over every command that says so, and the promise that goes with it — the
 * verdict, the container and the exit code are the ones they were.
 *
 * <p>The case is the one the check was built for. The page asks for 119.00 to one account,
 * the XML for 1190.00 to another: each half is a sound invoice, and a person approves the
 * one while a program books the other.
 */
class PageCheckCommandsTest {

    private static final String EXAMPLE = "examples/standard-invoice.esj.json";
    private static final String TEMPLATES = "examples/templates/";

    /** The account of the example, and another one. */
    private static final String SHOWN = "DE89 3704 0044 0532 0130 00";
    private static final String BOOKED = "DE12 5001 0517 0648 4898 90";

    @TempDir
    static Path directory;

    /** The page of the small invoice, without an attachment. */
    private static String page;
    /** The large invoice, as ESJ. */
    private static String large;
    /** The page with its own data in it. */
    private static String same;
    /** The page with the data of the large invoice in it. */
    private static String differs;

    @BeforeAll
    static void twoInvoicesAndOnePage() {
        String small = invoice("small.esj.json", "10", "100", "19", "119", SHOWN);
        large = invoice("large.esj.json", "100", "1000", "190", "1190", BOOKED);
        page = path("page.pdf");
        same = path("same.pdf");
        differs = path("differs.pdf");
        String template = Fixtures.directory(directory.resolve("templates"), TEMPLATES)
                .resolve("letter.json").toString();
        done(Cli.run("render", small, "--template", template, "--lang", "de", "--out", page));
        done(Cli.run("embed", page, small, "--out", same));
        done(Cli.run("embed", page, large, "--out", differs, "--no-page-check"));
    }

    private static String invoice(String name, String price, String net, String vat,
                                  String gross, String iban) {
        SemanticDocument example = EsjReader.strict().read(Fixtures.bytes(EXAMPLE));
        Map<String, String> changed = new HashMap<>();
        for (String path : List.of("/BG-22/BT-106", "/BG-22/BT-109", "/BG-23/0/BT-116",
                "/BG-25/0/BT-131")) {
            changed.put(path, net);
        }
        changed.put("/BG-25/0/BG-29/BT-146", price);
        changed.put("/BG-22/BT-110", vat);
        changed.put("/BG-23/0/BT-117", vat);
        changed.put("/BG-22/BT-112", gross);
        changed.put("/BG-22/BT-115", gross);
        changed.put("/BG-16/BG-17/0/BT-84", iban.replace(" ", ""));
        SemanticDocument.Builder document = SemanticDocument.builder();
        example.values().forEach((path, value) -> {
            String at = path.toString();
            if (changed.containsKey(at)) {
                document.put(path, changed.get(at));
            } else if (!at.startsWith("/BG-25/") || at.startsWith("/BG-25/0/")) {
                document.put(path, value);
            }
        });
        return Fixtures.write(directory, name, EsjWriter.canonical().toBytes(document.build()));
    }

    private static String path(String name) {
        return directory.resolve(name).toString();
    }

    private static void done(Cli.Run run) {
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
    }

    private static byte[] bytes(String file) {
        try {
            return Files.readAllBytes(Path.of(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Returns the member {@code checks} of a JSON report, without the white space. */
    private static String checks(String json) {
        String compact = json.replaceAll("\\s+(?=([^\"]*\"[^\"]*\")*[^\"]*$)", "");
        int from = compact.indexOf("\"checks\":");
        assertTrue(from >= 0, json);
        return compact.substring(from + "\"checks\":".length());
    }

    // ---- esj validate ----------------------------------------------------------------

    @Test
    void aPageOfTheSameInvoiceIsAListOfPages() {
        Cli.Run run = Cli.run("validate", same);
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(run.text().contains("""

                esj checks
                  IBAN                       DE89 3704 0044 0532 0130 00: page 1
                  invoice number             RE-2026-0042: page 1
                  invoice date               2026-02-03: page 1
                  delivery date              2026-01-30: page 1
                  due date                   2026-03-05: page 1
                  total without VAT          100.00: page 1
                  total with VAT             119.00: page 1
                  amount due                 119.00: page 1
                  VAT total                  19.00: page 1
                  VAT rate                   19 %: page 1

                Detected syntax:"""), run.text());
        assertFalse(run.text().contains("PAGE-"), run.text());
        assertTrue(run.text().endsWith("Invoice:          VALID\n"), run.text());
        assertEquals("", run.err());
    }

    @Test
    void aPageOfAnotherInvoiceIsAWarningAndTheVerdictStays() {
        Cli.Run run = Cli.run("validate", differs);
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        String text = run.text();
        assertTrue(text.contains("""
                esj checks
                  IBAN                       DE12 5001 0517 0648 4898 90: not in the PDF
                    PAGE-IBAN-OTHER [warning] the IBAN of the invoice, DE12 5001 0517 0648 \
                4898 90, is not in the text of the pages; the pages name another account, \
                DE89 3704 0044 0532 0130 00
                  invoice number             RE-2026-0042: page 1
                """), text);
        assertTrue(text.contains("""
                  total with VAT             1190.00: not in the PDF
                    PAGE-VALUE-MISSING [warning] the total with VAT 1190.00 is not in the \
                text of the pages
                """), text);
        assertTrue(text.contains("\nVALID\n"), text);
        assertTrue(text.endsWith("""
                Container:        OK
                Invoice:          VALID
                Pages:            MISMATCH (not in the PDF: IBAN, total without VAT, total \
                with VAT, amount due, VAT total)
                """), text);
    }

    @Test
    void theJsonReportCarriesTheBoxesAndTheVerdictItHad() {
        String checks = checks(Cli.run("validate", differs, "--output", "json").text());
        assertTrue(checks.startsWith("{\"status\":\"mismatch\",\"reason\":null,"
                + "\"detail\":null,\"pages\":1,\"pagesRead\":1,\"values\":[{\"kind\":\"iban\","
                + "\"path\":\"/BG-16/BG-17/0/BT-84\",\"value\":\"DE12500105170648489890\","
                + "\"status\":\"missing\",\"reason\":null,\"count\":0,\"occurrences\":[],"
                + "\"otherIbans\":[\"DE89370400440532013000\"],\"onPage\":[],\"days\":null,"
                + "\"pageDays\":null}"), checks);
        assertTrue(checks.contains("{\"kind\":\"invoice-number\",\"path\":\"/BT-1\","
                + "\"value\":\"RE-2026-0042\",\"status\":\"found\",\"reason\":null,\"count\":4,"
                + "\"occurrences\":[{\"page\":1,\"text\":\"RE-2026-0042\",\"boxes\":[{\"left\":"),
                checks);
        assertTrue(checks.contains("\"verdict\":\"VALID\""), checks);
    }

    @Test
    void whereThereIsNoPageThereIsNoCheck() {
        Cli.Run text = Cli.run("validate", large);
        assertFalse(text.text().contains("esj checks"), text.text());
        String json = Cli.run("validate", large, "--output", "json").text();
        assertTrue(checks(json).startsWith("null,"), json);
    }

    /** Four amounts that are not in the PDF are one point, which names them all. */
    @Test
    void amountsNotInThePdfAreOnePoint() {
        String json = Cli.run("validate", differs, "--output", "json").text();
        String compact = json.replaceAll("\\s+(?=([^\"]*\"[^\"]*\")*[^\"]*$)", "");
        assertEquals(2, compact.split("\"topic\":").length - 1 - remarks(compact), json);
        assertTrue(compact.contains("\"paths\":[\"/BG-22/BT-109\",\"/BG-22/BT-112\","
                + "\"/BG-22/BT-115\",\"/BG-22/BT-110\"]"), json);
        assertTrue(json.contains("Daten: netto 1.000,00\u00a0EUR, brutto 1.190,00\u00a0EUR, zu"
                + " zahlen 1.190,00\u00a0EUR, Umsatzsteuer 190,00\u00a0EUR."), json);
    }

    private static int remarks(String compact) {
        int from = compact.indexOf("\"remarks\":");
        int to = compact.indexOf("\"details\":", from);
        return compact.substring(from, to).split("\"topic\":").length - 1;
    }

    @Test
    void theCheckCanBeLeftOutAndNothingElseChanges() {
        Cli.Run with = Cli.run("validate", differs);
        Cli.Run without = Cli.run("validate", differs, "--no-page-check");
        assertEquals(with.exitCode(), without.exitCode());
        String text = with.text();
        int from = text.indexOf("esj checks\n");
        String block = text.substring(from, text.indexOf("Detected syntax:"));
        // The answer for the person who received the invoice counts the values the pages
        // lack, so it is the one line besides the block that the check changes.
        assertTrue(text.contains("Answer:                    Check 2 points\n"), text);
        assertTrue(without.text().contains("Answer:                    Valid e-invoice\n"),
                without.text());
        // The answer and its points stand before "Input:"; the rest is the same.
        String rest = text.replace(block, "").replaceAll("Pages: .*\n", "");
        assertEquals(rest.substring(rest.indexOf("Input:")),
                without.text().substring(without.text().indexOf("Input:")));
        String json = Cli.run("validate", differs, "--no-page-check", "--output", "json").text();
        assertTrue(checks(json).startsWith("null,"), json);
    }

    /** A file the check cannot read keeps its verdict and says that nothing was compared. */
    @Test
    void aPageThatCannotBeReadIsNoStatementAboutTheInvoice() {
        byte[] broken = replace(bytes(same), "/MediaBox", "/NoOfBox");
        String file = Fixtures.write(directory, "broken.pdf", broken);
        Cli.Run run = Cli.run("validate", file);
        assertEquals(Cli.run("validate", file, "--no-page-check").exitCode(), run.exitCode());
        assertTrue(run.text().contains("esj checks\n"), run.text());
    }

    // ---- whatever the invoice states --------------------------------------------------

    static IntStream oddInvoices() {
        return IntStream.range(0, OddInvoices.count());
    }

    private static String verdict(String json) {
        return json.lines().filter(line -> line.startsWith("  \"verdict\"")).findFirst()
                .orElseThrow(() -> new AssertionError(json));
    }

    /**
     * What the checks found is written in every form a run has, and none of them fails on it:
     * the exit code and the verdict are those of a run without the checks, and every file that
     * was asked for is there.
     */
    @ParameterizedTest
    @MethodSource("oddInvoices")
    void whateverTheInvoiceStatesTheVerdictStays(int number) throws IOException {
        Path out = Files.createDirectories(directory.resolve("odd-" + number));
        String file = Fixtures.write(out, "odd.pdf", OddInvoices.of(number));
        Cli.Run without = Cli.run("validate", file, "--output", "json", "--no-page-check");
        Path html = out.resolve("report.html");
        Path marked = out.resolve("marked.pdf");
        Cli.Run json = Cli.run("validate", file, "--output", "json", "--report",
                html.toString(), "--marked", marked.toString());
        assertEquals(without.exitCode(), json.exitCode(), json.err());
        assertEquals(verdict(without.text()), verdict(json.text()));
        assertTrue(checks(json.text()).startsWith("{\"status\":"), json.text());
        assertTrue(Files.size(html) > 0 && Files.size(marked) > 0, json.err());

        Path pdf = out.resolve("report.pdf");
        Cli.Run text = Cli.run("validate", file, "--report", pdf.toString(), "--report-lang",
                "en");
        assertEquals(without.exitCode(), text.exitCode(), text.err());
        assertTrue(text.text().contains("\nesj checks\n"), text.text());
        assertTrue(Files.size(pdf) > 0, text.err());

        Path view = out.resolve("view");
        Cli.Run shown = Cli.run("view", file, "--report", "--out", view.toString());
        assertEquals(without.exitCode(), shown.exitCode(), shown.err());
        String index = Files.readString(view.resolve("index.html"));
        assertTrue(index.contains("<h2>Found in the PDF</h2>")
                || index.contains("<h2>Im PDF gefunden</h2>"), index);
        assertTrue(Files.exists(view.resolve("odd.marked.pdf")), shown.err());

        String again = out.resolve("again.pdf").toString();
        Cli.Run quiet = Cli.run("embed", page, file, "--out", again, "--no-page-check");
        assertEquals(quiet.exitCode(), Cli.run("embed", page, file, "--out", again, "--output",
                "json").exitCode());
        for (Cli.Run run : List.of(json, text, shown, quiet)) {
            assertFalse(run.err().contains("internal error"), run.err());
        }
    }

    /**
     * The same for an error nobody has thought of: what cannot be written is taken back
     * before a line of the run is out, and a file is drawn without it.
     */
    @Test
    void aReportThatCannotBeWrittenIsTakenBack() {
        SemanticDocument invoice = EsjReader.strict().read(bytes(path("small.esj.json")));
        PageCheckReport sound = PageChecks.run(bytes(same), invoice);
        assertSame(sound, PageCheckStep.writable(sound, invoice));
        PageCheck found = sound.values().get(0);
        PageCheck defect = new PageCheck(found.kind(), found.path(), found.value(),
                found.status(), found.reason(), 1, List.of(new PageOccurrence(1, List.of(
                        new PageBox(Double.NaN, 0, 1, 1)), "x")), List.of());
        PageCheckReport taken = PageCheckStep.writable(new PageCheckReport(sound.status(),
                sound.reason(), sound.detail(), 1, 1, List.of(defect), List.of()), invoice);
        assertEquals(PageCheckReport.Status.NOT_COMPARED, taken.status());
        assertEquals(PageCheck.Reason.FAILED, taken.reason().orElseThrow());

        List<Optional<PageCheckReport>> drawn = new ArrayList<>();
        assertEquals("page", PageCheckStep.written(Optional.of(sound), checks -> {
            drawn.add(checks);
            if (drawn.size() == 1) {
                throw new IllegalStateException("a defect of the checks");
            }
            return "page";
        }));
        assertEquals(PageCheck.Reason.FAILED, drawn.get(1).orElseThrow().reason().orElseThrow());
        // What is no defect of the checks stays what it is.
        assertThrows(IllegalStateException.class, () -> PageCheckStep.written(Optional.empty(),
                checks -> {
                    throw new IllegalStateException("another defect");
                }));
        assertThrows(CliException.class, () -> PageCheckStep.written(Optional.of(sound),
                checks -> {
                    throw CliException.limit("a bound of the run");
                }));
    }

    /** The clock of the step strikes, and what was compared by then is handed over. */
    @Test
    void aCheckThatIsInterruptedSaysWhatItHad() {
        SemanticDocument invoice = EsjReader.strict().read(bytes(path("small.esj.json")));
        PageCheckReport sound = PageChecks.run(bytes(same), invoice);
        PageCheckReport partial = PageCheckStep.within("same.pdf", Duration.ofSeconds(3), () -> {
            try {
                Thread.sleep(60_000);
            } catch (InterruptedException e) {
                // As the check does, which looks at the interrupt and comes to an end.
                return sound;
            }
            throw new IllegalStateException("nobody interrupted it");
        });
        assertSame(sound, partial);
        PageCheckReport stuck = PageCheckStep.within("same.pdf", Duration.ofMillis(400), () -> {
            long end = System.nanoTime() + Duration.ofSeconds(3).toNanos();
            while (System.nanoTime() < end) {
                Thread.onSpinWait();
            }
            return sound;
        });
        assertEquals(PageCheck.Reason.BOUND, stuck.reason().orElseThrow());
        assertEquals("the time of this check had gone by", stuck.detail().orElseThrow());
    }

    /** An account in a picture is no match, and the last lines of every form say so. */
    @Test
    void anAccountThatWasNotComparedIsSaidCalmly() throws IOException {
        SemanticDocument.Builder other = SemanticDocument.builder();
        EsjReader.strict().read(bytes(path("small.esj.json"))).values().forEach((at, value) -> {
            if (at.toString().equals("/BG-16/BG-17/0/BT-84")) {
                other.put(at, "1234567890");
            } else {
                other.put(at, value);
            }
        });
        String domestic = Fixtures.write(directory, "domestic.esj.json",
                EsjWriter.canonical().toBytes(other.build()));
        String file = path("domestic.pdf");
        Cli.Run embed = Cli.run("embed", page, domestic, "--out", file);
        done(embed);
        assertTrue(embed.err().contains("info: " + page + ": PAGE-NOT-COMPARED: the IBAN of the"
                + " invoice, 1234567890, was not compared with the pages: it is no IBAN; the pages name "
                + SHOWN),
                embed.err());
        String html = path("domestic.html");
        Cli.Run run = Cli.run("validate", file, "--report", html, "--report-lang", "de");
        done(run);
        assertTrue(run.text().contains("""
                  IBAN                       1234567890: not compared
                    PAGE-NOT-COMPARED [info] the IBAN of the invoice, 1234567890, was not \
                compared with the pages: it is no IBAN; the pages name DE89 3704 0044 0532 0130 00
                """), run.text());
        assertTrue(run.text().endsWith("Pages:            NOT COMPARED (IBAN: it is no IBAN)\n"),
                run.text());
        String report = new String(bytes(html), StandardCharsets.UTF_8);
        assertTrue(report.contains("<span>Nicht mit dem PDF verglichen:</span> IBAN (die"
                + " Kontonummer ist keine IBAN)"), report);
        Path out = directory.resolve("domestic");
        done(Cli.run("view", file, "--out", out.toString(), "--lang", "de"));
        String shown = Files.readString(out.resolve("index.html"));
        assertTrue(shown.contains("<li>Nicht mit dem PDF verglichen: IBAN (die"
                + " Kontonummer ist keine IBAN).</li>"), shown);
        assertFalse(shown.contains("class=\"mismatch\""), shown);
    }

    /** The page asks for 1 119.00, or for 119.00 behind the number one; nobody can tell. */
    @Test
    void anAmountToPayThatWasNotComparedIsSaidAsWell() throws IOException {
        String file = path("behind.pdf");
        try (PDDocument document = Loader.loadPDF(bytes(same))) {
            while (document.getNumberOfPages() > 1) {
                document.removePage(1);
            }
            try (PDPageContentStream content = new PDPageContentStream(document,
                    document.getPage(0))) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                content.newLineAtOffset(50, 700);
                content.showText("RE-2026-0042 03.02.2026 " + SHOWN);
                content.newLineAtOffset(0, -30);
                content.showText("Lieferdatum 30.01.2026");
                content.newLineAtOffset(0, -30);
                content.showText("100,00 EUR + 19 % 19,00 EUR");
                content.newLineAtOffset(0, -30);
                content.showText("Total 1 119,00 EUR");
                content.endText();
            }
            document.save(file);
        }
        String html = path("behind.html");
        Cli.Run run = Cli.run("validate", file, "--report", html, "--report-lang", "de");
        done(run);
        assertTrue(run.text().endsWith("Pages:            NOT COMPARED (total with VAT, amount"
                + " due: the number stands on a page right behind another one, and the two may be"
                + " one)\n"), run.text());
        String report = Files.readString(Path.of(html));
        assertTrue(report.contains("<span>Nicht mit dem PDF verglichen:</span> Gesamtbetrag"
                + " brutto, Fälliger Betrag (die Zahl steht dort direkt hinter einer anderen)"),
                report);
        String json = Cli.run("validate", file, "--output", "json").text();
        assertTrue(json.contains("\"status\": \"not-compared\""), json);
        assertTrue(json.contains("\"reason\": \"number-before\""), json);
    }

    /** Writes the invoice of {@code same.pdf} under one page of lines of its own. */
    private static String pageOf(String name, String... lines) throws IOException {
        return pageWith(name, "Lieferdatum 30.01.2026", lines);
    }

    /** Returns the page of the invoice with another line where the delivery date stands. */
    private static String pageWith(String name, String delivery, String... lines)
            throws IOException {
        String file = path(name);
        try (PDDocument document = Loader.loadPDF(bytes(same))) {
            while (document.getNumberOfPages() > 1) {
                document.removePage(1);
            }
            try (PDPageContentStream content = new PDPageContentStream(document,
                    document.getPage(0))) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                content.newLineAtOffset(50, 700);
                content.showText("RE-2026-0042 03.02.2026 " + SHOWN);
                content.newLineAtOffset(0, -20);
                content.showText(delivery);
                content.newLineAtOffset(0, -20);
                content.showText("100,00 EUR + 19 % 19,00 EUR = 119,00 EUR");
                for (String line : lines) {
                    content.newLineAtOffset(0, -20);
                    content.showText(line);
                }
                content.endText();
            }
            document.save(file);
        }
        return file;
    }

    /** Thirty days from the 3rd of February are the due date of the invoice. */
    @Test
    void aDueDateInDaysIsFoundAndSaidSo() throws IOException {
        String file = pageOf("days.pdf", "Zahlbar innerhalb von 30 Tagen ohne Abzug.");
        Cli.Run run = Cli.run("validate", file);
        done(run);
        assertTrue(run.text().contains("\n  due date                   2026-03-05: page 1, as 30"
                + " days from the invoice date\n"), run.text());
        assertFalse(run.text().contains("PAGE-"), run.text());
        assertTrue(run.text().endsWith("Invoice:          VALID\n"), run.text());
        String json = Cli.run("validate", file, "--output", "json").text();
        assertTrue(json.contains("\"reason\": \"payment-period\""), json);
        assertTrue(json.contains("\"text\": \"30 Tagen\""), json);
        for (String language : List.of("de", "en")) {
            String html = path("days-" + language + ".html");
            done(Cli.run("validate", file, "--report", html, "--report-lang", language));
            String report = Files.readString(Path.of(html));
            assertTrue(report.contains(language.equals("de")
                    ? "gefunden als 30 Tage ab Rechnungsdatum"
                    : "found as 30 days from the invoice date"), report);
        }
    }

    /** The XML asks for payment on the last day of the discount; the page grants longer. */
    @Test
    void aDueDateAtTheEndOfTheDiscountIsNamed() throws IOException {
        String file = pageOf("discount.pdf", "Zahlbar innerhalb von 30 Tagen mit 2 % Skonto,",
                "60 Tage netto.");
        Cli.Run run = Cli.run("validate", file);
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(run.text().contains("""
                  due date                   2026-03-05: not in the PDF
                    in the PDF: 2026-04-04
                    PAGE-DUE-DATE-DISCOUNT [info] the due date 2026-03-05 is the last day of\
                 the cash discount: the XML is due after 30 days, the pages grant 60 days without\
                 discount, until 2026-04-04
                """), run.text());
        assertTrue(run.text().endsWith("Pages:            MISMATCH (not in the PDF: due date)\n"),
                run.text());
        String json = Cli.run("validate", file, "--output", "json").text();
        assertTrue(json.contains("\"reason\": \"cash-discount\""), json);
        assertTrue(json.contains("\"code\": \"PAGE-DUE-DATE-DISCOUNT\""), json);
        String compact = checks(json);
        assertTrue(compact.contains("\"onPage\":[{\"value\":\"2026-04-04\",\"text\":\"60 Tage\""
                + ",\"page\":1,\"boxes\":[{"), compact);
        assertTrue(compact.contains("\"days\":30,\"pageDays\":60}"), compact);
        for (String language : List.of("de", "en")) {
            String html = path("discount-" + language + ".html");
            Cli.Run report = Cli.run("validate", file, "--report", html, "--report-lang",
                    language);
            assertEquals(ExitCode.SUCCESS, report.exitCode(), report.err());
            String shown = Files.readString(Path.of(html));
            assertTrue(shown.contains(language.equals("de")
                    ? "es ist der letzte Tag der Skontofrist, und das PDF gewährt ohne Skonto"
                            + " länger"
                    : "it is the last day of the cash discount, and the PDF grants longer"
                            + " without it"), shown);
            assertTrue(shown.contains(language.equals("de") ? "Im PDF: 04.04.2026"
                    : "In the PDF: 2026-04-04"), shown);
        }
    }

    /** The page names another day of the delivery, in words a person reads as such. */
    @Test
    void anotherDeliveryDateOfThePageIsNamed() throws IOException {
        String file = pageWith("delivered.pdf", "Leistungsdatum ist der 31.01.2026");
        Cli.Run run = Cli.run("validate", file);
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(run.text().contains("""
                  delivery date              2026-01-30: not in the PDF
                    in the PDF: 2026-01-31
                    PAGE-VALUE-MISSING [info] the delivery date 2026-01-30 is not in the text\
                 of the pages; the pages name 2026-01-31
                """), run.text());
        String json = checks(Cli.run("validate", file, "--output", "json").text());
        assertTrue(json.contains("\"onPage\":[{\"value\":\"2026-01-31\",\"text\":"
                + "\"31.01.2026\",\"page\":1,\"boxes\":[{\"left\":"), json);
        assertTrue(json.contains("\"days\":null,\"pageDays\":null}"), json);
        for (String language : List.of("de", "en")) {
            String shownDate = language.equals("de") ? "Im PDF: 31.01.2026"
                    : "In the PDF: 2026-01-31";
            String html = path("delivered-" + language + ".html");
            Cli.Run report = Cli.run("validate", file, "--report", html, "--report-lang",
                    language);
            assertEquals(ExitCode.SUCCESS, report.exitCode(), report.err());
            assertTrue(Files.readString(Path.of(html)).contains(shownDate), html);
            String pdf = path("delivered-" + language + ".pdf");
            Cli.Run printed = Cli.run("validate", file, "--report", pdf, "--report-lang",
                    language);
            assertEquals(ExitCode.SUCCESS, printed.exitCode(), printed.err());
            try (PDDocument document = Loader.loadPDF(bytes(pdf))) {
                String text = new PDFTextStripper().getText(document);
                assertTrue(text.contains(shownDate), text);
            }
        }
        Cli.Run view = Cli.run("view", file, "--text", "--report");
        assertTrue(view.text().contains("    in the PDF: 2026-01-31\n"), view.text());
    }

    /** The page names the month of the delivery, as the law lets it. */
    @Test
    void aDeliveryDateByItsMonthIsFoundAndSaidSo() throws IOException {
        String file = pageWith("month.pdf", "Leistung im Januar 2026");
        Cli.Run run = Cli.run("validate", file);
        done(run);
        assertTrue(run.text().contains("2026-01-30: page 1, as its month\n"), run.text());
        assertFalse(run.text().contains("PAGE-VALUE-MISSING"), run.text());
        String json = Cli.run("validate", file, "--output", "json").text();
        assertTrue(json.contains("\"reason\": \"month\""), json);
        assertTrue(json.contains("\"text\": \"Januar 2026\""), json);
        for (String language : List.of("de", "en")) {
            String html = path("month-" + language + ".html");
            done(Cli.run("validate", file, "--report", html, "--report-lang", language));
            String report = Files.readString(Path.of(html));
            assertTrue(report.contains(language.equals("de") ? "gefunden als Monat"
                    : "found as its month"), report);
        }
    }

    /** A page that names no other date says nothing of the time of supply. */
    @Test
    void aDeliveryDateOnAPageWithoutAnotherDateIsNotCompared() throws IOException {
        String file = pageWith("see.pdf", "Lieferdatum siehe Lieferschein");
        Cli.Run run = Cli.run("validate", file);
        done(run);
        assertTrue(run.text().contains("2026-01-30: not compared\n"), run.text());
        assertTrue(run.text().contains("PAGE-NOT-COMPARED [info] the delivery date 2026-01-30"
                + " was not compared with the pages: the pages name no other date"), run.text());
        assertTrue(run.text().endsWith("Invoice:          VALID\n"), run.text());
        String json = Cli.run("validate", file, "--output", "json").text();
        assertTrue(json.contains("\"reason\": \"no-other-date\""), json);
        for (String language : List.of("de", "en")) {
            String html = path("see-" + language + ".html");
            done(Cli.run("validate", file, "--report", html, "--report-lang", language));
            String report = Files.readString(Path.of(html));
            assertTrue(report.contains(language.equals("de") ? "das PDF nennt kein anderes"
                    + " Datum" : "the PDF names no other date"), report);
        }
    }

    /** A page that says nothing of the due date says nothing against it. */
    @Test
    void aDueDateThePageDoesNotStateLeavesAMatch() throws IOException {
        String file = pageOf("terms.pdf", "Zahlbar nach Erhalt der Rechnung.");
        Cli.Run run = Cli.run("validate", file);
        done(run);
        assertTrue(run.text().contains("\n  due date                   2026-03-05: not compared\n"),
                run.text());
        assertFalse(run.text().contains("Pages:"), run.text());
    }

    private static byte[] replace(byte[] in, String from, String to) {
        String text = new String(in, StandardCharsets.ISO_8859_1);
        return text.replace(from, to).getBytes(StandardCharsets.ISO_8859_1);
    }

    // ---- the marked copy -------------------------------------------------------------

    @Test
    void theMarkedCopyHasThePagesAndNoInvoice() throws IOException {
        String marked = path("marked.pdf");
        Cli.Run run = Cli.run("validate", differs, "--marked", marked);
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        byte[] copy = bytes(marked);
        try (PdfContainer container = PdfContainer.open(copy)) {
            assertEquals(List.of(), container.embeddedFiles());
            assertTrue(container.facturX().isEmpty());
            assertTrue(container.pdfaIdentification().isEmpty());
        }
        try (PDDocument document = Loader.loadPDF(copy)) {
            assertEquals("Marked copy, not the invoice",
                    document.getDocumentInformation().getTitle());
            assertEquals(1, document.getNumberOfPages());
            assertTrue(new PDFTextStripper().getText(document).contains("RE-2026-0042"));
        }
        assertEquals(ExitCode.INPUT, Cli.run("validate", marked).exitCode(),
                "nothing takes the copy for an invoice");
        String again = path("marked-again.pdf");
        Cli.run("validate", differs, "--marked", again, "--output", "json");
        assertArrayEquals(copy, bytes(again));
    }

    @Test
    void aMarkedCopyNeedsAPlaceOfItsOwnAndACheck() {
        assertRefused("name a file", "validate", same, "--marked", "-");
        assertRefused("give one of the two", "validate", same, "--marked", path("x.pdf"),
                "--no-page-check");
        byte[] before = bytes(same);
        assertRefused("name another file", "validate", same, "--marked", same);
        assertArrayEquals(before, bytes(same));
        // One name for two files, also where it is written in two ways.
        String both = path("both.pdf");
        assertRefused("name one file", "validate", same, "--marked", both, "--report", both);
        assertRefused("name one file", "validate", same, "--marked", both, "--report",
                directory.resolve("templates").resolve("..").resolve("both.pdf").toString());
        // On many disks capitals and the encoding of an accent do not tell two files apart.
        assertRefused("name one file", "validate", same, "--marked", both, "--report",
                path("BOTH.pdf"));
        assertRefused("name one file", "validate", same, "--marked", path("Pr\u00fcfung.pdf"),
                "--report", path("Pru\u0308fung.PDF"));
        assertFalse(Files.exists(Path.of(both)));
    }

    /** Where nothing told the two apart beforehand, the report that was written stays. */
    @Test
    void aMarkedCopyDoesNotReplaceTheReport() throws IOException {
        Path report = directory.resolve("linked.pdf");
        Path marked = directory.resolve("linked-copy.pdf");
        // It leads nowhere until the report is there.
        Files.createSymbolicLink(marked, report);
        Cli.Run run = Cli.run("validate", same, "--report", report.toString(), "--marked",
                marked.toString());
        assertEquals(ExitCode.OUTPUT, run.exitCode(), run.err());
        assertTrue(run.err().contains("no marked copy was written: " + marked + " is the report"
                + " this run has just written"), run.err());
        try (PDDocument document = Loader.loadPDF(bytes(report.toString()))) {
            assertTrue(new PDFTextStripper().getText(document).contains("Im PDF gefunden"));
        }
    }

    /** The account of the invoice is there, and so is one it does not name. */
    @Test
    void anotherAccountBesideTheRightOneIsALineAndNoWarning() throws IOException {
        String two = path("two-accounts.pdf");
        try (PDDocument document = Loader.loadPDF(bytes(same))) {
            try (PDPageContentStream over = new PDPageContentStream(document,
                    document.getPage(0), PDPageContentStream.AppendMode.APPEND, true, true)) {
                over.beginText();
                over.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 9);
                over.newLineAtOffset(60, 300);
                over.showText("IBAN " + BOOKED);
                over.endText();
            }
            document.save(two);
        }
        Cli.Run run = Cli.run("validate", two);
        assertTrue(run.text().contains("  IBAN                       " + SHOWN + ": page 1\n"
                + "    also in the PDF: " + BOOKED + "\n  invoice number"), run.text());
        assertFalse(run.text().contains("PAGE-"), run.text());
        assertFalse(run.text().contains("MISMATCH"), run.text());
    }

    // ---- where the copy cannot be made -----------------------------------------------

    /**
     * Returns the PDF with more objects on its page than a copy holds, in a place that is
     * needed to draw it: a pattern of dashes that is a hundred and fifty thousand lists.
     */
    private static String tooMany() throws IOException {
        String file = path("too-many.pdf");
        try (PDDocument document = Loader.loadPDF(bytes(same))) {
            COSArray dashes = new COSArray();
            for (int i = 0; i < 150_000; i++) {
                dashes.add(new COSArray());
            }
            COSDictionary state = new COSDictionary();
            state.setItem(COSName.D, dashes);
            document.getPage(0).getResources().put(COSName.getPDFName("Dashes"),
                    new PDExtendedGraphicsState(state));
            document.save(file);
        }
        return file;
    }

    /**
     * The page, the letter and the verdict are there; the marks are not, and neither is a
     * copy of the pages, because the file has more objects than a copy holds. The received
     * file is never framed in its place.
     */
    @Test
    void aPageThatCannotBeCopiedShowsNoPdf() throws IOException {
        String file = tooMany();
        Path out = directory.resolve("unmarked");
        Cli.Run run = Cli.run("view", file, "--out", out.toString(), "--lang", "de");
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(run.err().contains("no marked copy of"), run.err());
        assertTrue(Files.size(out.resolve("too-many.letter.pdf")) > 0);
        assertFalse(Files.exists(out.resolve("too-many.marked.pdf")));
        String page = Files.readString(out.resolve("index.html"));
        assertTrue(run.err().contains("no copy of the pages of"), run.err());
        assertFalse(Files.exists(out.resolve("too-many.copy.pdf")));
        assertFalse(page.contains("<iframe src=\"received/"), page);
        assertTrue(page.contains("<li>Die Fundstellen ließen sich in diesem PDF"
                + " nicht markieren.</li>"), page);
        assertTrue(page.contains("<li>Die Seiten dieses PDFs lassen sich hier nicht anzeigen."
                + "</li>"), page);
        assertTrue(page.contains("<li><a href=\"received/too-many.pdf\" download"
                + " target=\"_blank\" rel=\"noopener noreferrer\">Erhaltene Datei, unverändert"
                + "</a></li>"), page);
        assertTrue(page.contains("<td>Seite 1</td>"), page);

        Cli.Run validate = Cli.run("validate", file, "--marked", path("too-many-marked.pdf"));
        assertEquals(ExitCode.OUTPUT, validate.exitCode(), validate.err());
        assertTrue(validate.text().contains("\nVALID\n"), validate.text());
    }

    /** The clock of a copy is its own, and half of what the run has left at the most. */
    @Test
    void theCopyHasAClockOfItsOwn() {
        PageCheckReport report = PageChecks.run(bytes(same), EsjReader.strict()
                .read(bytes(path("small.esj.json"))));
        CliException late = assertThrows(CliException.class, () -> PageCheckStep.marked(
                bytes(same), "same.pdf", report, "Copy", PdfLimits.defaults(),
                Deadline.of(Duration.ofNanos(1000))));
        assertEquals(ExitCode.OUTPUT, late.exitCode());
        assertEquals("no marked copy of same.pdf was written: the time a copy may take had gone"
                + " by", late.getMessage());
        assertTrue(PageCheckStep.marked(bytes(same), "same.pdf", report, "Copy",
                PdfLimits.defaults(), Deadline.of(Duration.ofMinutes(1))).length > 0);
    }

    private static void assertRefused(String message, String... arguments) {
        Cli.Run run = Cli.run(arguments);
        assertEquals(ExitCode.INPUT, run.exitCode(), run.err());
        assertTrue(run.err().contains(message), run.err());
    }

    @Test
    void aCopyThatWasNotWrittenIsAnOutputThatIsMissing() {
        Cli.Run xml = Cli.run("validate", large, "--marked", path("none.pdf"));
        assertEquals(ExitCode.OUTPUT, xml.exitCode(), xml.err());
        assertTrue(xml.err().contains("is no PDF"), xml.err());
        assertTrue(xml.text().contains("\nVALID\n"), xml.text());
        assertFalse(Files.exists(directory.resolve("none.pdf")));

        Cli.Run nowhere = Cli.run("validate", same, "--marked", path("no/such/copy.pdf"));
        assertEquals(ExitCode.OUTPUT, nowhere.exitCode(), nowhere.err());
        assertTrue(nowhere.err().contains("cannot write"), nowhere.err());
    }

    // ---- the report ------------------------------------------------------------------

    @Test
    void theReportHasASectionForThePages() throws IOException {
        String html = path("report.html");
        Cli.run("validate", differs, "--report", html, "--report-lang", "de");
        String german = new String(bytes(html), StandardCharsets.UTF_8);
        assertTrue(german.contains("<h2>Im PDF gefunden</h2>"), german);
        assertTrue(german.contains("<tr class=\"block\"><th>Angabe</th><th>Ergebnis</th>"
                + "<th>Seite</th></tr>"), german);
        assertTrue(german.contains("<tr><td>Gesamtbetrag brutto: 1.190,00\u00a0EUR</td>"
                + "<td class=\"status\"><b>nicht im PDF</b></td><td></td></tr>"), german);
        assertTrue(german.contains("dort steht ein anderes Konto: " + SHOWN), german);
        assertTrue(german.contains("<tr><td>Rechnungsnummer: RE-2026-0042</td>"
                + "<td class=\"status\">gefunden</td><td>1</td></tr>"), german);
        assertTrue(german.contains("Nicht im PDF:"), german);
        assertTrue(german.contains("PAGE-IBAN-OTHER [warning] — page, esj checks</p>\n"
                + "<p class=\"finding-where\">/BG-16/BG-17/0/BT-84</p>"), german);
        assertFalse(german.contains("Nichts gefunden"), german);

        Cli.run("validate", differs, "--report", html, "--report-lang", "en");
        String english = new String(bytes(html), StandardCharsets.UTF_8);
        assertTrue(english.contains("<h2>Found in the PDF</h2>"), english);
        assertTrue(english.contains("<tr><td>Total with VAT: 1,190.00\u00a0EUR</td>"
                + "<td class=\"status\"><b>not in the PDF</b></td><td></td></tr>"), english);

        String pdf = path("report.pdf");
        Cli.run("validate", differs, "--report", pdf, "--report-lang", "de");
        try (PDDocument document = Loader.loadPDF(bytes(pdf))) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Im PDF gefunden"), text);
            assertTrue(text.contains("Gesamtbetrag brutto: 1.190,00"), text);
            assertTrue(text.contains("gefunden, Seite 1"), text);
            assertTrue(text.contains("PAGE-VALUE-MISSING [warning]"), text);
            assertFalse(text.contains("Nichts gefunden"), text);
        }

        Cli.run("validate", differs, "--report", html, "--no-page-check");
        assertFalse(new String(bytes(html), StandardCharsets.UTF_8).contains("esj checks"));
    }

    // ---- esj view --------------------------------------------------------------------

    @Test
    void thePageShowsTheMarkedCopyAndKeepsTheOriginal() throws IOException {
        Path out = directory.resolve("view");
        Cli.Run run = Cli.run("view", differs, "--out", out.toString(), "--lang", "de",
                "--report", "--output", "json");
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertArrayEquals(bytes(differs), Files.readAllBytes(
                out.resolve("received").resolve("differs.pdf")));
        byte[] marked = Files.readAllBytes(out.resolve("differs.marked.pdf"));
        try (PDDocument document = Loader.loadPDF(marked)) {
            assertEquals("Markierte Kopie, nicht die Rechnung",
                    document.getDocumentInformation().getTitle());
        }
        String page = Files.readString(out.resolve("index.html"));
        assertTrue(page.contains("<iframe src=\"differs.marked.pdf#toolbar=0&amp;navpanes=0"
                + "&amp;view=FitH\" title=\"PDF\">"), page);
        assertTrue(page.contains("<li><a href=\"differs.copy.pdf\" target=\"_blank\""
                + " rel=\"noopener noreferrer\">Kopie des PDF ohne Markierungen</a></li>"), page);
        try (PDDocument document = Loader.loadPDF(Files.readAllBytes(
                out.resolve("differs.copy.pdf")))) {
            assertEquals("Kopie der Seiten, nicht die Rechnung",
                    document.getDocumentInformation().getTitle());
        }
        assertTrue(page.contains("<h1 id=\"answer\">2 Punkte prüfen</h1>\n<ul class=\"l\">\n"
                + "<li><details><summary>Anderes Konto im PDF</summary>"),
                "another account is the first point: " + page);
        assertTrue(page.contains("<summary>Beträge nicht im PDF</summary>"),
                "the amounts missing are one point: " + page);
        assertTrue(page.contains("<tr><td>Rechnungsnummer</td><td>RE-2026-0042</td>"
                + "<td>Seite 1</td></tr>"), page);
        assertTrue(page.contains("<tr class=\"m\"><td>Fälliger Betrag</td>"
                + "<td>1.190,00\u00a0EUR</td><td>Nicht im PDF</td></tr>"), page);
        assertTrue(run.text().contains("differs.marked.pdf"), run.text());
        assertTrue(checks(run.text()).startsWith("{\"status\":\"mismatch\""), run.text());
        String report = path("same-report.html");
        Cli.run("validate", differs, "--report", report, "--report-lang", "de");
        assertArrayEquals(bytes(report), Files.readAllBytes(out.resolve("differs.report.html")),
                "the report beside the page is the one esj validate writes");
    }

    @Test
    void withoutTheCheckThePageShowsTheCopyWithoutMarks() throws IOException {
        Path out = directory.resolve("plain");
        done(Cli.run("view", same, "--out", out.toString(), "--no-page-check"));
        String page = Files.readString(out.resolve("index.html"));
        assertTrue(page.contains("<iframe src=\"same.copy.pdf#"), page);
        assertFalse(page.contains("Im PDF gefunden") || page.contains("Found in the PDF"), page);
        assertFalse(Files.exists(out.resolve("same.marked.pdf")));
    }

    @Test
    void theTerminalHearsOfAMismatchToo() {
        Cli.Run run = Cli.run("view", differs, "--text");
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(run.err().contains("PAGE-IBAN-OTHER"), run.err());
        assertEquals("", Cli.run("view", same, "--text").err().lines()
                .filter(line -> line.contains("PAGE-")).findAny().orElse(""));
    }

    // ---- esj embed -------------------------------------------------------------------

    @Test
    void theSenderIsWarnedAndTheFileIsWritten() {
        String out = path("sent.pdf");
        Cli.Run run = Cli.run("embed", page, large, "--out", out);
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(run.err().contains("warning: " + page + ": PAGE-IBAN-OTHER: the IBAN of the"
                + " invoice, " + BOOKED), run.err());
        assertTrue(run.err().contains("PAGE-VALUE-MISSING: the amount due 1190.00"), run.err());
        assertEquals("", run.text());
        assertArrayEquals(bytes(differs), bytes(out), "the check leaves the file alone");

        Cli.Run quiet = Cli.run("embed", page, large, "--out", out, "--no-page-check");
        assertEquals(ExitCode.SUCCESS, quiet.exitCode());
        assertFalse(quiet.err().contains("PAGE-"), quiet.err());
    }

    @Test
    void theJsonOfEmbedCarriesTheCheck() {
        Cli.Run run = Cli.run("embed", page, large, "--out", path("json.pdf"), "--output",
                "json");
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(checks(run.text()).startsWith("{\"status\":\"mismatch\""), run.text());
        assertTrue(run.text().contains("\"complete\": true"), run.text());
        assertTrue(run.err().contains("PAGE-IBAN-OTHER"), run.err());
        assertRefused("needs a file", "embed", page, large, "--out", "-", "--output", "json");
        assertRefused("takes text or json", "embed", page, large, "--out", path("json.pdf"),
                "--output", "xml");
    }

    /**
     * The invoice a forger likes best: the XML is the supplier's, signed and unchanged, and
     * only the page names another account. Both answers stand in every output, and on the
     * page of {@code esj view} the one about the account comes first.
     */
    @Test
    void aSignatureDoesNotVouchForThePage() throws IOException {
        String signed = path("signed.pdf");
        Cli.Run embedded = Cli.run("embed", page, large, "--out", signed, "--sign-key",
                Fixtures.file(directory, "conformance/signature/throwaway-key.pem"),
                "--sign-domain", "example.de", "--sign-selector", "2027a");
        done(embedded);
        assertTrue(embedded.err().contains("the pages name another account"), embedded.err());

        try (TestDns dns = new TestDns(Map.of("2027a._esj.example.de", List.of(
                "v=ESJ1; k=ed25519; p=11qYAYKxCrfVS/7TyWQHOg7hcvPapiMlrwIaaPcHURo=")))) {
            String[] asked = {"--check-signature", "--dns-server", dns.option()};
            String report = path("signed.html");
            Cli.Run text = Cli.run("validate", signed, asked[0], asked[1], asked[2],
                    "--report", report);
            done(text);
            int pages = text.text().indexOf("\nPages:            MISMATCH (");
            int signature = text.text().indexOf("\nSignature:        intact — example.de ");
            assertTrue(pages > 0 && signature > pages, text.text());
            String html = Files.readString(Path.of(report));
            assertTrue(html.contains("Nicht im PDF") && html.contains(SHOWN)
                    && html.contains("example.de hat genau diese Bytes signiert"), html);

            Cli.Run json = Cli.run("validate", signed, asked[0], asked[1], asked[2],
                    "--output", "json");
            done(json);
            assertTrue(checks(json.text()).startsWith("{\"status\":\"mismatch\""), json.text());
            assertTrue(json.text().contains("\"status\": \"intact\""), json.text());

            Path view = directory.resolve("signed-view");
            done(Cli.run("view", signed, "--report", "--lang", "en", "--out", view.toString(),
                    asked[0], asked[1], asked[2]));
            String index = Files.readString(view.resolve("index.html"));
            // The card says to look at the points before it says who signed; the first point
            // is the other account.
            int review = index.indexOf("<h1 id=\"answer\">Check ");
            int signer = index.indexOf("Signed by example.de, unchanged");
            assertTrue(review > 0 && signer > review, index);
            assertTrue(index.contains("<li><details><summary>Another account in the PDF"
                    + "</summary>"), index);
            assertTrue(index.contains("not the pages of the PDF"), index);
            assertTrue(Files.readString(view.resolve("signed.report.html"))
                    .contains("Not in the PDF"));
        }
    }
}

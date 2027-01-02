package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.json.EsjReader;
import de.bsnsoft.esj.json.EsjWriter;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * How much a difference between the page and the data weighs, one PDF per row of the table
 * in {@code docs/answer.md}: the page is written line by line, the data beside it is the
 * example invoice with the changes of the row.
 */
public class PageWeightCommandsTest {

    private static final String EXAMPLE = "examples/standard-invoice.esj.json";
    private static final String TEMPLATES = "examples/templates/";

    /** The account of the example, another one in Germany and a published Lithuanian one. */
    private static final String DE = "DE89370400440532013000";
    private static final String DE_OTHER = "DE12500105170648489890";
    private static final String LT = "LT121000011101001000";

    private static final String ACCOUNT_PATH = "/BG-16/BG-17/0/BT-84";

    @TempDir
    static Path directory;

    /** The rendered page of the example, without an attachment, to write pages on. */
    private static String base;

    @BeforeAll
    static void aRenderedPage() {
        base = rendered(directory);
    }

    /** Renders the example into a directory, without an attachment, and returns the file. */
    private static String rendered(Path into) {
        try {
            Files.createDirectories(into);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        String data = data(into, "base.esj.json", Map.of());
        String file = into.resolve("base.pdf").toString();
        String template = Fixtures.directory(into.resolve("templates"), TEMPLATES)
                .resolve("letter.json").toString();
        done(Cli.run("render", data, "--template", template, "--lang", "de", "--out", file));
        return file;
    }

    /**
     * Writes a hybrid invoice whose page names a Lithuanian account and whose data a German
     * one, for the tests of other packages.
     *
     * @param into the directory to write into
     * @return the file
     * @throws IOException if it cannot be written
     */
    public static Path lithuanian(Path into) throws IOException {
        return Path.of(hybrid(into, rendered(into), "lithuania", Map.of(), page(grouped(LT))));
    }

    /**
     * Writes the example as a hybrid invoice that opens only with a password, for the tests
     * of other packages.
     *
     * @param into the directory to write into
     * @return the file
     * @throws IOException if it cannot be written
     */
    public static Path locked(Path into) throws IOException {
        Path open = Path.of(hybrid(into, rendered(into), "open", Map.of(), page(grouped(DE))));
        Path file = into.resolve("locked.pdf");
        try (PDDocument document = Loader.loadPDF(Files.readAllBytes(open))) {
            document.protect(new StandardProtectionPolicy("owner", "secret",
                    new AccessPermission()));
            document.save(file.toFile());
        }
        return file;
    }

    private static String hybrid(String name, Map<String, String> changes, String... lines)
            throws IOException {
        return hybrid(directory, base, name, changes, lines);
    }

    /** Writes the example with some values changed; an empty value removes the path. */
    private static String data(Path into, String name, Map<String, String> changes) {
        SemanticDocument example = EsjReader.strict().read(Fixtures.bytes(EXAMPLE));
        SemanticDocument.Builder document = SemanticDocument.builder();
        example.values().forEach((path, value) -> {
            if (!changes.containsKey(path.toString())) {
                document.put(path, value);
            }
        });
        changes.forEach((path, value) -> {
            if (!value.isEmpty()) {
                document.put(SemanticPath.of(path), value);
            }
        });
        return Fixtures.write(into, name, EsjWriter.canonical().toBytes(document.build()));
    }

    /**
     * Writes a hybrid invoice: a page of the given lines, and in it the example with the
     * given changes.
     */
    private static String hybrid(Path into, String sheet, String name,
                                 Map<String, String> changes, String... lines)
            throws IOException {
        String page = into.resolve(name + "-page.pdf").toString();
        try (PDDocument document = Loader.loadPDF(Files.readAllBytes(Path.of(sheet)))) {
            while (document.getNumberOfPages() > 1) {
                document.removePage(1);
            }
            try (PDPageContentStream content = new PDPageContentStream(document,
                    document.getPage(0))) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                content.newLineAtOffset(50, 700);
                for (String line : lines) {
                    content.showText(line);
                    content.newLineAtOffset(0, -20);
                }
                content.endText();
            }
            document.save(page);
        }
        String file = into.resolve(name + ".pdf").toString();
        String data = data(into, name + ".esj.json", changes);
        done(Cli.run("embed", page, data, "--out", file, "--no-page-check"));
        return file;
    }

    /** The lines of a page that shows every value of the example, with one account. */
    private static String[] page(String account, String... more) {
        List<String> lines = new ArrayList<>(List.of("Rechnung RE-2026-0042 vom 03.02.2026",
                "Lieferdatum 30.01.2026",
                "Summe netto 2.450,00 EUR, USt 19 % 465,50 EUR, Gesamt 2.915,50 EUR",
                "Zahlbar bis 05.03.2026"));
        if (!account.isEmpty()) {
            lines.add("IBAN " + account);
        }
        lines.addAll(List.of(more));
        return lines.toArray(String[]::new);
    }

    private static String grouped(String iban) {
        return iban.replaceAll("(.{4})(?!$)", "$1 ");
    }

    private static String path(String name) {
        return directory.resolve(name).toString();
    }

    private static void done(Cli.Run run) {
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
    }

    /** Returns the answer object of {@code esj validate --output json}, white space removed. */
    private static String answer(String file) {
        Cli.Run run = Cli.run("validate", file, "--output", "json");
        assertTrue(run.exitCode() == ExitCode.SUCCESS || run.exitCode() == ExitCode.VALIDATION,
                run.err());
        String compact = run.text().replaceAll("\\s+(?=([^\"]*\"[^\"]*\")*[^\"]*$)", "");
        int from = compact.indexOf("\"answer\":");
        assertTrue(from >= 0, run.text());
        return compact.substring(from);
    }

    private static String kind(String answer) {
        return answer.substring(answer.indexOf("\"kind\":\"") + 8,
                answer.indexOf('"', answer.indexOf("\"kind\":\"") + 8));
    }

    /** The points of an answer, as the text between its points and its remarks. */
    private static String points(String answer) {
        return answer.substring(answer.indexOf("\"points\":"), answer.indexOf("\"remarks\":"));
    }

    private static String remarks(String answer) {
        return answer.substring(answer.indexOf("\"remarks\":"), answer.indexOf("\"details\":"));
    }

    @Test
    void aFileWithAPasswordIsNamedSo() throws IOException {
        Path file = locked(directory.resolve("locked"));
        Cli.Run run = Cli.run("validate", file.toString(), "--output", "json");
        assertEquals(ExitCode.INPUT, run.exitCode(), run.err());
        String compact = run.text().replaceAll("\\s+(?=([^\"]*\"[^\"]*\")*[^\"]*$)", "");
        assertTrue(compact.contains("\"kind\":\"no-invoice\""), run.text());
        assertTrue(compact.contains("\"reason\":\"password\""), run.text());
        assertTrue(run.text().contains("Bitten Sie den Lieferanten um eine Datei ohne"
                + " Passwort."), run.text());
        assertTrue(run.text().contains("PDF mit Passwort"), run.text());

        Path badge = directory.resolve("locked-badge.svg");
        Cli.Run drawn = Cli.run("validate", file.toString(), "--badge", badge.toString());
        assertEquals(ExitCode.INPUT, drawn.exitCode(), drawn.err());
        assertTrue(Files.readString(badge).contains("PDF with password")
                || Files.readString(badge).contains("PDF mit Passwort"), drawn.err());

        Path view = directory.resolve("locked-view");
        Cli.Run shown = Cli.run("view", file.toString(), "--out", view.toString(), "--lang",
                "de");
        assertEquals(ExitCode.INPUT, shown.exitCode(), shown.err());
        String page = Files.readString(view.resolve("index.html"));
        assertTrue(page.contains("PDF mit Passwort"), page);
        assertTrue(page.contains("Bitten Sie den Lieferanten um eine Datei ohne Passwort."),
                page);
    }

    // ------------------------------------------------------------ the table

    @Test
    void theExampleOnItsPageIsClearWithoutRemarks() throws IOException {
        String answer = answer(hybrid("clear", Map.of(), page(grouped(DE))));
        assertEquals("clear", kind(answer));
        assertEquals("\"points\":[],", points(answer));
        assertEquals("\"remarks\":[],", remarks(answer));
    }

    @Test
    void aLithuanianAccountOnThePageSaysDoNotPay() throws IOException {
        String file = hybrid("lithuania", Map.of(), page(grouped(LT)));
        String answer = answer(file);
        assertEquals("do-not-pay", kind(answer));
        assertTrue(answer.contains("\"headline\":{\"de\":\"Betrug möglich\""), answer);
        assertTrue(points(answer).contains("\"de\":\"Konto in anderem Land\""), answer);
        assertTrue(answer.contains("Konto im PDF: Litauen. Konto in den Daten: Deutschland."),
                answer);
        assertTrue(answer.contains("Account in the PDF: Lithuania. Account in the data:"
                + " Germany."), answer);
        assertTrue(answer.contains("\"role\":\"on-page\""), answer);
        assertTrue(answer.contains("LT12 1000 0111 0100 1000"), answer);
        assertTrue(answer.contains("DE89 3704 0044 0532 0130 00"), answer);
        assertFalse(answer.contains("\"request\""), "no text for the supplier: " + answer);

        Cli.Run text = Cli.run("validate", file);
        assertTrue(text.text().contains(" Possible fraud\n"),
                text.text());
        assertTrue(text.text().contains("PAGE-IBAN-OTHER [warning]"), text.text());
    }

    @Test
    void aLithuanianAccountInTheDataAndAGermanOneOnThePageSaysDoNotPayToo()
            throws IOException {
        String answer = answer(hybrid("reverse", Map.of(ACCOUNT_PATH, LT), page(grouped(DE))));
        assertEquals("do-not-pay", kind(answer));
        assertTrue(answer.contains("Konto im PDF: Deutschland. Konto in den Daten: Litauen."),
                answer);
    }

    @Test
    void oneOfTwoAccountsOfTheDataMissingAbroadSaysDoNotPay() throws IOException {
        Map<String, String> two = new LinkedHashMap<>();
        two.put("/BG-16/BG-17/1/BT-84", LT);
        String answer = answer(hybrid("two-accounts", two, page(grouped(DE))));
        assertEquals("do-not-pay", kind(answer));
        assertTrue(answer.contains("im PDF: Deutschland. Konto in den Daten: Litauen."),
                answer);
    }

    @Test
    void anAccountInLowerCaseIsReadByItsCountry() throws IOException {
        String answer = answer(hybrid("lower", Map.of(ACCOUNT_PATH, DE.toLowerCase()),
                page(grouped(DE_OTHER))));
        assertEquals("review", kind(answer));
        assertFalse(answer.contains("Konto in anderem Land"), answer);
    }

    @Test
    void anotherAccountInTheSameCountryIsAPoint() throws IOException {
        String answer = answer(hybrid("same-country", Map.of(), page(grouped(DE_OTHER))));
        assertEquals("review", kind(answer));
        assertTrue(points(answer).contains("\"topic\":\"page-account\""), answer);
        assertFalse(answer.contains("\"request\""), answer);
    }

    @Test
    void noAccountOnThePageIsAPoint() throws IOException {
        String answer = answer(hybrid("no-account", Map.of(), page("")));
        assertEquals("review", kind(answer));
        assertTrue(points(answer).contains("IBAN nicht im PDF"), answer);
    }

    /** A letterhead that is a picture may carry the account: no point, and no claim either. */
    @Test
    void anAccountThatMayStandInAPictureIsSaidNotToBeCompared() throws IOException {
        hybrid("plain", Map.of(), page(""));
        String sheet = path("letterhead.pdf");
        try (PDDocument document = Loader.loadPDF(Files.readAllBytes(
                Path.of(path("plain-page.pdf"))))) {
            try (PDPageContentStream content = new PDPageContentStream(document,
                    document.getPage(0), PDPageContentStream.AppendMode.APPEND, true)) {
                content.drawImage(LosslessFactory.createFromImage(document, new BufferedImage(
                        100, 30, BufferedImage.TYPE_INT_RGB)), 50, 780);
            }
            document.save(sheet);
        }
        String file = path("picture.pdf");
        done(Cli.run("embed", sheet, path("plain.esj.json"), "--out", file,
                "--no-page-check"));
        String answer = answer(file);
        assertEquals("clear", kind(answer));
        assertEquals("\"points\":[],", points(answer));
        assertTrue(answer.contains("Werte im PDF ohne Konto"), answer);
        assertTrue(answer.contains("values in the PDF except the account"), answer);
        assertTrue(answer.contains("Konto nicht verglichen, im PDF steht es höchstens als"
                + " Bild."), answer);
        done(Cli.run("view", file, "--out", path("picture-view"), "--lang", "de"));
        String view = Files.readString(Path.of(path("picture-view"), "index.html"));
        assertTrue(view.contains("<li>Konto nicht verglichen, im PDF steht es höchstens als"
                + " Bild.</li>"), view);
        assertFalse(view.contains("Nicht mit dem PDF verglichen"), "said twice: " + view);
    }

    @Test
    void theAccountOfTheDataWithAForeignOneBesideWeighsNothing() throws IOException {
        String answer = answer(hybrid("beside", Map.of(), page(grouped(DE),
                "oder IBAN " + grouped(LT))));
        assertEquals("clear", kind(answer));
        assertEquals("\"points\":[],", points(answer));
        assertEquals("\"remarks\":[],", remarks(answer));
    }

    @Test
    void anotherAmountIsAPoint() throws IOException {
        String[] lines = page(grouped(DE));
        lines[2] = "Summe netto 2.450,00 EUR, USt 19 % 465,50 EUR, Gesamt 2.915,00 EUR";
        String answer = answer(hybrid("amount", Map.of(), lines));
        assertEquals("review", kind(answer));
        assertTrue(points(answer).contains("\"topic\":\"page-value\""), answer);
        assertEquals("\"remarks\":[],", remarks(answer));
    }

    @Test
    void anotherInvoiceNumberIsAPoint() throws IOException {
        String[] lines = page(grouped(DE));
        lines[0] = "Rechnung RE-2026-0043 vom 03.02.2026";
        String answer = answer(hybrid("number", Map.of(), lines));
        assertEquals("review", kind(answer));
        assertTrue(points(answer).contains("\"paths\":[\"/BT-1\"]"), answer);
        assertTrue(points(answer).contains("RE-2026-0042"), answer);
    }

    @Test
    void theInvoiceNumberInAnotherNotationIsASmallDifference() throws IOException {
        String[] lines = page(grouped(DE));
        lines[0] = "Rechnung RE-2026-0042/3 vom 03.02.2026";
        String file = hybrid("notation", Map.of(), lines);
        String answer = answer(file);
        assertEquals("clear", kind(answer));
        assertEquals("\"points\":[],", points(answer));
        assertTrue(remarks(answer).contains("Rechnungsnummer anders geschrieben"), answer);
        assertTrue(remarks(answer).contains("RE-2026-0042/3"), answer);
        assertTrue(Cli.run("validate", file).text().contains(
                "small difference: Invoice number written differently"), answer);
    }

    @Test
    void anotherDeliveryDateIsASmallDifferenceAndTheAnswerStaysClear() throws IOException {
        String[] lines = page(grouped(DE));
        lines[1] = "Lieferdatum 31.01.2026";
        String file = hybrid("delivery", Map.of(), lines);
        String answer = answer(file);
        assertEquals("clear", kind(answer));
        assertEquals("\"points\":[],", points(answer));
        assertTrue(remarks(answer).contains("Anderes Lieferdatum"), answer);
        assertTrue(remarks(answer).contains("PDF: 31.01.2026. Daten: 30.01.2026."), answer);
        assertTrue(answer.contains("bis auf kleine Unterschiede"), answer);
        assertTrue(answer.contains("\"headline\":{\"de\":\"Gültige E-Rechnung\""), answer);

        Cli.Run text = Cli.run("validate", file);
        done(text);
        assertTrue(text.text().contains("PAGE-VALUE-MISSING [info]"), text.text());
        assertTrue(text.text().contains("  small difference: Different delivery date. PDF: 2026-01-31."),
                text.text());
        assertTrue(text.text().contains("Invoice:          VALID\n"), text.text());

        for (String language : List.of("de", "en")) {
            String html = path("delivery-" + language + ".html");
            done(Cli.run("validate", file, "--report", html, "--report-lang", language));
            String report = Files.readString(Path.of(html));
            assertTrue(report.contains(language.equals("de") ? "Kleine Unterschiede"
                    : "Small differences"), report);
            done(Cli.run("validate", file, "--report", path("delivery-" + language + ".pdf"),
                    "--report-lang", language));
        }
        Path view = directory.resolve("delivery-view");
        Cli.Run shown = Cli.run("view", "--report", file, "--out", view.toString(), "--lang",
                "de");
        done(shown);
        String page = Files.readString(view.resolve("index.html"));
        assertTrue(page.contains("class=\"minor\""), "the value is marked quietly");
        assertTrue(page.contains("Kleine Unterschiede"), page);
    }

    @Test
    void bothDaysOfAnotherPeriodAreOneRemark() throws IOException {
        Map<String, String> period = new LinkedHashMap<>();
        period.put("/BG-13/BG-14/BT-73", "2026-01-01");
        period.put("/BG-13/BG-14/BT-74", "2026-01-31");
        String file = hybrid("period", period, page(grouped(DE),
                "Leistungszeitraum 01.02.2026 bis 28.02.2026"));
        String answer = answer(file);
        assertEquals("clear", kind(answer), Cli.run("validate", file).text());
        String remarks = remarks(answer);
        assertEquals(1, remarks.split("\"topic\":").length - 1, Cli.run("validate", file)
                .text());
        assertTrue(remarks.contains("Anderer Leistungszeitraum"), remarks);
        assertTrue(remarks.contains("PDF: 01.02.2026 bis 28.02.2026. Daten: 01.01.2026 bis"
                + " 31.01.2026."), remarks);
    }

    @Test
    void aDueDateAtTheEndOfACashDiscountIsARemarkWithBothNumbersOfDays()
            throws IOException {
        String[] lines = page(grouped(DE), "Zahlbar innerhalb von 10 Tagen mit 2 % Skonto oder"
                + " innerhalb von 30 Tagen netto.");
        lines[3] = "";
        String answer = answer(hybrid("discount", Map.of("/BT-9", "2026-02-13"), lines));
        assertEquals("clear", kind(answer));
        assertTrue(remarks(answer).contains("nach 10 Tagen"), answer);
        assertTrue(remarks(answer).contains("30 Tage"), answer);
    }
}

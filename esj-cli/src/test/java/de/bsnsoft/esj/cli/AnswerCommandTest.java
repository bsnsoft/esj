package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The answer for the person who received an invoice in {@code esj validate}: the member
 * {@code answer} of the JSON output, the line before the verdict, and {@code --badge}. None of
 * them changes the verdict or the exit code.
 */
class AnswerCommandTest {

    private static final String UBL = "conformance/kosit/business-cases/standard/"
            + "01.01a-INVOICE_ubl.xml";

    private static final String INVALID = "examples/invalid/arithmetic-mismatch.esj.json";

    private static final String DIFFERS = "dist/pages/differs.pdf";

    private static final String NO_INVOICE = "examples/templates/letterhead.pdf";

    private static final String TRUNCATED = "dist/inputs/truncated.xml";

    @TempDir
    private Path directory;

    @Test
    void eachKindOfAnswerStandsInTheJsonBesideAnUnchangedVerdict() {
        assertAnswer("clear", ExitCode.SUCCESS, "validate", "--output", "json", in(UBL));
        assertAnswer("correction", ExitCode.VALIDATION, "validate", "--output", "json",
                in(INVALID));
        assertAnswer("review", ExitCode.SUCCESS, "validate", "--output", "json", in(DIFFERS));
        assertAnswer("partial", ExitCode.INDETERMINATE, "validate", "--output", "json",
                "--no-syntax", in(UBL));
        assertAnswer("review", ExitCode.VALIDATION, "validate", "--output", "json",
                write("no-buyer-reference.xml", Fixtures.text(UBL).replace(
                        "<cbc:BuyerReference>04011000-12345-03</cbc:BuyerReference>", "")));
    }

    @Test
    void aBrokenTotalIsWordedWithBothAmountsAndATextForTheSupplier() {
        String json = compact(Cli.run("validate", "--output", "json", in(INVALID)).text());
        assertTrue(json.contains("\"rule\":\"BR-CO-16\""), json);
        assertTrue(json.contains("\"role\":\"stated\""), json);
        assertTrue(json.contains("\"role\":\"computed\""), json);
        assertTrue(json.contains("Bitte senden Sie uns eine berichtigte E-Rechnung."), json);
        assertTrue(json.contains("\"neverChecked\""), json);
    }

    @Test
    void theTextNamesTheAnswerFirstAndTheVerdictLast() {
        Cli.Run run = Cli.run("validate", in(INVALID));
        String[] lines = run.text().strip().split("\n");
        assertEquals("Answer:                    Correction needed", lines[0]);
        assertTrue(lines[1].startsWith("  - "), run.text());
        assertTrue(run.text().indexOf("Input:") > run.text().indexOf("Answer:"), run.text());
        assertEquals("INVALID", lines[lines.length - 1]);
    }

    @Test
    void theBadgeIsWrittenWhateverTheVerdictAndTheExitCodeStays() throws IOException {
        badge("clear", ExitCode.SUCCESS, "Gültige E-Rechnung", in(UBL));
        badge("correction", ExitCode.VALIDATION, "Berichtigung nötig", in(INVALID));
        badge("no-invoice", ExitCode.INPUT, "Keine E-Rechnung", in(NO_INVOICE));
        badge("not-well-formed", ExitCode.INPUT, "Berichtigung nötig", in(TRUNCATED));
    }

    @Test
    void aRefusedFileGivesItsAnswerAndItsErrorAsJson() {
        for (String input : List.of(in(NO_INVOICE), in(TRUNCATED))) {
            Cli.Run plain = Cli.run("validate", input);
            Cli.Run run = Cli.run("validate", "--output", "json", input);
            assertEquals(ExitCode.INPUT, run.exitCode(), run.err());
            assertEquals(plain.err(), run.err(), "the error stream is the same with json");
            String json = compact(run.text());
            assertTrue(json.startsWith("{\"answer\":{\"kind\":"), json);
            String error = run.err().strip().lines().filter(line -> line.startsWith("error: "))
                    .findFirst().orElseThrow().substring("error: ".length());
            String start = compact(quoted(error));
            assertTrue(json.contains(",\"error\":" + start.substring(0, start.length() - 1)),
                    json);
            assertTrue(json.endsWith("\"}"), json);
        }
        assertTrue(compact(Cli.run("validate", "--output", "json", in(NO_INVOICE)).text())
                .contains("\"kind\":\"no-invoice\""));
        assertTrue(compact(Cli.run("validate", "--output", "json", in(TRUNCATED)).text())
                .contains("\"kind\":\"correction\""));
    }

    @Test
    void theBadgeTakesItsLanguageAndItsAppearance() throws IOException {
        Path file = directory.resolve("en.svg");
        Cli.Run run = Cli.run("validate", "--badge", file.toString(), "--badge-lang", "en",
                "--badge-dark", in(INVALID));
        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.err());
        String svg = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(svg.contains("<title>Correction needed (ESJ)</title>"), svg);
        assertTrue(svg.contains("#3a1717"), svg);

        Path german = directory.resolve("de.svg");
        Cli.run("validate", "--badge", german.toString(), "--report-lang", "en", in(UBL));
        assertTrue(Files.readString(german, StandardCharsets.UTF_8)
                .contains("Valid e-invoice"), "--report-lang sets the language of the badge");
    }

    @Test
    void aBadgeWithoutAPlaceOfItsOwnIsRefused() {
        assertEquals(ExitCode.INPUT, Cli.run("validate", "--badge", "-", in(UBL)).exitCode());
        String copy = Fixtures.file(directory, UBL);
        Cli.Run same = Cli.run("validate", "--badge", copy, copy);
        assertEquals(ExitCode.INPUT, same.exitCode(), same.err());
        Path report = directory.resolve("both");
        Cli.Run clash = Cli.run("validate", "--badge", report.toString(), "--report",
                report.toString(), "--report-format", "html", in(UBL));
        assertEquals(ExitCode.INPUT, clash.exitCode(), clash.err());
        assertEquals(ExitCode.INPUT, Cli.run("validate", "--badge",
                directory.resolve("x.svg").toString(), "--badge-lang", "fr", in(UBL))
                .exitCode());
    }

    @Test
    void aBadgeThatCannotBeWrittenLeavesCodeSixButAnInvalidVerdictKeepsOne() {
        String nowhere = directory.resolve("missing/dir/badge.svg").toString();
        assertEquals(ExitCode.OUTPUT,
                Cli.run("validate", "--badge", nowhere, in(UBL)).exitCode());
        assertEquals(ExitCode.VALIDATION,
                Cli.run("validate", "--badge", nowhere, in(INVALID)).exitCode());
    }

    @Test
    void theReportShowsTheAnswerAboveItsTables() throws IOException {
        Path report = directory.resolve("report.html");
        Cli.run("validate", "--report", report.toString(), "--report-format", "html",
                "--report-lang", "de", in(INVALID));
        String html = Files.readString(report, StandardCharsets.UTF_8);
        int answer = html.indexOf("<h1 id=\"answer\">Berichtigung nötig</h1>");
        assertTrue(answer > 0, html);
        assertTrue(answer < html.indexOf("<details class=\"tech\">"), "the answer stands above"
                + " the technical report");
        assertTrue(html.indexOf("<details class=\"tech\">") < html.indexOf("<table>"),
                "the tables are folded under it");
        assertFalse(html.contains("<script"), html);
    }

    private void assertAnswer(String kind, int exit, String... args) {
        Cli.Run run = Cli.run(args);
        assertEquals(exit, run.exitCode(), run.err());
        String json = compact(run.text());
        assertTrue(json.contains("\"answer\":{\"kind\":\"" + kind + "\""), json);
    }

    private void badge(String name, int exit, String headline, String input)
            throws IOException {
        Path file = directory.resolve(name + ".svg");
        Cli.Run run = Cli.run("validate", "--badge", file.toString(), input);
        assertEquals(exit, run.exitCode(), run.err());
        assertEquals(exit, Cli.run("validate", input).exitCode(),
                "the badge does not change the exit code");
        String svg = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(svg.contains("<title>" + headline + " (ESJ)</title>"), svg);
    }

    /** Copies a file of the test classpath into the directory of this test. */
    private String in(String resource) {
        return Fixtures.file(directory, resource);
    }

    private String write(String name, String content) {
        return Fixtures.write(directory, name, content.getBytes(StandardCharsets.UTF_8));
    }

    private static String quoted(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String compact(String json) {
        return json.replaceAll("\\s*([:,{}\\[\\]])\\s*", "$1");
    }
}

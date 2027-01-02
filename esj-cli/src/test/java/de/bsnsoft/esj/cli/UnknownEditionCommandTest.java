package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * An XML invoice whose BT-24 names another edition of EN 16931 than that of 2017: this build
 * has neither its schema nor its rules, so nothing the schema and the rules of 2017 find
 * decides, and the core rules are reported as not decided.
 */
class UnknownEditionCommandTest {

    private static final String INSTANCE = "conformance/kosit/business-cases/standard/"
            + "01.01a-INVOICE_";

    private static final String XRECHNUNG =
            "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0";

    private static final String ALONE = "urn:cen.eu:en16931:2026";

    private static final String WITH_A_PROFILE =
            "urn:cen.eu:en16931:2026#compliant#urn:example.org:cius:1.0";

    private static final String PACK = "xrechnung/3.0.2/2026-10-12";

    private static final String OPEN_LINE = "this build has no rules for the edition of EN 16931"
            + " the invoice names in BT-24, so the verdict is open";

    @TempDir
    private Path directory;

    @ParameterizedTest
    @CsvSource({"ubl, " + ALONE, "ubl, " + WITH_A_PROFILE,
            "uncefact, " + ALONE, "uncefact, " + WITH_A_PROFILE})
    void aSoundInvoiceIsNotDecided(String syntax, String id) {
        Cli.Run run = Cli.run("validate", write(invoice(syntax, id)));

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains(OPEN_LINE), run.text());
        assertTrue(run.text().contains("EN 16931 core rules:       not decided"), run.text());
        assertTrue(run.text().contains(id.equals(ALONE)
                ? "Profile rules:             none; the invoice names EN 16931 alone"
                : "Profile rules:             not decided — " + id), run.text());
    }

    /** A rule of 2017 may be another one in the edition the invoice names. */
    @ParameterizedTest
    @CsvSource({"ubl, " + ALONE, "ubl, " + WITH_A_PROFILE,
            "uncefact, " + ALONE, "uncefact, " + WITH_A_PROFILE})
    void aBrokenRuleOf2017DoesNotDecide(String syntax, String id) {
        Cli.Run run = Cli.run("validate", write(wrongDue(invoice(syntax, id))));

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("BR-CO-16 [warning, fatal by the standard]"), run.text());
        assertTrue(run.text().contains("EN 16931 core rules:       not decided"), run.text());
        assertTrue(run.text().strip().endsWith("This build has no rules for the edition of"
                + " EN 16931 the invoice names in BT-24, so 1 finding against the edition of"
                + " 2017 is listed and does not decide"), run.text());
    }

    /** The edition binds another release of the syntax, which knows more elements. */
    @Test
    void anElementTheSchemaDoesNotKnowDoesNotDecide() {
        String later = invoice("ubl", ALONE).replaceFirst("</cbc:ID>",
                "</cbc:ID><cbc:ElementOfALaterRelease>1</cbc:ElementOfALaterRelease>");

        Cli.Run run = Cli.run("validate", write(later));
        Cli.Run json = Cli.run("validate", "--output", "json", write(later));

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("UBL 2.1 XSD:               1 warning"), run.text());
        assertTrue(json.text().contains("\"coreFindingsOpen\": true"), json.text());
        assertTrue(json.text().contains("\"core\": \"not-decided\""), json.text());
    }

    @Test
    void xmlThatDoesNotParseIsNoInvoiceOfAnyEdition() {
        String whole = invoice("ubl", ALONE);

        Cli.Run run = Cli.run("validate", write(whole.substring(0, whole.length() - 40)));

        assertEquals(ExitCode.INPUT, run.exitCode(), run.text() + run.err());
    }

    /** A pack the caller names is the way to ask for the rules of 2017 all the same. */
    @Test
    void aNamedPackJudgesAsFound() {
        Cli.Run run = Cli.run("validate", "--pack", PACK,
                write(wrongDue(invoice("ubl", ALONE))));

        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text());
        assertFalse(run.text().contains(OPEN_LINE), run.text());
        assertTrue(run.text().contains("EN 16931 core rules:       not decided"),
                "the rules of the edition it names still did not run: " + run.text());
    }

    @Test
    void theReportAndThePageSayIt() throws IOException {
        String file = write(wrongDue(invoice("uncefact", ALONE)));
        Path report = directory.resolve("report.html");
        Path view = directory.resolve("view");

        Cli.run("validate", file, "--report", report.toString(), "--report-lang", "de");
        Cli.run("view", file, "--report", "--lang", "de", "--out", view.toString());

        String german = Files.readString(report);
        assertTrue(german.contains("Für die Ausgabe der EN 16931, die die Rechnung in BT-24"
                + " nennt, hat dieses Programm keine Regeln, deshalb bleibt das Urteil offen."
                + " Befunde gegen die Ausgabe 2017, die aufgeführt sind und nicht entscheiden:"
                + " 1"), german);
        String page = Files.readString(view.resolve("index.html"));
        assertTrue(page.contains("<p class=\"s\">Andere Fassung der EN 16931, dafür noch keine"
                + " amtlichen Regeln.</p>"), page);
        assertTrue(page.contains("hat dieses Programm keine Regeln, deshalb bleibt das Urteil"
                + " offen."), "the technical report says why: " + page);
    }

    private String write(String xml) {
        return Fixtures.write(directory, "invoice.xml", xml.getBytes(StandardCharsets.UTF_8));
    }

    private static String invoice(String syntax, String id) {
        return Fixtures.text(INSTANCE + syntax + ".xml").replace(XRECHNUNG, id);
    }

    private static String wrongDue(String xml) {
        String changed = xml.replaceFirst(
                "(<cbc:PayableAmount[^>]*>|<ram:DuePayableAmount>)[^<]*", "$11.00");
        if (changed.equals(xml)) {
            throw new IllegalStateException("the instance states no amount due");
        }
        return changed;
    }
}

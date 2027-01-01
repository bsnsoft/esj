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
import org.junit.jupiter.params.provider.ValueSource;

/**
 * {@code esj validate} on the profiles BASIC and EXTENDED of ZUGFeRD / Factur-X, and on an
 * invoice its complete official check accepts while the core model asks for more.
 */
class FacturXVerdictTest {

    private static final String EXTENDED = "conformance/factur-x/extended-sub-lines.xml";

    private static final String BASIC = "conformance/factur-x/basic.xml";

    private static final String PACK = "(pack factur-x/1.10/2026-12-08)";

    /** The end of the payment terms of the instances: a remittance information goes before. */
    private static final String CURRENCY =
            "      <ram:InvoiceCurrencyCode>EUR</ram:InvoiceCurrencyCode>";

    @TempDir
    private Path directory;

    @Test
    void anExtendedInvoiceIsJudgedByTheRulesOfItsProfile() {
        Cli.Run run = Cli.run("validate", Fixtures.file(directory, EXTENDED));

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().endsWith("\nVALID\n"), run.text());
        assertTrue(run.text().contains(PACK), run.text());
        assertTrue(run.text().contains("EXTENDED CII XSD:          OK"), run.text());
        assertTrue(run.text().contains("EXTENDED CII Schematron:   OK"), run.text());
        assertFalse(run.text().contains("BASIC"),
                "the rules of the other profile are nothing about this document: " + run.text());
        assertTrue(run.text().contains("BR-27 [info, fatal by the standard, levelled by the"
                        + " profile urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended]"),
                "the profile admits a negative price and the finding stays listed: "
                        + run.text());
        assertTrue(run.err().contains("LINE_NOT_COUNTED at BG-25: the line \"01\" (BT-126)"),
                "a line that is left out is named: " + run.err());
        assertTrue(run.err().contains("the line \"0103\" (BT-126) has the status INFORMATION"),
                run.err());
    }

    @Test
    void aSumThatCountsTheHeadingIsInvalid() {
        Cli.Run run = Cli.run("validate", Fixtures.file(directory,
                "conformance/factur-x/extended-wrong-sum.xml"));

        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("BR-FXEXT-CO-10 [fatal]"), run.text());
    }

    /**
     * One wrong sum is one point: the core rules the profile levels down are no points, and
     * the profile's own rule in place of the core rule joins the point of that rule.
     */
    @Test
    void oneWrongSumIsOnePointWithTheRuleOfTheProfile() {
        String json = Cli.run("validate", Fixtures.file(directory,
                "conformance/factur-x/extended-wrong-sum.xml"), "--output", "json").text();

        assertTrue(json.contains("\"kind\": \"correction\""), json);
        assertEquals(1, json.split("\"topic\": ").length - 1, json);
        assertTrue(json.replaceAll("\\s+", "").contains(
                "\"rules\":[\"BR-CO-10\",\"BR-FXEXT-CO-10\"]"), json);
        assertFalse(json.contains("\"rule\": \"BR-27\""), json);
        assertFalse(json.contains("\"rule\": \"BR-CO-13\""), json);
    }

    @Test
    void aBasicInvoiceIsJudgedByTheRulesOfItsProfile() {
        Cli.Run run = Cli.run("validate", Fixtures.file(directory, BASIC));

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains(PACK), run.text());
        assertTrue(run.text().contains("BASIC CII Schematron:      OK"), run.text());
        assertFalse(run.text().contains("EXTENDED"), run.text());
    }

    /** The JSON report lists every component of the pack, run or not, as for any pack. */
    @Test
    void theJsonReportNamesThePackAndWhatItLeftOut() {
        String json = Cli.run("validate", Fixtures.file(directory, BASIC), "--output", "json")
                .text();

        assertTrue(json.contains("\"factur-x/1.10/2026-12-08\""), json);
        assertTrue(json.contains("\"extended-cii-schematron\""), json);
        assertTrue(json.contains("\"verdict\": \"VALID\""), json);
    }

    /** The document read from the invoice is judged by the same rules once it is written. */
    @ParameterizedTest
    @ValueSource(strings = {EXTENDED, BASIC})
    void theEsjDocumentIsJudgedByTheRulesOfItsProfile(String resource) {
        String esj = directory.resolve("invoice.esj.json").toString();
        Cli.Run converted = Cli.run("convert", Fixtures.file(directory, resource),
                "--to", "esj", "--out", esj);
        assertEquals(ExitCode.SUCCESS, converted.exitCode(), converted.err());

        Cli.Run run = Cli.run("validate", esj);

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("official artefacts over the written CII:"), run.text());
        assertTrue(run.text().contains(resource.equals(BASIC) ? "BASIC CII Schematron:      OK"
                : "EXTENDED CII Schematron:   OK"), run.text());
    }

    /** Both importers give the same answer, and the older one names the same lines. */
    @Test
    void theOlderImporterGivesTheSameAnswer() {
        String file = Fixtures.file(directory, EXTENDED);

        Cli.Run run = Cli.run("validate", file, "--importer", "xslt");

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.err().contains("the line \"01\" (BT-126) has the status GROUP"),
                run.err());
        assertEquals(Cli.run("get", file, "/BG-25/2/BT-126").text(),
                Cli.run("get", file, "/BG-25/2/BT-126", "--importer", "xslt").text());
    }

    /** The hybrid carries the profile in its XMP, and the container is weighed as before. */
    @ParameterizedTest
    @CsvSource({EXTENDED + ", EXTENDED", BASIC + ", BASIC"})
    void aHybridOfTheProfileIsReadBack(String resource, String profile) {
        String pdf = directory.resolve("invoice.pdf").toString();
        Cli.Run rendered = Cli.run("render", Fixtures.file(directory, resource),
                "--embed", "cii", "--out", pdf);
        assertEquals(ExitCode.SUCCESS, rendered.exitCode(), rendered.err());

        Cli.Run run = Cli.run("validate", pdf);

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("Container:        OK"), run.text());
        assertTrue(run.text().contains("Profile:          " + profile
                + " (the XMP packet declares \"" + profile + "\")"), run.text());
        assertTrue(run.text().contains(PACK), run.text());
    }

    /**
     * ZUGFeRD 2.0 named the two profiles by identifiers of its own, which the code lists of
     * the profiles still admit. An invoice that writes one is judged like any other of the
     * profile, as XML and inside a PDF whose XMP names the profile.
     */
    @ParameterizedTest
    @CsvSource({EXTENDED + ", EXTENDED", BASIC + ", BASIC"})
    void theIdentifierOfZugferd20NamesTheSameProfile(String resource, String profile) {
        String xml = Fixtures.text(resource).replace("#urn:factur-x.eu:1p0:",
                "#urn:zugferd.de:2p0:");
        assertTrue(xml.contains("#urn:zugferd.de:2p0:"), resource);
        String file = Fixtures.write(directory, "older.xml",
                xml.getBytes(StandardCharsets.UTF_8));
        String pdf = directory.resolve("older.pdf").toString();

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains(PACK), run.text());
        assertTrue(run.text().endsWith("\nVALID\n"), run.text());
        assertEquals(resource.equals(EXTENDED), run.err().contains("LINE_NOT_COUNTED"),
                run.err());

        Cli.Run rendered = Cli.run("render", file, "--embed", "cii", "--out", pdf);
        assertEquals(ExitCode.SUCCESS, rendered.exitCode(), rendered.err());
        Cli.Run hybrid = Cli.run("validate", pdf);
        assertEquals(ExitCode.SUCCESS, hybrid.exitCode(), hybrid.text() + hybrid.err());
        assertTrue(hybrid.text().contains("Container:        OK"), hybrid.text());
        assertTrue(hybrid.text().contains("Profile:          " + profile
                + " (the XMP packet declares \"" + profile + "\")"), hybrid.text());
    }

    /**
     * An invoice under plain EN 16931 that states a remittance information and no payment
     * means. CII writes the reference outside of the payment means, so the official CII
     * artefacts accept the document; the core model has both in one group whose code is
     * mandatory. The layer lists what the ESJ document lacks and the invoice is valid.
     */
    @Test
    void aLayerDoesNotOverruleACompleteOfficialCheck() throws IOException {
        String file = Fixtures.write(directory, "reference-only.xml", referenceOnly());

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().endsWith("\nVALID\n"), run.text());
        assertTrue(run.text().contains("(pack xrechnung/3.0.2/2026-10-12)"), run.text());
        assertTrue(run.text().contains("Cardinality (L3):          1 note\n"), run.text());
        assertTrue(run.text().contains(
                "ESJ-L3-MISSING-TERM [info, error in an ESJ document] /BG-16"), run.text());
        assertTrue(run.text().contains("BR-49 [warning]"),
                "the native rule warns of what the stricter syntax faults: " + run.text());

        String json = Cli.run("validate", file, "--output", "json").text();
        assertTrue(json.contains("\"verdict\": \"VALID\""), json);
        assertTrue(json.contains("\"ESJ-L3-MISSING-TERM\""), json);

        Path report = directory.resolve("report.html");
        Cli.run("validate", file, "--report", report.toString(), "--report-lang", "en");
        String html = Files.readString(report, StandardCharsets.UTF_8);
        assertTrue(html.contains("error in an ESJ document"), html);
        assertTrue(html.contains("<b>VALID</b>"), html);

        Cli.run("validate", file, "--report", report.toString(), "--report-lang", "de");
        assertTrue(Files.readString(report, StandardCharsets.UTF_8)
                .contains("in einem ESJ-Dokument"), "the German report says it in German");
    }

    /** The same facts as an ESJ document keep the verdict the specification gives them. */
    @Test
    void anEsjDocumentIsStillJudgedByTheLayers() {
        String esj = directory.resolve("reference-only.esj.json").toString();
        Cli.Run converted = Cli.run("convert", Fixtures.write(directory, "reference-only.xml",
                referenceOnly()), "--to", "esj", "--out", esj);
        assertEquals(ExitCode.SUCCESS, converted.exitCode(), converted.err());

        Cli.Run run = Cli.run("validate", esj);

        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("Cardinality (L3):          1 error"), run.text());
    }

    /**
     * The rule asks for the complete official check. Without it the layers are what is left
     * to say something about the document, and their error decides.
     */
    @Test
    void theLayersDecideWhereTheOfficialCheckIsNotComplete() {
        String file = Fixtures.write(directory, "reference-only.xml", referenceOnly());
        String unknown = Fixtures.write(directory, "unknown-profile.xml",
                new String(referenceOnly(), StandardCharsets.UTF_8)
                        .replace("<ram:ID>urn:cen.eu:en16931:2017</ram:ID>",
                                "<ram:ID>urn:cen.eu:en16931:2017#compliant#urn:x</ram:ID>")
                        .getBytes(StandardCharsets.UTF_8));

        for (String[] arguments : new String[][] {
            {"validate", file, "--no-syntax"}, {"validate", unknown}}) {
            Cli.Run run = Cli.run(arguments);
            assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text() + run.err());
            assertTrue(run.text().contains("Cardinality (L3):          1 error"), run.text());
        }
    }

    private static byte[] referenceOnly() {
        String xml = Fixtures.text(BASIC)
                .replace("urn:cen.eu:en16931:2017#compliant#urn:factur-x.eu:1p0:basic",
                        "urn:cen.eu:en16931:2017")
                .replace(CURRENCY, "      <ram:PaymentReference>FX-2027-0043"
                        + "</ram:PaymentReference>\n" + CURRENCY);
        assertTrue(xml.contains("PaymentReference"), "the instance states its currency");
        return xml.getBytes(StandardCharsets.UTF_8);
    }
}

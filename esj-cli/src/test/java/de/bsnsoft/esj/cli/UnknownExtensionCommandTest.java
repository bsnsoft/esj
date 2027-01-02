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

/**
 * An invoice whose BT-24 names an extension of EN 16931 this build has no rules for: every
 * finding against the core model is listed and does not decide, the verdict is
 * {@code INDETERMINATE}, and a pack the caller names judges it strictly.
 *
 * <p>Every document is an instance of the repository with its text replaced, written into a
 * temporary directory.
 */
class UnknownExtensionCommandTest {

    private static final String UBL = "conformance/kosit/business-cases/standard/"
            + "01.01a-INVOICE_ubl.xml";

    private static final String CII = "conformance/kosit/business-cases/standard/"
            + "01.01a-INVOICE_uncefact.xml";

    private static final String ESJ = "examples/standard-invoice.esj.json";

    private static final String XRECHNUNG =
            "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0";

    private static final String FRENCH =
            "urn:cen.eu:en16931:2017#conformant#urn.cpro.gouv.fr:1p0:extended-ctc-fr";

    private static final String INVENTED =
            "urn:cen.eu:en16931:2017#conformant#urn:example.org:some-extension:1.0";

    private static final String UNKNOWN_CIUS =
            "urn:cen.eu:en16931:2017#compliant#urn:example.org:cius:1.0";

    private static final String PACK = "xrechnung/3.0.2/2026-10-12";

    private static final String LINE_ID_END = "</ram:LineID>";

    private static final String OPEN_LINE = "this build has no rules for the extension the"
            + " invoice names in BT-24, so the verdict is open";

    private static final String LAST_LINE = "INDETERMINATE — nothing fatal found; missing from"
            + " the check: profile-rules (no-rules-for-profile). This build has no rules for"
            + " the extension the invoice names in BT-24, so ";

    @TempDir
    private Path directory;

    @Test
    void anElementBeyondTheCoreModelLeavesTheVerdictOpen() {
        String file = write("line-date.xml", ciiWithLineDate(FRENCH));

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("EN 16931 CII Schematron:   1 warning"), run.text());
        assertTrue(run.text().contains("CII-DT-027 [warning, flagged fatal by the artefact]"),
                run.text());
        assertTrue(run.text().contains(OPEN_LINE), run.text());
        assertTrue(run.text().strip().endsWith(LAST_LINE + "1 finding against the core model"
                + " is listed and does not decide"), run.text());
        assertFalse(run.text().contains("levelled by the profile"), run.text());
    }

    @Test
    void theJsonFormSaysSoInAMemberOfItsOwn() {
        String file = write("line-date.xml", ciiWithLineDate(INVENTED));

        Cli.Run run = Cli.run("validate", "--output", "json", file);

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.err());
        String json = run.text();
        assertTrue(json.contains("\"verdict\": \"INDETERMINATE\""), json);
        assertTrue(json.contains("\"coreFindingsOpen\": true"), json);
        assertTrue(json.contains("\"component\": \"profile-rules\""), json);
        assertTrue(json.contains("\"cause\": \"no-rules-for-profile\""), json);
        assertTrue(json.contains("\"severity\": \"warning\",\n        \"flag\": \"fatal\","
                + "\n        \"code\": \"CII-DT-027\""), json);
    }

    /** A pack the caller names is the way to ask strictly for the core model. */
    @Test
    void aNamedPackJudgesEveryEngineStrictly() {
        String line = write("line-date.xml", ciiWithLineDate(FRENCH));
        String total = write("total.xml", ublWithWrongTotal(INVENTED));
        String esj = write("total.esj.json", esjWithWrongTotal(INVENTED));

        for (String file : new String[] {line, total, esj}) {
            Cli.Run run = Cli.run("validate", "--pack", PACK, "--output", "json", file);
            assertEquals(ExitCode.VALIDATION, run.exitCode(), file + run.text());
            assertFalse(run.text().contains("coreFindingsOpen"), run.text());
        }
        Cli.Run text = Cli.run("validate", "--pack", PACK, total);
        assertTrue(text.text().contains("BR-CO-15 [fatal]"), text.text());
        assertTrue(text.text().strip().endsWith("INVALID"), text.text());
    }

    /** Both engines report the wrong total; neither decides. */
    @Test
    void aWrongTotalIsListedByBothEnginesAndDoesNotDecide() {
        String file = write("total.xml", ublWithWrongTotal(INVENTED));

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("BR-CO-15 [warning, flagged fatal by the artefact]"),
                run.text());
        assertTrue(run.text().contains("BR-CO-15 [warning, fatal by the standard]"),
                run.text());
        assertTrue(run.text().contains("(native, pack en16931/1.3.17): 2 warnings"),
                run.text());
        assertTrue(run.text().strip().endsWith(LAST_LINE + "4 findings against the core"
                + " model are listed and do not decide"), run.text());
    }

    /** The structural layers describe the core model too, so over XML they do not decide. */
    @Test
    void aMissingTermTheCoreModelRequiresDoesNotDecide() {
        String text = new String(replace(Fixtures.bytes(UBL), XRECHNUNG, INVENTED),
                StandardCharsets.UTF_8);
        int country = text.indexOf("<cac:Country>");
        int end = text.indexOf("</cac:Country>", country) + "</cac:Country>".length();
        String file = write("no-country.xml", (text.substring(0, country)
                + text.substring(end)).getBytes(StandardCharsets.UTF_8));

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("Cardinality (L3):          1 warning"), run.text());
        assertTrue(run.text().contains("ESJ-L3-MISSING-TERM [warning, error in an ESJ"
                + " document]"), run.text());
        assertTrue(run.text().contains("BR-09 [warning, fatal by the standard]"), run.text());
        assertTrue(run.text().strip().endsWith(LAST_LINE + "3 findings against the core"
                + " model are listed and do not decide"), run.text());
    }

    /** The schema of the syntax stays the floor. */
    @Test
    void aSchemaErrorStaysInvalid() {
        String file = write("schema.xml", replace(ublWithWrongTotal(INVENTED),
                "<cbc:CustomizationID>",
                "<cbc:NoSuchElement>1</cbc:NoSuchElement><cbc:CustomizationID>"));

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text());
    }

    /** A core invoice usage specification may only restrict. */
    @Test
    void anUnknownCiusWithAWrongTotalStaysInvalid() {
        Cli.Run xml = Cli.run("validate", write("cius.xml", ublWithWrongTotal(UNKNOWN_CIUS)));
        Cli.Run esj = Cli.run("validate",
                write("cius.esj.json", esjWithWrongTotal(UNKNOWN_CIUS)));

        assertEquals(ExitCode.VALIDATION, xml.exitCode(), xml.text());
        assertEquals(ExitCode.VALIDATION, esj.exitCode(), esj.text());
        assertFalse(xml.text().contains(OPEN_LINE), xml.text());
    }

    @Test
    void anEsjDocumentWithAWrongTotalLeavesTheVerdictOpen() {
        String file = write("total.esj.json", esjWithWrongTotal(INVENTED));

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("BR-CO-15 [warning, fatal by the standard]"),
                run.text());
        assertTrue(run.text().contains("    " + OPEN_LINE), "under the written CII: "
                + run.text());
        assertTrue(run.text().strip().endsWith(LAST_LINE + "4 findings against the core"
                + " model are listed and do not decide"), run.text());
    }

    /**
     * The layers of an ESJ input decide whatever it names (specification, section 9.5), and
     * an ESJ document that names such an extension and breaks nothing is never valid.
     */
    @Test
    void anEsjDocumentIsStillJudgedByItsLayersAndNeverValid() {
        String broken = write("broken.esj.json", replace(esj(INVENTED),
                "\"/BG-22/BT-112\": \"2915.5\"", "\"/BG-22/BT-112\": \"2915.50\""));
        String sound = write("sound.esj.json", esj(INVENTED));

        Cli.Run rejected = Cli.run("validate", broken);
        Cli.Run open = Cli.run("validate", "--output", "json", sound);

        assertEquals(ExitCode.VALIDATION, rejected.exitCode(), rejected.text());
        assertEquals(ExitCode.INDETERMINATE, open.exitCode(), open.text());
        assertTrue(open.text().contains("\"cause\": \"no-rules-for-profile\""), open.text());
    }

    @Test
    void aContainerWithSuchAnInvoiceIsSoundAndTheInvoiceOpen() {
        byte[] hybrid = TestPdfs.facturX(TestPdfs.FACTUR_X,
                ciiWithWrongTotal(INVENTED), "EN 16931");
        String file = write("hybrid.pdf", hybrid);

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("Container:        OK"), run.text());
        assertTrue(run.text().contains("Invoice:          INDETERMINATE"), run.text());
        assertTrue(run.text().contains(OPEN_LINE), run.text());
    }

    @Test
    void theReportSaysItInBothLanguages() throws IOException {
        String file = write("total.xml", ublWithWrongTotal(INVENTED));
        Path english = directory.resolve("report-en.html");
        Path german = directory.resolve("report-de.html");

        Cli.Run en = Cli.run("validate", file, "--report", english.toString(),
                "--report-lang", "en");
        Cli.Run de = Cli.run("validate", file, "--report", german.toString(),
                "--report-lang", "de");

        assertEquals(ExitCode.INDETERMINATE, en.exitCode(), en.err());
        assertEquals(ExitCode.INDETERMINATE, de.exitCode(), de.err());
        String englishPage = Files.readString(english);
        String germanPage = Files.readString(german);
        assertTrue(englishPage.contains("This build has no rules for the extension the invoice"
                + " names in BT-24, so the verdict is open. Findings against the core model"
                + " that are listed and do not decide: 4"), englishPage);
        assertTrue(englishPage.contains("BR-CO-15 [warning, fatal by the standard]"),
                englishPage);
        assertTrue(germanPage.contains("Für die Erweiterung, die die Rechnung in BT-24 nennt,"
                + " hat dieses Programm keine Regeln, deshalb bleibt das Urteil offen."),
                germanPage);
        assertTrue(germanPage.contains("BR-CO-15 [warning, fatal nach der Norm]"), germanPage);
        assertFalse(englishPage.contains("levelled by the profile"), englishPage);
    }

    @Test
    void theViewSaysItBesideTheVerdict() throws IOException {
        String file = write("total.xml", ublWithWrongTotal(INVENTED));
        Path view = directory.resolve("view");

        Cli.Run run = Cli.run("view", file, "--report", "--lang", "en", "--out",
                view.toString());

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.err());
        String page = Files.readString(view.resolve("index.html"));
        assertTrue(page.contains("<h1 id=\"answer\">Check 1 point</h1>\n<p class=\"s pt\">Unknown"
                + " extension</p>"), page);
        assertTrue(page.contains("This build has no rules for the extension the invoice names"
                + " in BT-24, so the verdict is open."), "the technical report says why: " + page);
    }

    /** The extensions this build carries rules for are judged by them, as before. */
    @Test
    void aKnownExtensionIsJudgedAsBefore() {
        Cli.Run extended = Cli.run("validate",
                Fixtures.file(directory, "conformance/factur-x/extended-wrong-sum.xml"));
        Cli.Run xrechnung = Cli.run("validate", Fixtures.file(directory,
                "conformance/kosit/business-cases/extension/04.01a-INVOICE_ubl.xml"));

        assertEquals(ExitCode.VALIDATION, extended.exitCode(), extended.text());
        assertEquals(ExitCode.SUCCESS, xrechnung.exitCode(), xrechnung.text());
        assertFalse(extended.text().contains(OPEN_LINE), extended.text());
    }

    private String write(String name, byte[] content) {
        return Fixtures.write(directory, name, content);
    }

    private static byte[] ciiWithLineDate(String profile) {
        String text = new String(replace(Fixtures.bytes(CII), XRECHNUNG, profile),
                StandardCharsets.UTF_8);
        int order = text.indexOf("<ram:BuyerOrderReferencedDocument>");
        int end = text.indexOf(LINE_ID_END, order) + LINE_ID_END.length();
        return (text.substring(0, end) + "<ram:FormattedIssueDateTime>"
                + "<qdt:DateTimeString format=\"102\">20260101</qdt:DateTimeString>"
                + "</ram:FormattedIssueDateTime>" + text.substring(end))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] ciiWithWrongTotal(String profile) {
        return replace(replace(Fixtures.bytes(CII), XRECHNUNG, profile),
                "<ram:GrandTotalAmount>336.9</ram:GrandTotalAmount>",
                "<ram:GrandTotalAmount>400.00</ram:GrandTotalAmount>");
    }

    private static byte[] ublWithWrongTotal(String profile) {
        return replace(replace(Fixtures.bytes(UBL), XRECHNUNG, profile),
                "<cbc:TaxInclusiveAmount currencyID=\"EUR\">336.9<",
                "<cbc:TaxInclusiveAmount currencyID=\"EUR\">400.00<");
    }

    private static byte[] esj(String profile) {
        String text = Fixtures.text(ESJ);
        return text.replaceFirst("\"/BG-2/BT-24\": \"[^\"]*\"",
                "\"/BG-2/BT-24\": \"" + profile + "\"").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] esjWithWrongTotal(String profile) {
        return replace(esj(profile), "\"/BG-22/BT-112\": \"2915.5\"",
                "\"/BG-22/BT-112\": \"999\"");
    }

    private static byte[] replace(byte[] document, String from, String to) {
        String text = new String(document, StandardCharsets.UTF_8);
        if (!text.contains(from)) {
            throw new IllegalArgumentException("the document does not contain " + from);
        }
        return text.replace(from, to).getBytes(StandardCharsets.UTF_8);
    }
}

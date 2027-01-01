package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code esj validate} with known defects of published rules, with {@code --as-published}
 * and {@code --schema-only}, and the two lines about the core model and the profile.
 *
 * <p>Every document is an instance of the repository with its text replaced, written into a
 * temporary directory.
 */
class VerdictFactsCommandTest {

    private static final String UBL = "conformance/kosit/business-cases/standard/"
            + "01.01a-INVOICE_ubl.xml";

    private static final String CII = "conformance/kosit/business-cases/standard/"
            + "01.01a-INVOICE_uncefact.xml";

    private static final String ESJ = "examples/standard-invoice.esj.json";

    private static final String XRECHNUNG =
            "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0";

    private static final String FRENCH =
            "urn:cen.eu:en16931:2017#conformant#urn.cpro.gouv.fr:1p0:extended-ctc-fr";

    private static final String EXTENDED =
            "urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended";

    private static final String PEPPOL =
            "urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0";

    private static final String DEFECT = "The published rule is wrong here: ";

    @TempDir
    private Path directory;

    @Test
    void aGreekIdentifierIsValidWithAWarningThatNamesTheIssue() {
        for (String file : new String[] {write("el.xml", greekUbl()),
                write("el-cii.xml", greekCii())}) {
            Cli.Run run = Cli.run("validate", file);

            assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
            assertTrue(run.text().contains("BR-CO-09 [warning, flagged fatal by the artefact]"),
                    run.text());
            assertTrue(run.text().contains(DEFECT), run.text());
            assertTrue(run.text().contains("/issues/532). A validator that runs it unchanged"
                    + " refuses this invoice."), run.text());
            assertTrue(run.text().strip().endsWith("VALID"), run.text());
        }
    }

    @Test
    void asPublishedGivesTheArtefactsVerdict() {
        Cli.Run run = Cli.run("validate", "--as-published", write("el.xml", greekUbl()));

        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text());
        assertTrue(run.text().contains("BR-CO-09 [fatal]"), run.text());
        assertTrue(run.text().contains(DEFECT), "the match is still named: " + run.text());
        assertTrue(run.text().strip().endsWith("INVALID"), run.text());
    }

    @Test
    void anotherWrongIdentifierBesideAGreekOneStaysInvalid() {
        String text = new String(greekUbl(), StandardCharsets.UTF_8);
        int buyer = text.indexOf("[Buyer identifier]");
        int at = text.indexOf("<cac:PartyLegalEntity>", buyer);
        String file = write("el-qq.xml", (text.substring(0, at)
                + "<cac:PartyTaxScheme><cbc:CompanyID>QQ123456789</cbc:CompanyID>"
                + "<cac:TaxScheme><cbc:ID>VAT</cbc:ID></cac:TaxScheme></cac:PartyTaxScheme>"
                + text.substring(at)).getBytes(StandardCharsets.UTF_8));

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text());
        assertTrue(run.text().contains("BR-CO-09 [fatal]"), run.text());
        assertTrue(run.text().contains("BR-CO-09 [warning, flagged fatal by the artefact]"),
                run.text());
    }

    @Test
    void theJsonFindingCarriesTheDefect() {
        Cli.Run run = Cli.run("validate", "--output", "json", write("el.xml", greekCii()));

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(run.text().contains("\"knownDefect\": {\n          \"issue\": \"https://github"
                + ".com/ConnectingEurope/eInvoicing-EN16931/issues/532\""), run.text());
    }

    @Test
    void anIgicRateOfZeroIsValidInCii() {
        Cli.Run run = Cli.run("validate", write("igic.xml", igic()));

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text());
        assertEquals(4, count(run.text(), DEFECT), run.text());
        Cli.Run earlier = Cli.run("validate", "--pack", "xrechnung/3.0.2/2026-08-31",
                write("igic.xml", igic()));
        assertEquals(ExitCode.SUCCESS, earlier.exitCode(), earlier.text());
        assertTrue(earlier.text().contains("BR-AF-05 [warning"), earlier.text());
    }

    @Test
    void schemaOnlyRunsTheSchemaAndLeavesTheVerdictOpen() {
        Cli.Run run = Cli.run("validate", "--schema-only", Fixtures.file(directory, UBL));

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text());
        assertTrue(run.text().contains("UBL 2.1 XSD:               OK"), run.text());
        assertTrue(run.text().contains("EN 16931 UBL Schematron:   skipped: the caller asked"
                + " for the schema alone (--schema-only)"), run.text());
        assertTrue(run.text().strip().endsWith("missing from the check: profile-rules"
                + " (skipped-by-caller)"), run.text());
    }

    @Test
    void schemaOnlyFindsASchemaError() {
        String file = write("schema.xml", replace(Fixtures.bytes(UBL), "<cbc:CustomizationID>",
                "<cbc:NoSuchElement>1</cbc:NoSuchElement><cbc:CustomizationID>"));

        Cli.Run run = Cli.run("validate", "--schema-only", file);

        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text());
        assertTrue(run.text().contains("UBL 2.1 XSD:               1 error"), run.text());
    }

    @Test
    void schemaOnlyOverAnEsjDocumentRunsTheSchemaOfTheWrittenXml() {
        Cli.Run run = Cli.run("validate", "--schema-only", "--output", "json",
                Fixtures.file(directory, ESJ));

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text());
        assertTrue(run.text().contains("\"cause\": \"skipped-by-caller\""), run.text());
        assertTrue(run.text().contains("\"profile-rules\""), run.text());
    }

    @Test
    void schemaOnlyAndNoSyntaxExcludeEachOther() {
        Cli.Run run = Cli.run("validate", "--schema-only", "--no-syntax", Fixtures.file(directory, UBL));

        assertEquals(ExitCode.INPUT, run.exitCode());
        assertTrue(run.err().contains("--schema-only and --no-syntax exclude each other"),
                run.err());
    }

    @Test
    void extendedUsingAnAdditionalFieldMeetsBoth() {
        Cli.Run run = Cli.run("validate", write("extended.xml",
                ciiWithLineDate(EXTENDED)));

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text());
        assertFacts(run, "met", "met — Factur-X 1.10 EXTENDED (" + EXTENDED + ")");
    }

    @Test
    void extendedRelaxingARuleOfTheCoreModelIsNoFault() {
        Cli.Run run = Cli.run("validate", Fixtures.file(directory, "conformance/factur-x/"
                + "extended-sub-lines.xml"));

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text());
        assertFacts(run, "not all met; the profile allows what differs",
                "met — Factur-X 1.10 EXTENDED (" + EXTENDED + ")");
        Cli.Run json = Cli.run("validate", "--output", "json", Fixtures.file(directory, 
                "conformance/factur-x/extended-sub-lines.xml"));
        assertTrue(json.text().contains("\"conformance\": {\n    \"core\": \"violated\",\n"
                + "    \"profile\": {\n      \"id\": \"" + EXTENDED + "\",\n      \"name\":"
                + " \"Factur-X 1.10 EXTENDED\",\n      \"status\": \"met\"\n    }\n  },\n"
                + "  \"verdict\": \"VALID\""), json.text());
    }

    @Test
    void xrechnungWithoutBt10MeetsTheCoreModelAndViolatesItsProfile() {
        String file = write("no-bt10.xml", Fixtures.text(UBL)
                .replaceFirst("<cbc:BuyerReference>[^<]*</cbc:BuyerReference>", "")
                .getBytes(StandardCharsets.UTF_8));

        Cli.Run run = Cli.run("validate", file);

        assertEquals(ExitCode.VALIDATION, run.exitCode(), run.text());
        assertFacts(run, "met", "violated — XRechnung 3.0 (" + XRECHNUNG + ")");
    }

    @Test
    void anUnknownExtensionWithSoundCoreRulesLeavesTheProfileUndecided() {
        Cli.Run run = Cli.run("validate", write("french.xml",
                replace(Fixtures.bytes(CII), XRECHNUNG, FRENCH)));

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text());
        assertFacts(run, "met", "not decided — " + FRENCH);
    }

    @Test
    void peppolWithoutItsPackLeavesTheProfileUndecided() {
        Cli.Run run = Cli.run("validate", write("peppol.xml",
                replace(Fixtures.bytes(UBL), XRECHNUNG, PEPPOL)));

        assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text());
        assertFacts(run, "met", "not decided — " + PEPPOL);
    }

    @Test
    void anInvoiceNamingEn16931AloneHasNoProfile() {
        Cli.Run run = Cli.run("validate", write("core.xml",
                replace(Fixtures.bytes(UBL), XRECHNUNG, "urn:cen.eu:en16931:2017")));

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text());
        assertFacts(run, "met", "none; the invoice names EN 16931 alone");
        assertTrue(run.text().contains("the profile names EN 16931 alone: the EN 16931"
                + " artefacts ran, and they hold all of its rules"), run.text());
    }

    /** The note for a specification without rules is right for both kinds of it. */
    @Test
    void theNoteForAMissingSpecificationNamesNeitherKind() {
        for (String profile : new String[] {FRENCH,
                "urn:cen.eu:en16931:2017#compliant#urn:example.org:cius:1.0"}) {
            Cli.Run run = Cli.run("validate", write("spec.xml",
                    replace(Fixtures.bytes(UBL), XRECHNUNG, profile)));

            assertTrue(run.text().contains("this pack has no rules for the specification the"
                    + " profile names beyond EN 16931"), run.text());
            assertFalse(run.text().contains("CIUS"), run.text());
        }
    }

    /** The rows over the written XML of an ESJ document stand under their heading. */
    @Test
    void theWrittenRowsAreIndentedUnderTheirHeading() {
        Cli.Run run = Cli.run("validate", Fixtures.file(directory, ESJ));

        assertTrue(run.text().contains("  official artefacts over the written CII:\n"
                + "    CII D16B XSD:              OK\n"
                + "    EN 16931 CII Schematron:   OK\n"), run.text());
    }

    private static void assertFacts(Cli.Run run, String core, String profile) {
        String text = run.text();
        assertTrue(text.contains("\nEN 16931 core rules:       " + core + "\n"
                + "Profile rules:             " + profile + "\n\n"), text);
    }

    private String write(String name, byte[] content) {
        return Fixtures.write(directory, name, content);
    }

    private static byte[] greekUbl() {
        return replace(Fixtures.bytes(UBL), "<cbc:CompanyID>DE 123456789",
                "<cbc:CompanyID>EL123456789");
    }

    private static byte[] greekCii() {
        return replace(Fixtures.bytes(CII), "schemeID=\"VA\">DE 123456789",
                "schemeID=\"VA\">EL123456789");
    }

    /** The CII instance with every rate at IGIC zero, and a document allowance and charge. */
    private static byte[] igic() {
        String text = Fixtures.text(CII)
                .replace("<ram:CategoryCode>S</ram:CategoryCode>",
                        "<ram:CategoryCode>L</ram:CategoryCode>")
                .replace("<ram:RateApplicablePercent>7</ram:RateApplicablePercent>",
                        "<ram:RateApplicablePercent>0</ram:RateApplicablePercent>");
        text = swap(text, "<ram:CalculatedAmount>22.04</ram:CalculatedAmount>",
                "<ram:CalculatedAmount>0</ram:CalculatedAmount>");
        text = swap(text, "<ram:BasisAmount>314.86</ram:BasisAmount>",
                "<ram:BasisAmount>319.86</ram:BasisAmount>");
        text = swap(text, "<ram:SpecifiedTradePaymentTerms>",
                allowanceCharge(false, "5") + allowanceCharge(true, "10")
                        + "<ram:SpecifiedTradePaymentTerms>");
        text = swap(text, "<ram:TaxBasisTotalAmount>314.86</ram:TaxBasisTotalAmount>",
                "<ram:ChargeTotalAmount>10</ram:ChargeTotalAmount>"
                        + "<ram:AllowanceTotalAmount>5</ram:AllowanceTotalAmount>"
                        + "<ram:TaxBasisTotalAmount>319.86</ram:TaxBasisTotalAmount>");
        text = swap(text, "<ram:TaxTotalAmount currencyID=\"EUR\">22.04</ram:TaxTotalAmount>",
                "<ram:TaxTotalAmount currencyID=\"EUR\">0</ram:TaxTotalAmount>");
        text = swap(text, "<ram:GrandTotalAmount>336.9</ram:GrandTotalAmount>",
                "<ram:GrandTotalAmount>319.86</ram:GrandTotalAmount>");
        text = swap(text, "<ram:DuePayableAmount>336.9</ram:DuePayableAmount>",
                "<ram:DuePayableAmount>319.86</ram:DuePayableAmount>");
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String allowanceCharge(boolean charge, String amount) {
        return "<ram:SpecifiedTradeAllowanceCharge><ram:ChargeIndicator><udt:Indicator>"
                + charge + "</udt:Indicator></ram:ChargeIndicator><ram:ActualAmount>" + amount
                + "</ram:ActualAmount><ram:Reason>" + (charge ? "Fracht" : "Rabatt")
                + "</ram:Reason><ram:CategoryTradeTax><ram:TypeCode>VAT</ram:TypeCode>"
                + "<ram:CategoryCode>L</ram:CategoryCode>"
                + "<ram:RateApplicablePercent>0</ram:RateApplicablePercent>"
                + "</ram:CategoryTradeTax></ram:SpecifiedTradeAllowanceCharge>";
    }

    private static byte[] ciiWithLineDate(String profile) {
        String text = new String(replace(Fixtures.bytes(CII), XRECHNUNG, profile),
                StandardCharsets.UTF_8);
        int order = text.indexOf("<ram:BuyerOrderReferencedDocument>");
        int end = text.indexOf("</ram:LineID>", order) + "</ram:LineID>".length();
        return (text.substring(0, end) + "<ram:FormattedIssueDateTime>"
                + "<qdt:DateTimeString format=\"102\">20260101</qdt:DateTimeString>"
                + "</ram:FormattedIssueDateTime>" + text.substring(end))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static int count(String text, String part) {
        return text.split(Pattern.quote(part), -1).length - 1;
    }

    private static String swap(String text, String from, String to) {
        if (!text.contains(from)) {
            throw new IllegalArgumentException("the document does not contain " + from);
        }
        return text.replace(from, to);
    }

    private static byte[] replace(byte[] document, String from, String to) {
        return swap(new String(document, StandardCharsets.UTF_8), from, to)
                .getBytes(StandardCharsets.UTF_8);
    }
}

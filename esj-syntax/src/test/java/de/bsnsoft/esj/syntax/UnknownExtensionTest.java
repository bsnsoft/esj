package de.bsnsoft.esj.syntax;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.validate.ValidationStatus;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * An invoice whose BT-24 names an extension of EN 16931 that no bundled pack carries rules
 * for: the rule sets of the core model still run over it, and what they find is reported
 * and does not decide.
 *
 * <p>Every document here is an instance of the corpus with its text replaced; nothing else
 * is read.
 */
class UnknownExtensionTest {

    private static final String UBL = "business-cases/standard/01.01a-INVOICE_ubl.xml";

    private static final String CII = "business-cases/standard/01.01a-INVOICE_uncefact.xml";

    /** The profile both instances name, replaced in every test. */
    private static final String XRECHNUNG =
            "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0";

    /** An extension of a national administration this build carries no rules for. */
    private static final String FRENCH =
            "urn:cen.eu:en16931:2017#conformant#urn.cpro.gouv.fr:1p0:extended-ctc-fr";

    /** An extension that exists nowhere. */
    private static final String INVENTED =
            "urn:cen.eu:en16931:2017#conformant#urn:example.org:some-extension:1.0";

    /** A core invoice usage specification this build carries no rules for. */
    private static final String UNKNOWN_CIUS =
            "urn:cen.eu:en16931:2017#compliant#urn:example.org:cius:1.0";

    /** A specification that restricts the core model and then extends what it restricted. */
    private static final String MIXED = "urn:cen.eu:en16931:2017#compliant#urn:example.org:x"
            + "#conformant#urn:example.org:y";

    private static final String PACK = "xrechnung/3.0.2/2026-10-12";

    /** An element EXTENDED allows in a line that the CEN rules of CII refuse. */
    private static final String LINE_ORDER = "<ram:BuyerOrderReferencedDocument>";

    private static final String FORMATTED_DATE = "<ram:FormattedIssueDateTime>"
            + "<qdt:DateTimeString format=\"102\">20260101</qdt:DateTimeString>"
            + "</ram:FormattedIssueDateTime>";

    /** The element after which {@link #FORMATTED_DATE} stands in the schema. */
    private static final String LINE_ID_END = "</ram:LineID>";

    @ParameterizedTest
    @ValueSource(strings = {FRENCH, INVENTED, MIXED})
    void anElementBeyondTheCoreModelIsReportedAndDoesNotDecide(String extension) {
        SyntaxReport report = SyntaxValidator.validate(ciiWithLineDate(extension));

        assertEquals(ValidationStatus.INDETERMINATE, report.verdict(), report.toString());
        assertTrue(report.coreFindingsOpen());
        assertTrue(report.profileRulesMissing());
        assertTrue(report.fatal().isEmpty(), report.fatal().toString());
        SyntaxFinding date = finding(report, "CII-DT-027");
        assertEquals(Severity.WARNING, date.severity(),
                "nobody here knows whether the extension allows it");
        assertEquals(Severity.ERROR, date.flag(), "the artefact's own level stays visible");
    }

    @Test
    void aWrongTotalOfAUblInvoiceIsReportedAndDoesNotDecide() {
        SyntaxReport report = SyntaxValidator.validate(ublWithWrongTotal(INVENTED));

        assertEquals(ValidationStatus.INDETERMINATE, report.verdict());
        assertTrue(report.coreFindingsOpen());
        SyntaxFinding total = finding(report, "BR-CO-15");
        assertEquals(Severity.WARNING, total.severity());
        assertEquals(Severity.ERROR, total.flag());
    }

    /** A pack the caller names is a request to be judged by its rules. */
    @Test
    void aNamedPackJudgesByTheCoreRules() {
        SyntaxOptions strict = SyntaxOptions.defaults().withPack(Packs.bundled(PACK));

        SyntaxReport cii = SyntaxValidator.validate(ciiWithLineDate(FRENCH), strict);
        SyntaxReport ubl = SyntaxValidator.validate(ublWithWrongTotal(INVENTED), strict);

        assertEquals(ValidationStatus.INVALID, cii.verdict());
        assertFalse(cii.coreFindingsOpen());
        assertEquals(Severity.ERROR, finding(cii, "CII-DT-027").severity());
        assertEquals(ValidationStatus.INVALID, ubl.verdict());
        assertEquals(Severity.ERROR, finding(ubl, "BR-CO-15").severity());
    }

    /** A core invoice usage specification may only restrict, so a violated rule is a defect. */
    @Test
    void anUnknownCiusWithAViolatedCoreRuleStaysInvalid() {
        SyntaxReport violated = SyntaxValidator.validate(ublWithWrongTotal(UNKNOWN_CIUS));
        SyntaxReport sound = SyntaxValidator.validate(
                replace(Corpus.instance(UBL), XRECHNUNG, UNKNOWN_CIUS));

        assertEquals(ValidationStatus.INVALID, violated.verdict());
        assertFalse(violated.coreFindingsOpen());
        assertEquals(Severity.ERROR, finding(violated, "BR-CO-15").severity());
        assertEquals(ValidationStatus.INDETERMINATE, sound.verdict());
        assertFalse(sound.coreFindingsOpen());
    }

    /** The schema of the syntax stays the floor for every document. */
    @Test
    void aSchemaErrorStaysInvalid() {
        byte[] invalid = replace(ublWithWrongTotal(INVENTED), "<cbc:CustomizationID>",
                "<cbc:NoSuchElement>1</cbc:NoSuchElement><cbc:CustomizationID>");

        SyntaxReport report = SyntaxValidator.validate(invalid);

        assertEquals(ValidationStatus.INVALID, report.verdict());
        assertTrue(report.coreFindingsOpen());
        assertFalse(report.findings(Engine.XSD).isEmpty());
        assertTrue(report.findings(Engine.SCHEMATRON).isEmpty(),
                "the rules do not run over a document that fails its schema");
    }

    /** XML that does not parse has no profile to open anything. */
    @Test
    void xmlThatDoesNotParseStaysInvalid() {
        byte[] broken = replace(ciiWithLineDate(FRENCH), LINE_ID_END, "</ram:LineId>");

        SyntaxReport report = SyntaxValidator.validate(broken);

        assertEquals(ValidationStatus.INVALID, report.verdict());
        assertFalse(report.coreFindingsOpen());
    }

    /** Another edition binds another release of the syntax, so its schema does not decide. */
    @Test
    void anotherEditionLeavesTheSchemaOpenToo() {
        byte[] unknownElement = replace(ublWithWrongTotal("urn:cen.eu:en16931:2026"),
                "<cbc:CustomizationID>",
                "<cbc:NoSuchElement>1</cbc:NoSuchElement><cbc:CustomizationID>");

        SyntaxReport report = SyntaxValidator.validate(unknownElement);
        SyntaxReport strict = SyntaxValidator.validate(unknownElement,
                SyntaxOptions.defaults().withPack(Packs.bundled(PACK)));

        assertEquals(ValidationStatus.INDETERMINATE, report.verdict());
        assertTrue(report.coreFindingsOpen());
        SyntaxFinding schema = report.findings(Engine.XSD).get(0);
        assertEquals(Severity.WARNING, schema.severity());
        assertEquals(Severity.ERROR, schema.flag());
        assertEquals(ValidationStatus.INVALID, strict.verdict());
    }

    @Test
    void theDefinitionOfAnotherEditionAsksForTheYear() {
        assertTrue(Packs.select(InvoiceSyntax.CII, "urn:cen.eu:en16931:2026").unknownEdition());
        assertTrue(Packs.select(InvoiceSyntax.UBL_INVOICE,
                "urn:cen.eu:en16931:2026#conformant#urn:example.org:x").unknownEdition());
        assertFalse(Packs.select(InvoiceSyntax.CII, FRENCH).unknownEdition());
        assertFalse(Packs.select(InvoiceSyntax.CII, "urn:cen.eu:en16931:2017")
                .unknownEdition());
        assertFalse(Packs.select(InvoiceSyntax.CII, "").unknownEdition());
    }

    @Test
    void theDefinitionAsksForAConformantSegmentAndForRulesNobodyHolds() {
        assertTrue(Packs.select(InvoiceSyntax.CII, FRENCH).unknownExtension());
        assertTrue(Packs.select(InvoiceSyntax.UBL_INVOICE, INVENTED).unknownExtension());
        assertTrue(Packs.select(InvoiceSyntax.CII, MIXED).unknownExtension());
        assertFalse(Packs.select(InvoiceSyntax.CII, UNKNOWN_CIUS).unknownExtension());
        assertFalse(Packs.select(InvoiceSyntax.CII, "urn:cen.eu:en16931:2017")
                .unknownExtension());
        assertFalse(Packs.select(InvoiceSyntax.CII, "urn:example.org:own:1")
                .unknownExtension(), "an identifier that does not name EN 16931");
    }

    /**
     * The extensions this build carries rules for are judged by them, as before: EXTENDED of
     * Factur-X and ZUGFeRD, which is written in CII alone, and the extension of XRechnung in
     * both syntaxes.
     */
    @ParameterizedTest
    @ValueSource(strings = {
        "urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended",
        "urn:cen.eu:en16931:2017#conformant#urn:zugferd.de:2p0:extended",
        XRECHNUNG + "#conformant#urn:xeinkauf.de:kosit:extension:xrechnung_3.0"})
    void aKnownExtensionIsNoUnknownOne(String extension) {
        assertFalse(Packs.select(InvoiceSyntax.CII, extension).unknownExtension());
        assertEquals(extension.contains("xeinkauf"),
                !Packs.select(InvoiceSyntax.UBL_INVOICE, extension).unknownExtension(),
                "no pack of this build carries rules for EXTENDED written in UBL");
    }

    @Test
    void aWrongSumOfExtendedStaysInvalid() {
        SyntaxReport report = SyntaxValidator.validate(
                Corpus.bytes("/conformance/factur-x/extended-wrong-sum.xml"));

        assertEquals(ValidationStatus.INVALID, report.verdict());
        assertFalse(report.coreFindingsOpen());
    }

    private static byte[] ciiWithLineDate(String profile) {
        byte[] cii = replace(Corpus.instance(CII), XRECHNUNG, profile);
        String text = new String(cii, StandardCharsets.UTF_8);
        int order = text.indexOf(LINE_ORDER);
        int end = text.indexOf(LINE_ID_END, order) + LINE_ID_END.length();
        return (text.substring(0, end) + FORMATTED_DATE + text.substring(end))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] ublWithWrongTotal(String profile) {
        return replace(replace(Corpus.instance(UBL), XRECHNUNG, profile),
                "<cbc:TaxInclusiveAmount currencyID=\"EUR\">336.9<",
                "<cbc:TaxInclusiveAmount currencyID=\"EUR\">400.00<");
    }

    private static byte[] replace(byte[] document, String from, String to) {
        String text = new String(document, StandardCharsets.UTF_8);
        if (!text.contains(from)) {
            throw new IllegalArgumentException("the document does not contain " + from);
        }
        return text.replace(from, to).getBytes(StandardCharsets.UTF_8);
    }

    private static SyntaxFinding finding(SyntaxReport report, String code) {
        return report.findings().stream().filter(finding -> finding.code().equals(code))
                .findFirst().orElseThrow(() -> new AssertionError("no " + code + " in "
                        + report.findings()));
    }
}

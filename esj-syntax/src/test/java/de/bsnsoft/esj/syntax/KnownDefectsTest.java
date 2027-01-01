package de.bsnsoft.esj.syntax;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.validate.ValidationStatus;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.sf.saxon.s9api.XdmNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Known defects of published rules: a fatal finding a pack names as a defect of the
 * artefact is levelled to a warning where the defect's condition holds at the finding's
 * own node, and nowhere else.
 *
 * <p>Every document here is an instance of the corpus with its text replaced.
 */
class KnownDefectsTest {

    private static final String UBL = "business-cases/standard/01.01a-INVOICE_ubl.xml";

    private static final String CII = "business-cases/standard/01.01a-INVOICE_uncefact.xml";

    /** The pack with CEN 1.3.17. */
    private static final String NEWEST = "xrechnung/3.0.2/2026-10-12";

    /** The pack with CEN 1.3.16. */
    private static final String EARLIER = "xrechnung/3.0.2/2026-08-31";

    private static final String GERMAN = "DE 123456789";

    private static final String GREEK = "EL123456789";

    /**
     * One document for each entry of every bundled pack, keyed by pack, component and rule.
     * The test {@link #everyEntryIsStillReportedByItsArtefact} fails for an entry with no
     * document here, and for an entry its artefact no longer reports.
     */
    private static final Map<String, byte[]> WITNESSES = Map.of(
            NEWEST + " en16931-ubl-schematron BR-CO-09", greekUbl(),
            NEWEST + " en16931-cii-schematron BR-CO-09", greekCii(),
            NEWEST + " en16931-cii-schematron BR-IP-05", igic(),
            NEWEST + " en16931-cii-schematron BR-IP-06", igic(),
            NEWEST + " en16931-cii-schematron BR-IP-07", igic(),
            EARLIER + " en16931-cii-schematron BR-AF-05", igic(),
            EARLIER + " en16931-cii-schematron BR-AF-06", igic(),
            EARLIER + " en16931-cii-schematron BR-AF-07", igic());

    @Test
    void aGreekIdentifierInUblIsAWarningAndTheInvoiceValid() {
        SyntaxReport report = SyntaxValidator.validate(greekUbl(), in(NEWEST));

        assertEquals(ValidationStatus.VALID, report.verdict(), report.toString());
        SyntaxFinding finding = only(report, "BR-CO-09");
        assertEquals(Severity.WARNING, finding.severity());
        assertEquals(Severity.ERROR, finding.flag(), "the artefact's own level stays visible");
        KnownDefect defect = report.knownDefect(finding).orElseThrow();
        assertTrue(defect.issue().endsWith("/issues/532"), defect.issue());
        assertEquals(1, report.knownDefects().size());
        assertTrue(defect.sentences().contains(defect.issue()));
    }

    @Test
    void aGreekIdentifierInCiiIsAWarningAndTheInvoiceValid() {
        SyntaxReport report = SyntaxValidator.validate(greekCii(), in(NEWEST));

        assertEquals(ValidationStatus.VALID, report.verdict(), report.toString());
        SyntaxFinding finding = only(report, "BR-CO-09");
        assertEquals(Severity.WARNING, finding.severity());
        assertEquals(Severity.ERROR, finding.flag());
        assertTrue(report.knownDefect(finding).isPresent());
    }

    /** The default pack is the newest one, so no option is needed for the answer. */
    @Test
    void theDefaultPackKnowsTheDefectToo() {
        assertEquals(ValidationStatus.VALID, SyntaxValidator.validate(greekUbl()).verdict());
        assertEquals(ValidationStatus.VALID, SyntaxValidator.validate(greekCii()).verdict());
    }

    @Test
    void anIgicRateOfZeroInCiiIsAWarningAndTheInvoiceValid() {
        for (String pack : List.of(NEWEST, EARLIER)) {
            SyntaxReport report = SyntaxValidator.validate(igic(), in(pack));

            assertEquals(ValidationStatus.VALID, report.verdict(), pack + " " + report);
            assertTrue(report.fatal().isEmpty(), report.fatal().toString());
            assertEquals(4, report.knownDefects().size(), pack + " " + report.knownDefects());
            for (KnownDefectFinding known : report.knownDefects()) {
                assertEquals(Severity.WARNING, known.finding().severity());
                assertEquals(Severity.ERROR, known.finding().flag());
                assertTrue(known.defect().issue().endsWith("/issues/533"));
            }
        }
    }

    /** Another violation of the same rule is no defect of the artefact. */
    @Test
    void anotherWrongIdentifierBesideAGreekOneStaysFatal() {
        byte[] ubl = insertBefore(greekUbl(), "<cac:PartyLegalEntity>", "[Buyer identifier]",
                "<cac:PartyTaxScheme><cbc:CompanyID>QQ123456789</cbc:CompanyID>"
                        + "<cac:TaxScheme><cbc:ID>VAT</cbc:ID></cac:TaxScheme>"
                        + "</cac:PartyTaxScheme>");

        SyntaxReport report = SyntaxValidator.validate(ubl, in(NEWEST));

        assertEquals(ValidationStatus.INVALID, report.verdict());
        List<SyntaxFinding> findings = all(report, "BR-CO-09");
        assertEquals(2, findings.size(), findings.toString());
        assertEquals(1, report.fatal().size(), report.fatal().toString());
        assertTrue(report.fatal().get(0).location().contains("AccountingCustomerParty"),
                report.fatal().get(0).location());
        assertEquals(1, report.knownDefects().size());
    }

    @Test
    void anotherWrongIdentifierBesideAGreekOneStaysFatalInCii() {
        byte[] cii = insertBefore(greekCii(), "</ram:BuyerTradeParty>", "[Buyer name]",
                "<ram:SpecifiedTaxRegistration><ram:ID schemeID=\"VA\">QQ123456789</ram:ID>"
                        + "</ram:SpecifiedTaxRegistration>");

        SyntaxReport report = SyntaxValidator.validate(cii, in(NEWEST));

        assertEquals(ValidationStatus.INVALID, report.verdict());
        assertEquals(2, all(report, "BR-CO-09").size());
        assertEquals(1, report.fatal().size(), report.fatal().toString());
    }

    /** An IGIC rate above zero that breaks the rule is no defect of the artefact either. */
    @Test
    void aRateTheRuleRefusesForAnotherReasonStaysFatal() {
        byte[] wrong = replace(igic(),
                "<ram:CategoryTradeTax><ram:TypeCode>VAT</ram:TypeCode><ram:CategoryCode>L"
                        + "</ram:CategoryCode><ram:RateApplicablePercent>0",
                "<ram:CategoryTradeTax><ram:TypeCode>VAT</ram:TypeCode><ram:CategoryCode>L"
                        + "</ram:CategoryCode><ram:RateApplicablePercent>-1");

        SyntaxReport report = SyntaxValidator.validate(wrong, in(NEWEST));

        assertEquals(ValidationStatus.INVALID, report.verdict(), report.toString());
        assertTrue(report.fatal().stream().anyMatch(f -> f.code().equals("BR-IP-06")),
                report.fatal().toString());
    }

    @Test
    void asPublishedKeepsTheArtefactsVerdict() {
        SyntaxOptions published = in(NEWEST).withAsPublished(true);

        for (byte[] document : List.of(greekUbl(), greekCii(), igic())) {
            SyntaxReport report = SyntaxValidator.validate(document, published);

            assertEquals(ValidationStatus.INVALID, report.verdict());
            assertFalse(report.knownDefects().isEmpty(),
                    "the match is still named, it just does not level anything");
            for (KnownDefectFinding known : report.knownDefects()) {
                assertEquals(Severity.ERROR, known.finding().severity());
            }
        }
    }

    @Test
    void aGermanIdentifierMatchesNothing() {
        SyntaxReport report = SyntaxValidator.validate(Corpus.instance(UBL), in(NEWEST));

        assertEquals(ValidationStatus.VALID, report.verdict());
        assertTrue(report.knownDefects().isEmpty());
    }

    /**
     * Where the document names an extension without rules here, the finding is a warning for
     * that reason already. The defect is named for the finding as the report lists it, also
     * in a run that keeps the level of the artefact.
     */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aDefectIsNamedForTheFindingTheReportLists(boolean asPublished) {
        String greek = new String(greekUbl(), StandardCharsets.UTF_8);
        String named = greek.replace("urn:cen.eu:en16931:2017#compliant"
                + "#urn:xeinkauf.de:kosit:xrechnung_3.0<", "urn:cen.eu:en16931:2017#conformant"
                + "#urn:example:an-extension<");
        assertFalse(named.equals(greek), "BT-24 was not replaced");

        SyntaxReport report = SyntaxValidator.validate(named.getBytes(StandardCharsets.UTF_8),
                SyntaxOptions.defaults().withAsPublished(asPublished));

        List<SyntaxFinding> wrong = report.findings().stream()
                .filter(finding -> finding.code().equals("BR-CO-09")).toList();
        assertEquals(1, wrong.size());
        assertEquals(Severity.WARNING, wrong.get(0).severity());
        assertEquals(Severity.ERROR, wrong.get(0).flag());
        assertTrue(report.knownDefect(wrong.get(0)).isPresent());
        assertEquals(wrong, report.knownDefects().stream()
                .map(KnownDefectFinding::finding).toList());
    }

    /**
     * A location leads to the element it names and to no other: the position counts the
     * siblings of one name and one namespace, and a condition is asked of that element alone.
     */
    @Test
    void aLocationNamesOneElement() {
        XdmNode document = XmlCheck.check(("<r xmlns='urn:a' xmlns:b='urn:b'><l><n>1</n></l>"
                + "<b:l><n>9</n></b:l><l><n>2</n><n>3</n></l><p xmlns=''>4</p></r>")
                .getBytes(StandardCharsets.UTF_8)).document().orElseThrow();
        String root = "/*:r[namespace-uri()='urn:a'][1]";
        String second = root + "/*:l[namespace-uri()='urn:a'][2]";

        assertTrue(KnownDefects.holds(document, root, "*:p = '4'"));
        assertTrue(KnownDefects.holds(document, second, "*:n = '2'"));
        assertFalse(KnownDefects.holds(document, second, "*:n = '1'"));
        assertFalse(KnownDefects.holds(document, second, "*:n = '9'"));
        assertTrue(KnownDefects.holds(document,
                second + "/*:n[namespace-uri()='urn:a'][2]", ". = '3'"));
        assertTrue(KnownDefects.holds(document,
                root + "/*:l[namespace-uri()='urn:b'][1]", "*:n = '9'"));
        assertTrue(KnownDefects.holds(document, root + "/p[1]", ". = '4'"));
    }

    /** A location of another form, or one that leads nowhere, levels nothing. */
    @ParameterizedTest
    @ValueSource(strings = {"", "/", "/*", "//*", ".", "/*:r", "/*:r[1]",
        "/*:r[namespace-uri()='urn:a'][0]", "/*:r[namespace-uri()='urn:a'][2]",
        "/*:r[namespace-uri()='urn:a'][1]/", "/*:r[namespace-uri()='urn:a'][1]/@x",
        "/*:r[namespace-uri()='urn:b'][1]", "/*:r[namespace-uri()='urn:a'][1]/p[9999999999]",
        " /*:r[namespace-uri()='urn:a'][1]", "/*:r[namespace-uri()='urn:a'][1] or true()",
        "/*:r[namespace-uri()='urn:a'][1]/p[1][doc('file:/x')]",
        "/*:r[namespace-uri()='urn:a' or true()][1]"})
    void aLocationOfAnotherFormNamesNothing(String location) {
        XdmNode document = XmlCheck.check("<r xmlns='urn:a'><p xmlns=''>4</p></r>"
                .getBytes(StandardCharsets.UTF_8)).document().orElseThrow();

        assertFalse(KnownDefects.holds(document, location, "true()"), location);
    }

    /**
     * Every entry of every bundled pack is shown by a document, and its artefact still
     * reports that document. An entry the artefact no longer reports does nothing any more
     * and has to go.
     */
    @Test
    void everyEntryIsStillReportedByItsArtefact() {
        int entries = 0;
        for (Pack pack : Packs.bundled()) {
            for (KnownDefect defect : pack.knownDefects()) {
                entries++;
                String key = pack.directory() + " " + defect.component() + " "
                        + defect.rule();
                byte[] witness = WITNESSES.get(key);
                assertNotNull(witness, "no document shows the entry " + key);
                SyntaxReport report = SyntaxValidator.validate(witness,
                        SyntaxOptions.defaults().withPack(pack).withAsPublished(true));
                List<KnownDefectFinding> matched = report.knownDefects().stream()
                        .filter(known -> known.defect().equals(defect))
                        .collect(Collectors.toList());
                assertFalse(matched.isEmpty(), "the artefact no longer reports " + key
                        + ", so the entry can go: " + report.findings());
                for (KnownDefectFinding known : matched) {
                    assertEquals(Severity.ERROR, known.finding().flag(), key);
                }
            }
        }
        assertEquals(WITNESSES.size(), entries, "a document shows an entry nobody lists");
    }

    /** The packs without the member behave as before. */
    @Test
    void aPackWithoutEntriesLevelsNothing() {
        Pack facturX = Packs.bundled("factur-x/1.10/2026-12-08");

        assertTrue(facturX.knownDefects().isEmpty());
    }

    @Test
    void namesTheProfilesItsTablesKnow() {
        Pack pack = Packs.bundled(NEWEST);

        assertEquals("XRechnung 3.0", pack.profileName(
                "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0")
                .orElseThrow());
        assertTrue(pack.profileName("urn:example.org:nothing").isEmpty());
    }

    @Test
    void refusesAnEntryForAComponentThePackHasNot(@TempDir Path directory)
            throws IOException {
        refused(directory, "\"component\": \"en16931-ubl-schematron\"",
                "\"component\": \"no-such-component\"", "no-such-component");
    }

    @Test
    void refusesAnEntryWhoseIssueIsNoHttpsAddress(@TempDir Path directory)
            throws IOException {
        refused(directory, "https://github.com/ConnectingEurope/eInvoicing-EN16931/issues/532",
                "http://example.org/532", "https");
    }

    @Test
    void refusesAnEntryWhoseConditionDoesNotCompile(@TempDir Path directory)
            throws IOException {
        refused(directory, "substring(*:CompanyID, 1, 2) = 'EL'", "substring((", "condition");
    }

    private static void refused(Path directory, String from, String to, String said)
            throws IOException {
        String manifest;
        try (InputStream in = Packs.open(NEWEST + "/pack.json")) {
            manifest = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(manifest.contains(from), from);
        Files.write(directory.resolve("pack.json"),
                manifest.replaceFirst(java.util.regex.Pattern.quote(from),
                        java.util.regex.Matcher.quoteReplacement(to))
                        .getBytes(StandardCharsets.UTF_8));

        PackException refused = assertThrows(PackException.class,
                () -> Packs.fromDirectory(directory));

        assertTrue(refused.getMessage().contains(said), refused.getMessage());
    }

    private static SyntaxOptions in(String pack) {
        return SyntaxOptions.defaults().withPack(Packs.bundled(pack));
    }

    static byte[] greekUbl() {
        return replace(Corpus.instance(UBL), "<cbc:CompanyID>" + GERMAN,
                "<cbc:CompanyID>" + GREEK);
    }

    static byte[] greekCii() {
        return replace(Corpus.instance(CII), "schemeID=\"VA\">" + GERMAN,
                "schemeID=\"VA\">" + GREEK);
    }

    /**
     * The CII instance with every rate in the Canary Islands' IGIC at zero, and with a
     * document allowance and charge at that rate, so that the rules of all three places run.
     */
    static byte[] igic() {
        String text = new String(Corpus.instance(CII), StandardCharsets.UTF_8)
                .replace("<ram:CategoryCode>S</ram:CategoryCode>",
                        "<ram:CategoryCode>L</ram:CategoryCode>")
                .replace("<ram:RateApplicablePercent>7</ram:RateApplicablePercent>",
                        "<ram:RateApplicablePercent>0</ram:RateApplicablePercent>");
        text = swap(text, "<ram:CalculatedAmount>22.04</ram:CalculatedAmount>",
                "<ram:CalculatedAmount>0</ram:CalculatedAmount>");
        text = swap(text, "<ram:BasisAmount>314.86</ram:BasisAmount>",
                "<ram:BasisAmount>319.86</ram:BasisAmount>");
        text = swap(text, "<ram:SpecifiedTradePaymentTerms>",
                allowanceCharge(false, "5", "Rabatt") + allowanceCharge(true, "10", "Fracht")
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

    private static String allowanceCharge(boolean charge, String amount, String reason) {
        return "<ram:SpecifiedTradeAllowanceCharge><ram:ChargeIndicator><udt:Indicator>"
                + charge + "</udt:Indicator></ram:ChargeIndicator><ram:ActualAmount>" + amount
                + "</ram:ActualAmount><ram:Reason>" + reason + "</ram:Reason>"
                + "<ram:CategoryTradeTax><ram:TypeCode>VAT</ram:TypeCode>"
                + "<ram:CategoryCode>L</ram:CategoryCode>"
                + "<ram:RateApplicablePercent>0</ram:RateApplicablePercent>"
                + "</ram:CategoryTradeTax></ram:SpecifiedTradeAllowanceCharge>";
    }

    private static byte[] insertBefore(byte[] document, String element, String after,
            String insert) {
        String text = new String(document, StandardCharsets.UTF_8);
        int at = text.indexOf(element, text.indexOf(after));
        if (text.indexOf(after) < 0 || at < 0) {
            throw new IllegalArgumentException("no " + element + " after " + after);
        }
        return (text.substring(0, at) + insert + text.substring(at))
                .getBytes(StandardCharsets.UTF_8);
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

    private static SyntaxFinding only(SyntaxReport report, String code) {
        List<SyntaxFinding> findings = all(report, code);
        assertEquals(1, findings.size(), findings.toString());
        return findings.get(0);
    }

    private static List<SyntaxFinding> all(SyntaxReport report, String code) {
        return report.findings().stream().filter(finding -> finding.code().equals(code))
                .collect(Collectors.toList());
    }
}

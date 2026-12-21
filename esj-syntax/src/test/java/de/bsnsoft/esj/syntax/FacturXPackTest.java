package de.bsnsoft.esj.syntax;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.validate.ValidationStatus;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The bundled pack of the Factur-X profiles BASIC and EXTENDED: which documents get it, and
 * what it says about the instances written for it under {@code conformance/factur-x}.
 */
class FacturXPackTest {

    private static final String PACK = "factur-x/1.10/2026-12-08";

    private static final String XRECHNUNG_PACK = "xrechnung/3.0.2/2026-10-12";

    private static final String BASIC =
            "urn:cen.eu:en16931:2017#compliant#urn:factur-x.eu:1p0:basic";

    private static final String EXTENDED =
            "urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended";

    /** What ZUGFeRD 2.0 wrote for the two, which their code lists still admit. */
    private static final String BASIC_2P0 =
            "urn:cen.eu:en16931:2017#compliant#urn:zugferd.de:2p0:basic";

    private static final String EXTENDED_2P0 =
            "urn:cen.eu:en16931:2017#conformant#urn:zugferd.de:2p0:extended";

    @ParameterizedTest
    @CsvSource({BASIC + ", basic", EXTENDED + ", extended", BASIC_2P0 + ", basic",
        EXTENDED_2P0 + ", extended"})
    void aProfileThePackNamesGetsItsOwnSchemaAndRulesAndNoOthers(String profile, String name) {
        PackSelection selection = Packs.select(InvoiceSyntax.CII, profile);

        assertEquals(PACK, selection.pack().directory());
        assertEquals(List.of(name + "-cii-xsd", name + "-cii-schematron"),
                selection.applied().stream().map(PackComponent::name).toList(),
                "the schema and the rules of the profile stand in for those of EN 16931");
        assertTrue(selection.profileNote().isEmpty(),
                "the rules of the other profile are none this document asked for: "
                        + selection.profileNote());
        assertFalse(selection.profileRulesMissing());
        assertEquals("factur-x-" + name, selection.levels().orElseThrow().name());
    }

    /**
     * The identifier of both profiles begins with the one of the standard, so a pattern of
     * the EN 16931 rules matches it as well. The pack that names it in full decides, in
     * whatever order the two stand.
     */
    @Test
    void thePackThatNamesTheProfileInFullComesBeforeOneThatMatchesItByPattern() {
        Pack other = Packs.bundled(XRECHNUNG_PACK);
        PackSelection byPattern = other.select(InvoiceSyntax.CII, EXTENDED);
        PackSelection byName = Packs.bundled(PACK).select(InvoiceSyntax.CII, EXTENDED);

        assertTrue(byPattern.applied().stream().anyMatch(component ->
                        component.role() == ComponentRole.SCHEMATRON_XSLT),
                "the EN 16931 rules match the identifier: " + byPattern.applied());
        assertSame(byName, PackCatalog.namingFirst(List.of(byPattern, byName), EXTENDED));
        assertSame(byName, PackCatalog.namingFirst(List.of(byName, byPattern), EXTENDED));
        assertSame(byPattern, PackCatalog.namingFirst(List.of(byPattern), EXTENDED));
        assertFalse(Patterns.nameProfile(List.of("urn:cen.eu:en16931:2017*"), EXTENDED));
        assertFalse(Patterns.nameProfile(List.of("urn:x*"), "urn:x*"),
                "an identifier that ends in an asterisk is not named by a pattern");
    }

    @ParameterizedTest
    @CsvSource({
        "CII, urn:cen.eu:en16931:2017",
        "CII, urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0",
        "CII, urn:factur-x.eu:1p0:minimum",
        "CII, urn:factur-x.eu:1p0:basicwl",
        "CII, urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended-of-another",
        "CII, urn:cen.eu:en16931:2017#conformant#urn:zugferd.de:2p0:basic",
        "UBL_INVOICE, " + EXTENDED,
        "UBL_INVOICE, " + EXTENDED_2P0,
        "UBL_CREDIT_NOTE, " + BASIC})
    void everyOtherDocumentKeepsThePackItHad(InvoiceSyntax syntax, String profile) {
        assertEquals(XRECHNUNG_PACK, Packs.select(syntax, profile).pack().directory());
    }

    @Test
    void aChosenPackIsRunWhateverItNames() {
        byte[] xml = instance("extended-sub-lines.xml");
        Pack chosen = Packs.bundled(XRECHNUNG_PACK);

        SyntaxReport forced = SyntaxValidator.validate(xml,
                SyntaxOptions.defaults().withPack(chosen));

        assertEquals(XRECHNUNG_PACK, forced.pack().orElseThrow().directory());
        assertEquals(ValidationStatus.INVALID, forced.verdict());
        assertFalse(forced.findings(Engine.XSD).isEmpty(),
                "the D16B schema asks every line for a settlement, and the remark has none");
    }

    @ParameterizedTest
    @ValueSource(strings = {"extended-sub-lines.xml", "basic.xml"})
    void acceptsTheInstancesWrittenForIt(String name) {
        SyntaxReport report = SyntaxValidator.validate(instance(name));

        assertEquals(PACK, report.pack().orElseThrow().directory());
        assertEquals(List.of(), report.findings());
        assertEquals(ValidationStatus.VALID, report.verdict());
        assertEquals(2, report.ran().size(), "the schema and the rules of the profile");
    }

    @ParameterizedTest
    @CsvSource({"extended-sub-lines.xml, " + EXTENDED + ", " + EXTENDED_2P0,
        "basic.xml, " + BASIC + ", " + BASIC_2P0})
    void acceptsTheIdentifierOfZugferd20(String name, String identifier, String older) {
        String xml = new String(instance(name), StandardCharsets.UTF_8);
        assertTrue(xml.contains(identifier), name + " names " + identifier);

        SyntaxReport report = SyntaxValidator.validate(
                xml.replace(identifier, older).getBytes(StandardCharsets.UTF_8));

        assertEquals(PACK, report.pack().orElseThrow().directory());
        assertEquals(List.of(), report.findings());
        assertEquals(ValidationStatus.VALID, report.verdict());
    }

    /** The header states the sum with the amount of the GROUP line counted in. */
    @Test
    void faultsASumThatCountsTheHeading() {
        SyntaxReport report = SyntaxValidator.validate(instance("extended-wrong-sum.xml"));

        assertEquals(ValidationStatus.INVALID, report.verdict());
        assertTrue(codes(report).contains("BR-FXEXT-CO-10"), codes(report).toString());
        assertEquals(FindingCategory.FX_BR, report.fatal().stream()
                .filter(finding -> finding.code().equals("BR-FXEXT-CO-10"))
                .findFirst().orElseThrow().category());
    }

    /**
     * The code lists stand in a file beside the rule set, which reads it while it runs. A
     * code the list does not carry is faulted and the codes of the instance are not, so the
     * file was found, in the pack and nowhere else.
     */
    @ParameterizedTest
    @CsvSource({"extended-sub-lines.xml, H87, X9Z", "basic.xml, 380, 999"})
    void weighsACodeAgainstTheListBesideTheRules(String name, String code, String unknown) {
        String xml = new String(instance(name), StandardCharsets.UTF_8);
        assertTrue(xml.contains(code), name + " carries " + code);

        SyntaxReport report = SyntaxValidator.validate(
                xml.replace(code, unknown).getBytes(StandardCharsets.UTF_8));

        assertEquals(ValidationStatus.INVALID, report.verdict(), report.findings().toString());
        assertTrue(report.findings(Engine.XSD).isEmpty(),
                "the schema admits any code: " + report.findings(Engine.XSD));
        assertTrue(report.ran().stream().noneMatch(ComponentRun::stopped));
    }

    private static TreeSet<String> codes(SyntaxReport report) {
        TreeSet<String> codes = new TreeSet<>();
        report.findings().forEach(finding -> codes.add(finding.code()));
        return codes;
    }

    private static byte[] instance(String name) {
        return Corpus.bytes("/conformance/factur-x/" + name);
    }
}

package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.rules.en16931.En16931Pack;
import de.bsnsoft.esj.syntax.Pack;
import de.bsnsoft.esj.syntax.PackLevels;
import de.bsnsoft.esj.syntax.Packs;
import de.bsnsoft.esj.validate.Severity;
import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.SortedSet;
import java.util.TreeSet;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Holds the level tables of the Factur-X pack to the two artefacts they are derived from.
 *
 * <p>The profiles BASIC and EXTENDED have rule sets of their own, and neither carries every
 * rule of EN 16931-1. A finding of the native rule pack for a rule the profile does not have
 * must not decide a document of that profile, so the pack levels it to information. Which
 * rules those are is no judgement of this project: it is the identifiers of the native pack
 * less the identifiers the rule set of the profile asserts, computed here from both files.
 */
class FacturXLevelsTest {

    private static final String PACK = "factur-x/1.10/2026-12-08";

    private static final String XSLT = "http://www.w3.org/1999/XSL/Transform";

    @ParameterizedTest
    @ValueSource(strings = {"BASIC", "EXTENDED"})
    void levelsExactlyTheRulesTheProfileDoesNotAssert(String profile) throws Exception {
        String name = profile.toLowerCase(Locale.ROOT);
        String file = name + "/schematron/FACTUR-X_" + profile + ".xslt";
        Pack pack = Packs.bundled(PACK);
        PackLevels table = pack.levels().stream()
                .filter(levels -> levels.name().equals("factur-x-" + name))
                .findFirst().orElseThrow();

        SortedSet<String> expected = new TreeSet<>(
                En16931Pack.engine(Registry.en16931()).ruleIds());
        SortedSet<String> asserted = assertedIn(
                Fixtures.bytes("de/bsnsoft/esj/syntax/packs/" + PACK + "/" + file));
        assertTrue(asserted.contains("BR-01"), "the rule set names its rules: " + asserted);
        expected.removeAll(asserted);

        assertEquals(expected, new TreeSet<>(table.levels().keySet()));
        assertTrue(table.levels().values().stream().allMatch(Severity.INFO::equals),
                table.levels().toString());
    }

    /** Returns the identifiers a compiled Schematron writes into its report. */
    private static SortedSet<String> assertedIn(byte[] xslt) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultNSInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        NodeList attributes = factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(xslt)).getElementsByTagNameNS(XSLT, "attribute");
        SortedSet<String> ids = new TreeSet<>();
        for (int i = 0; i < attributes.getLength(); i++) {
            Element attribute = (Element) attributes.item(i);
            if (attribute.getAttribute("name").equals("id")) {
                ids.add(attribute.getTextContent().strip());
            }
        }
        return ids;
    }
}

package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.check.internal.VerdictFacts;
import de.bsnsoft.esj.check.internal.VerdictFacts.Facts;
import de.bsnsoft.esj.check.internal.VerdictFacts.Inputs;
import de.bsnsoft.esj.check.internal.VerdictFacts.Named;
import de.bsnsoft.esj.check.internal.VerdictFacts.State;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The table of the two facts beside the verdict, derived from their answers alone. */
class VerdictFactsTest {

    private static final Named NAMED =
            new Named(Optional.of("urn:example.org:profile"), Optional.of("A profile"));

    /** EXTENDED using only the fields it adds. */
    @Test
    void anExtensionUsingItsOwnFieldsMeetsBoth() {
        Facts facts = derive(true, false, true, true, false, false, true);

        assertEquals(State.MET, facts.core());
        assertEquals(State.MET, facts.profile());
    }

    /** EXTENDED using a tolerance the core model does not grant. */
    @Test
    void anExtensionRelaxingACoreRuleViolatesTheCoreAndMeetsItsProfile() {
        Facts facts = derive(true, true, false, true, false, false, true);

        assertEquals(State.VIOLATED, facts.core());
        assertEquals(State.MET, facts.profile());
        assertEquals("not all met; the profile allows what differs",
                VerdictFacts.coreWords(facts));
    }

    /** XRechnung without BT-10. */
    @Test
    void aCiusRuleBrokenLeavesTheCoreMet() {
        Facts facts = derive(true, false, false, false, false, true, true);

        assertEquals(State.MET, facts.core());
        assertEquals(State.VIOLATED, facts.profile());
        assertEquals("violated — A profile (urn:example.org:profile)",
                VerdictFacts.profileWords(facts));
    }

    /** An unknown extension with sound core rules, and Peppol without its pack. */
    @Test
    void rulesNobodyHeldLeaveTheProfileUndecided() {
        Facts facts = derive(true, false, false, true, false, false, false);

        assertEquals(State.MET, facts.core());
        assertEquals(State.NOT_DECIDED, facts.profile());
    }

    @Test
    void aDocumentNamingTheStandardAloneHasNoProfile() {
        Facts facts = derive(true, false, false, false, true, false, true);

        assertEquals(State.NONE, facts.profile());
        assertEquals("none; the invoice names EN 16931 alone",
                VerdictFacts.profileWords(facts));
    }

    @Test
    void aBindingErrorViolatesTheCoreOfADocumentOfNoExtension() {
        assertEquals(State.VIOLATED, derive(true, false, true, false, false, true, true).core());
        assertEquals(State.MET, derive(true, false, true, true, false, true, true).core(),
                "an extension may change the binding");
    }

    @Test
    void rulesThatDidNotRunDecideNothing() {
        Facts facts = derive(false, false, false, false, false, false, false);

        assertEquals(State.NOT_DECIDED, facts.core());
        assertEquals(State.NOT_DECIDED, facts.profile());
        assertEquals("not decided", VerdictFacts.coreWords(facts));
    }

    @Test
    void aBrokenRuleDecidesEvenWhereTheRestDidNotRun() {
        Facts facts = derive(false, true, false, false, false, true, false);

        assertEquals(State.VIOLATED, facts.core());
        assertEquals(State.VIOLATED, facts.profile());
    }

    /** An extension whose own rules did not run, with a rule of the core model broken. */
    @Test
    void anUnknownExtensionThatBreaksACoreRuleIsNotCalledWrong() {
        Facts facts = derive(true, true, false, true, false, false, false);

        assertEquals(State.VIOLATED, facts.core());
        assertEquals(State.NOT_DECIDED, facts.profile());
        assertEquals("not all met; the extension may allow what differs",
                VerdictFacts.coreWords(facts));
    }

    /** The rules of 2017 decide nothing about an invoice of another edition. */
    @Test
    void anotherEditionLeavesTheCoreUndecidedWhateverTheRulesFound() {
        for (boolean broken : new boolean[] {false, true}) {
            Facts facts = VerdictFacts.derive(new Inputs(true, broken, broken, false, false,
                    broken, false, true), NAMED);

            assertEquals(State.NOT_DECIDED, facts.core());
            assertEquals(State.NOT_DECIDED, facts.profile());
        }
    }

    @Test
    void theEditionAnIdentifierNamesIsComparedWithTheOneMeasured() {
        Optional<String> model2017 = Optional.of("EN16931-1:2017+A1:2019/AC:2020");
        Optional<String> model2026 = Optional.of("EN16931-1:2026");

        assertTrue(VerdictFacts.namesAnotherEdition("urn:cen.eu:en16931:2026", model2017));
        assertTrue(VerdictFacts.namesAnotherEdition("urn:cen.eu:en16931:2026#compliant#urn:x",
                Optional.empty()));
        assertTrue(VerdictFacts.namesAnotherEdition("urn:cen.eu:en16931:2017", model2026));
        assertFalse(VerdictFacts.namesAnotherEdition("urn:cen.eu:en16931:2026", model2026));
        assertFalse(VerdictFacts.namesAnotherEdition("urn:cen.eu:en16931:2017", model2017));
        assertFalse(VerdictFacts.namesAnotherEdition("urn:example.org:2026", model2017));
    }

    @Test
    void theIdentifierOfAnExtensionIsTold() {
        assertTrue(VerdictFacts.namesExtension(
                "urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended"));
        assertFalse(VerdictFacts.namesExtension(
                "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0"));
        assertFalse(VerdictFacts.namesExtension("urn:example.org:#conformant#x"));
    }

    @Test
    void aProfileWithoutANameIsWrittenByItsIdentifier() {
        Facts facts = VerdictFacts.derive(new Inputs(true, false, false, false, false, false,
                true, false), new Named(Optional.of("urn:x"), Optional.empty()));

        assertEquals("met — urn:x", VerdictFacts.profileWords(facts));
    }

    private static Facts derive(boolean coreRulesRan, boolean coreRuleBroken,
                                boolean bindingBroken, boolean extension, boolean coreOnly,
                                boolean profileBroken, boolean profileRulesRan) {
        return VerdictFacts.derive(new Inputs(coreRulesRan, coreRuleBroken, bindingBroken,
                extension, coreOnly, profileBroken, profileRulesRan, false), NAMED);
    }
}

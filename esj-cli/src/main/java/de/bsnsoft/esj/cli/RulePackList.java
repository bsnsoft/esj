package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.check.internal.Editions;
import de.bsnsoft.esj.check.internal.RuleCheck;
import de.bsnsoft.esj.rules.RuleOracle;
import de.bsnsoft.esj.rules.RulePack;
import de.bsnsoft.esj.rules.RulePackException;
import de.bsnsoft.esj.rules.RulePackSource;
import de.bsnsoft.esj.rules.RulePackSources;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The rule packs of {@code esj --list-packs} and {@code esj packs list}. */
final class RulePackList {

    private RulePackList() {
        throw new AssertionError("no instances");
    }

    /**
     * Writes the rule packs this build carries, each with its edition and what stands
     * behind its rules, for {@code esj --list-packs}.
     *
     * <p>The oracles are counted from the manifest rather than stated, so the listing says
     * of a pack no more than the pack says of itself. The pack of an edition this project
     * ships as a preview is marked as one. Which pack runs is not a choice of the
     * caller: {@code --rules en16931} runs the one of the edition a document names.
     *
     * @param console where the lines go
     * @throws CliException if a pack this build carries cannot be read
     */
    static void list(Console console) {
        console.line("Rule packs, run natively over the semantic document; --rules "
                + Options.EN16931 + " runs the one of the edition a document names:");
        for (RulePackSource source : RulePackSources.all()) {
            RulePack pack;
            try {
                pack = source.pack();
            } catch (RulePackException e) {
                throw CliException.input("rule pack of " + source.edition() + ": "
                        + e.getMessage(), e);
            }
            RuleCheck.PackName name = RuleCheck.PackName.of(pack);
            console.line(name.name()
                    + (Editions.isPreviewEdition(pack.edition()) ? " (preview)" : ""));
            console.line("  " + pack.edition() + "; " + pack.verifiedAgainst()
                    .map(release -> "measured against the " + release)
                    .orElse(RuleCheck.UNCORROBORATED));
            Map<RuleOracle, Integer> oracles = new EnumMap<>(RuleOracle.class);
            pack.rules().forEach(rule -> oracles.merge(rule.oracle(), 1, Integer::sum));
            pack.javaRules().forEach(rule -> oracles.merge(rule.oracle(), 1, Integer::sum));
            int all = oracles.values().stream().mapToInt(Integer::intValue).sum();
            List<String> counts = new ArrayList<>();
            oracles.forEach((oracle, count) -> counts.add(count + " " + oracle.token()));
            console.line("  " + all + " rules by oracle: " + String.join(", ", counts));
        }
    }
}

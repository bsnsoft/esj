package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.Preview;
import java.util.Objects;

/**
 * A known defect of a published rule: a rule set of a pack refuses, at one kind of node,
 * what EN 16931 allows.
 *
 * <p>The artefacts of a pack run as their publishers released them, and a defect found in one
 * is reported to its publisher and corrected there. Until a corrected release is bundled, the
 * pack records the defect as data in its manifest ({@code knownDefects} of {@code pack.json}):
 * the component, the rule, an XPath condition that says where the rule is wrong, the report
 * upstream and one sentence. A fatal finding of that rule is levelled to a warning where the
 * condition holds at the node the finding is about, and only there. Another violation of the
 * same rule in the same document stays fatal.
 *
 * <p>{@link SyntaxFinding#flag()} keeps the level of the artefact, so a reader sees that the
 * published rule refused the invoice, and {@link SyntaxOptions#withAsPublished(boolean)}
 * gives the result of the rule as it was published.
 *
 * @param component the name of the component of the pack the rule belongs to
 * @param rule      the identifier of the rule, as the artefact reports it
 * @param condition an XPath 3.1 expression, evaluated with the node of the finding as the
 *                  context item, whose effective boolean value says whether the finding is
 *                  one of the defect. Elements are named by {@code *:local-name}, so no
 *                  namespace prefix needs declaring
 * @param issue     the URL of the report of the defect to the publisher
 * @param note      one sentence in English: what the standard allows and the rule refuses
 */
@Preview
public record KnownDefect(String component,
                          String rule,
                          String condition,
                          String issue,
                          String note) {

    /**
     * Creates a known defect.
     *
     * @param component the name of the component of the pack the rule belongs to
     * @param rule      the identifier of the rule, as the artefact reports it
     * @param condition an XPath expression evaluated at the node of the finding
     * @param issue     the URL of the report of the defect to the publisher
     * @param note      one sentence in English: what the standard allows and the rule
     *                  refuses
     * @throws NullPointerException if an argument is {@code null}
     */
    @Preview
    public KnownDefect {
        Objects.requireNonNull(component, "component");
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(condition, "condition");
        Objects.requireNonNull(issue, "issue");
        Objects.requireNonNull(note, "note");
    }

    /**
     * Tells whether a finding is one of the rule this defect is about. Whether the
     * condition holds at its node is a question about the document, which
     * {@link SyntaxReport#knownDefect(SyntaxFinding)} answers.
     *
     * @param finding a finding of a run
     * @return whether it was reported by the component and under the rule of this defect
     */
    @Preview
    public boolean concerns(SyntaxFinding finding) {
        return component.equals(finding.component()) && rule.equals(finding.code());
    }

    /**
     * Returns the two sentences every form of a report writes beside a finding of this
     * defect: that the published rule is wrong here, with the report upstream, and what a
     * recipient that runs the rule unchanged does.
     *
     * @return the text, in English
     */
    @Preview
    public String sentences() {
        return "The published rule is wrong here: " + note + " (" + issue + ")."
                + " A validator that runs it unchanged refuses this invoice.";
    }
}

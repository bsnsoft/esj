package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a pack applies to one document: the components that run, the components that do
 * not and why, and a note where the document names a profile the pack does not know.
 *
 * @param pack            the pack the components belong to
 * @param syntax          the syntax of the document
 * @param customizationId the customization identifier the document names in BT-24, empty
 *                        where it names none
 * @param applied         the components that apply, in the order the manifest lists them
 * @param skipped         the components that do not apply, each with its reason
 * @param levels          the levels the profile gives rules of those components, empty
 *                        where it levels none and the flags of the artefacts stand
 * @param profileNote     a note in English where the document names a profile no
 *                        component of the pack recognizes
 * @param profileRulesSkipped whether a rule set of the pack was left out because of the
 *                        profile the document names, which is the fact behind the note
 *                        and the one a program can branch on: a verdict reached after it
 *                        is a verdict of the schema and of whatever else did run
 * @param profileRulesMissing whether the rule set that was left out was left out for a
 *                        specification the document names and this pack carries no rules
 *                        for. It is the narrower half of {@code profileRulesSkipped} and
 *                        the one a verdict turns on: a document that names EN 16931 and no
 *                        core invoice usage specification also leaves the CIUS rule sets
 *                        unused, and that is a complete check rather than a gap, while a
 *                        document that asked to be judged by rules nobody here holds was
 *                        checked less thoroughly than it asked to be
 */
public record PackSelection(Pack pack,
                            InvoiceSyntax syntax,
                            String customizationId,
                            List<PackComponent> applied,
                            List<SkippedComponent> skipped,
                            Optional<PackLevels> levels,
                            Optional<String> profileNote,
                            boolean profileRulesSkipped,
                            boolean profileRulesMissing) {

    /**
     * Creates a selection, copying the lists it is given.
     *
     * @param pack            the pack the components belong to
     * @param syntax          the syntax of the document
     * @param customizationId the customization identifier the document names in BT-24, empty
     *                        where it names none
     * @param applied         the components that apply, in the order the manifest lists them
     * @param skipped         the components that do not apply, each with its reason
     * @param levels          the levels the profile gives rules of those components, empty
     *                        where it levels none and the flags of the artefacts stand
     * @param profileNote     a note in English where the document names a profile no
     *                        component of the pack recognizes
     * @param profileRulesSkipped whether a rule set of the pack was left out because of the
     *                        profile the document names, which is the fact behind the note
     *                        and the one a program can branch on: a verdict reached after it
     *                        is a verdict of the schema and of whatever else did run
     * @param profileRulesMissing whether the rule set that was left out was left out for a
     *                        specification the document names and this pack carries no rules
     *                        for. It is the narrower half of {@code profileRulesSkipped} and
     *                        the one a verdict turns on: a document that names EN 16931 and no
     *                        core invoice usage specification also leaves the CIUS rule sets
     *                        unused, and that is a complete check rather than a gap, while a
     *                        document that asked to be judged by rules nobody here holds was
     *                        checked less thoroughly than it asked to be
     * @throws NullPointerException if an argument is {@code null}
     */
    public PackSelection {
        Objects.requireNonNull(pack, "pack");
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(customizationId, "customizationId");
        applied = List.copyOf(Objects.requireNonNull(applied, "applied"));
        skipped = List.copyOf(Objects.requireNonNull(skipped, "skipped"));
        Objects.requireNonNull(levels, "levels");
        Objects.requireNonNull(profileNote, "profileNote");
    }

    /**
     * Tells whether the document names an extension of EN 16931 that no rule set of this
     * pack is written for.
     *
     * <p>That is the case where BT-24 names EN 16931 with a {@code #conformant#} segment,
     * which is how EN 16931-1, clause 4.3 writes an extension, and
     * {@link #profileRulesMissing()} holds, so that the rule sets that do run are the ones
     * of the core model and apply only because a pattern matches. An extension may add to
     * the core model and allow what it forbids, so a finding of those rule sets says
     * nothing about whether the invoice is right under the extension it names. An
     * identifier that names only a core invoice usage specification is not this case: such
     * a specification may only restrict, and a violated core rule is a defect whatever it
     * says.
     *
     * <p>It is the one definition of this case. {@link SyntaxValidator} levels the findings
     * of those rule sets by it, and a caller that judges the same document with other
     * engines asks it here, so that one run uses one measure.
     *
     * @return whether the document names an extension this pack carries no rules for
     */
    public boolean unknownExtension() {
        return profileRulesMissing && Profiles.namesExtension(customizationId);
    }

    /**
     * Tells whether the document names an edition of EN 16931 that no rule set of this pack
     * is written for.
     *
     * <p>That is the case where BT-24 names EN 16931 with another year than 2017, and
     * {@link #profileRulesMissing()} holds. The schema this pack has for the syntax, and the
     * rules of the edition of 2017, then measure an invoice that does not ask for them, so
     * what they find is reported and does not decide.
     *
     * @return whether the document names an edition this pack carries no rules for
     */
    public boolean unknownEdition() {
        return profileRulesMissing && Profiles.namesAnotherEdition(customizationId);
    }

    /**
     * Tells whether a component that applies runs only because one of its profile
     * patterns matches, rather than because it names the profile of the document in full.
     *
     * @param component a component of this selection
     * @return whether it applies by a pattern alone
     */
    boolean appliesByPattern(PackComponent component) {
        return !component.namesProfile(customizationId);
    }

    /**
     * Returns the components of a role that apply, in manifest order.
     *
     * @param role the role
     * @return the components
     */
    public List<PackComponent> applied(ComponentRole role) {
        return applied.stream().filter(component -> component.role() == role).toList();
    }
}

package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.validate.ValidationStatus;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import de.bsnsoft.esj.Preview;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What the syntax engine found in one document, and what it ran to find it.
 *
 * <p>A report that listed only findings could not be read: a document with no finding
 * looks the same whether every artefact was applied to it or none was. So the report
 * carries both halves — the findings, and which components ran, which did not and why.
 *
 * <p>The findings of this engine are findings about the document's binding to its XML
 * syntax. They are a layer of their own and are never presented as conformance to the
 * ESJ format, which is defined by layers L1 to L3 of the specification alone.
 *
 * @param verdict         what the engine has to say: {@code INVALID} on a fatal finding,
 *                        {@code INDETERMINATE} where nothing fatal was found and a rule
 *                        set the document asked for did not run, {@code VALID} otherwise
 * @param syntax          the syntax of the document, empty where it could not be parsed
 * @param customizationId the customization identifier the document names in BT-24, empty
 *                        where it names none or could not be read
 * @param pack            the pack whose components ran, empty where none did
 * @param findings        every finding, in {@link SyntaxFinding#ORDER}
 * @param ran             what ran, with what it cost
 * @param skipped         what did not run, each with its reason
 * @param profileNote     a note in English where the document names a profile no
 *                        component of the pack recognizes
 * @param profileRulesSkipped whether a rule set of the pack was left out because of the
 *                        profile the document names. A verdict of
 *                        {@link ValidationStatus#VALID} that follows it was reached
 *                        without those rules, so a caller
 *                        that must know what a verdict covers reads this rather than the
 *                        note, which is a sentence for a person
 * @param profileRulesMissing whether the rule set that was left out was left out for a
 *                        specification the document names and the pack carries no rules
 *                        for. This is the half of {@code profileRulesSkipped} that decides
 *                        the verdict: leaving the CIUS rule sets unused for a document that
 *                        names EN 16931 and no CIUS is a complete check, and leaving them
 *                        unused for a document that named one is a gap
 * @param duration        how long the whole validation took
 * @param coreFindingsOpen whether the findings of the rule sets of the core model were
 *                        reported without deciding the verdict, because the document
 *                        names an extension of EN 16931 this run has no rules for
 *                        ({@link PackSelection#unknownExtension()}) or another edition of it
 *                        ({@link PackSelection#unknownEdition()}), and no pack was
 *                        named for the run. An extension may allow what the core model
 *                        forbids, so such a finding is levelled from fatal to a warning
 *                        and its {@link SyntaxFinding#flag()} keeps what the artefact
 *                        said; the verdict is then {@code INDETERMINATE} unless the XML
 *                        or its schema failed
 * @param knownDefects    the findings that are ones of a known defect of their published
 *                        rule ({@link Pack#knownDefects()}), in {@link SyntaxFinding#ORDER}.
 *                        Each is in {@code findings} as well, as a warning unless the run
 *                        asked for the rules as published
 */
public record SyntaxReport(ValidationStatus verdict,
                           Optional<InvoiceSyntax> syntax,
                           String customizationId,
                           Optional<Pack> pack,
                           List<SyntaxFinding> findings,
                           List<ComponentRun> ran,
                           List<SkippedComponent> skipped,
                           Optional<String> profileNote,
                           boolean profileRulesSkipped,
                           boolean profileRulesMissing,
                           Duration duration,
                           boolean coreFindingsOpen,
                           @Preview List<KnownDefectFinding> knownDefects) {

    private static final Comparator<KnownDefectFinding> BY_FINDING =
            Comparator.comparing(KnownDefectFinding::finding, SyntaxFinding.ORDER);

    /**
     * Creates a report, copying the lists it is given.
     *
     * @param verdict         what the engine has to say: {@code INVALID} on a fatal finding,
     *                        {@code INDETERMINATE} where nothing fatal was found and a rule
     *                        set the document asked for did not run, {@code VALID} otherwise
     * @param syntax          the syntax of the document, empty where it could not be parsed
     * @param customizationId the customization identifier the document names in BT-24, empty
     *                        where it names none or could not be read
     * @param pack            the pack whose components ran, empty where none did
     * @param findings        every finding, in {@link SyntaxFinding#ORDER}
     * @param ran             what ran, with what it cost
     * @param skipped         what did not run, each with its reason
     * @param profileNote     a note in English where the document names a profile no
     *                        component of the pack recognizes
     * @param profileRulesSkipped whether a rule set of the pack was left out because of the
     *                        profile the document names. A verdict of
     *                        {@link ValidationStatus#VALID} that follows it was reached
     *                        without those rules, so a caller
     *                        that must know what a verdict covers reads this rather than the
     *                        note, which is a sentence for a person
     * @param profileRulesMissing whether the rule set that was left out was left out for a
     *                        specification the document names and the pack carries no rules
     *                        for. This is the half of {@code profileRulesSkipped} that decides
     *                        the verdict: leaving the CIUS rule sets unused for a document that
     *                        names EN 16931 and no CIUS is a complete check, and leaving them
     *                        unused for a document that named one is a gap
     * @param duration        how long the whole validation took
     * @param coreFindingsOpen whether the findings of the rule sets of the core model were
     *                        reported without deciding the verdict, because the document
     *                        names an extension of EN 16931 this run has no rules for
     *                        ({@link PackSelection#unknownExtension()}) or another edition of it
     *                        ({@link PackSelection#unknownEdition()}), and no pack was
     *                        named for the run. An extension may allow what the core model
     *                        forbids, so such a finding is levelled from fatal to a warning
     *                        and its {@link SyntaxFinding#flag()} keeps what the artefact
     *                        said; the verdict is then {@code INDETERMINATE} unless the XML
     *                        or its schema failed
     * @param knownDefects    the findings that are ones of a known defect of their published
     *                        rule, each in {@code findings} as well
     * @throws NullPointerException if an argument is {@code null}
     */
    @Preview
    public SyntaxReport {
        Objects.requireNonNull(verdict, "verdict");
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(customizationId, "customizationId");
        Objects.requireNonNull(pack, "pack");
        findings = List.copyOf(Objects.requireNonNull(findings, "findings"));
        ran = List.copyOf(Objects.requireNonNull(ran, "ran"));
        skipped = List.copyOf(Objects.requireNonNull(skipped, "skipped"));
        Objects.requireNonNull(profileNote, "profileNote");
        Objects.requireNonNull(duration, "duration");
        knownDefects = Objects.requireNonNull(knownDefects, "knownDefects").stream()
                .sorted(BY_FINDING).toList();
    }

    /**
     * Creates a report whose findings of the core model decide as they were found, copying
     * the lists it is given. It is the form of this record before
     * {@link #coreFindingsOpen()} was added.
     *
     * @param verdict         what the engine has to say: {@code INVALID} on a fatal finding,
     *                        {@code INDETERMINATE} where nothing fatal was found and a rule
     *                        set the document asked for did not run, {@code VALID} otherwise
     * @param syntax          the syntax of the document, empty where it could not be parsed
     * @param customizationId the customization identifier the document names in BT-24, empty
     *                        where it names none or could not be read
     * @param pack            the pack whose components ran, empty where none did
     * @param findings        every finding, in {@link SyntaxFinding#ORDER}
     * @param ran             what ran, with what it cost
     * @param skipped         what did not run, each with its reason
     * @param profileNote     a note in English where the document names a profile no
     *                        component of the pack recognizes
     * @param profileRulesSkipped whether a rule set of the pack was left out because of the
     *                        profile the document names. A verdict of
     *                        {@link ValidationStatus#VALID} that follows it was reached
     *                        without those rules, so a caller
     *                        that must know what a verdict covers reads this rather than the
     *                        note, which is a sentence for a person
     * @param profileRulesMissing whether the rule set that was left out was left out for a
     *                        specification the document names and the pack carries no rules
     *                        for. This is the half of {@code profileRulesSkipped} that decides
     *                        the verdict: leaving the CIUS rule sets unused for a document that
     *                        names EN 16931 and no CIUS is a complete check, and leaving them
     *                        unused for a document that named one is a gap
     * @param duration        how long the whole validation took
     * @throws NullPointerException if an argument is {@code null}
     */
    public SyntaxReport(ValidationStatus verdict,
                        Optional<InvoiceSyntax> syntax,
                        String customizationId,
                        Optional<Pack> pack,
                        List<SyntaxFinding> findings,
                        List<ComponentRun> ran,
                        List<SkippedComponent> skipped,
                        Optional<String> profileNote,
                        boolean profileRulesSkipped,
                        boolean profileRulesMissing,
                        Duration duration) {
        this(verdict, syntax, customizationId, pack, findings, ran, skipped, profileNote,
                profileRulesSkipped, profileRulesMissing, duration, false, List.of());
    }

    /**
     * Returns the findings that decide the verdict.
     *
     * @return the fatal findings, in {@link SyntaxFinding#ORDER}
     */
    public List<SyntaxFinding> fatal() {
        return findings.stream().filter(SyntaxFinding::fatal).toList();
    }

    /**
     * Returns the findings that do not decide the verdict.
     *
     * @return the warnings and the findings reported for information, in
     *         {@link SyntaxFinding#ORDER}
     */
    public List<SyntaxFinding> warnings() {
        return findings.stream().filter(finding -> !finding.fatal()).toList();
    }

    /**
     * Returns the findings of one engine.
     *
     * @param engine the engine
     * @return its findings, in {@link SyntaxFinding#ORDER}
     */
    public List<SyntaxFinding> findings(Engine engine) {
        return findings.stream().filter(finding -> finding.engine() == engine).toList();
    }

    /**
     * Returns the known defect a finding of this report is one of, where it is one.
     *
     * @param finding a finding of this report
     * @return the defect, or an empty optional
     */
    @Preview
    public Optional<KnownDefect> knownDefect(SyntaxFinding finding) {
        // Both lists may be as long as the invoice has lines, and a caller asks for each
        // finding, so the place is looked up in the order of the list.
        int from = 0;
        int to = knownDefects.size();
        while (from < to) {
            int middle = (from + to) >>> 1;
            if (SyntaxFinding.ORDER.compare(knownDefects.get(middle).finding(), finding) < 0) {
                from = middle + 1;
            } else {
                to = middle;
            }
        }
        for (int i = from; i < knownDefects.size() && SyntaxFinding.ORDER.compare(
                knownDefects.get(i).finding(), finding) == 0; i++) {
            if (knownDefects.get(i).finding().equals(finding)) {
                return Optional.of(knownDefects.get(i).defect());
            }
        }
        return Optional.empty();
    }

    /**
     * Tells whether the caller left the rule sets out of this run
     * ({@link SyntaxOptions#withSchemaOnly(boolean)}). The verdict of such a run is
     * {@code INVALID} on a schema error and {@code INDETERMINATE} otherwise.
     *
     * @return whether a rule set was skipped with
     *         {@link SkippedComponent.Reason#SKIPPED_BY_CALLER}
     */
    @Preview
    public boolean rulesSkippedByCaller() {
        return skipped.stream().anyMatch(component ->
                component.reason() == SkippedComponent.Reason.SKIPPED_BY_CALLER);
    }
}

package de.bsnsoft.esj.check;

import de.bsnsoft.esj.check.internal.Answers;
import de.bsnsoft.esj.check.internal.Coverage;
import de.bsnsoft.esj.check.internal.Loaded;
import de.bsnsoft.esj.check.internal.RuleCheck;
import de.bsnsoft.esj.check.internal.SyntaxCheck;
import de.bsnsoft.esj.check.internal.Validation;
import de.bsnsoft.esj.check.internal.VerdictFacts;
import de.bsnsoft.esj.check.internal.XmlFinding;
import de.bsnsoft.esj.imports.ImportReport;
import de.bsnsoft.esj.pdf.ContainerFinding;
import de.bsnsoft.esj.rules.RuleFinding;
import de.bsnsoft.esj.sign.SignatureResult;
import de.bsnsoft.esj.syntax.SyntaxFinding;
import de.bsnsoft.esj.syntax.SyntaxReport;
import de.bsnsoft.esj.validate.Finding;
import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.validate.ValidationStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Turns what a run found into a {@link CheckResult}, with the words and the counts of
 * {@code esj validate --output json}.
 */
final class Outcomes {

    private Outcomes() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the result of a check that a bound or the time limit stopped before the
     * engines reported.
     *
     * @param limit what was met
     * @return the result, without a verdict
     */
    static CheckResult limited(CheckLimit limit) {
        return new CheckResult(Optional.empty(), List.of(), Optional.empty(), Optional.empty(),
                List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.of(limit), Answers.limited(), ImportReport.empty());
    }

    /**
     * Returns the result of a check whose engines reported.
     *
     * @param report    what every engine found
     * @param loaded    the document that was read
     * @param signature what the signature check found, where it was asked for
     * @return the result
     */
    static CheckResult of(Validation.Report report, Loaded loaded,
                          Optional<SignatureResult> signature) {
        Optional<Finding> limit = report.limit();
        Optional<ValidationStatus> verdict = limit.isPresent() ? Optional.empty()
                : Optional.of(report.status());
        Optional<VerdictFacts.Facts> facts = limit.isPresent() ? Optional.empty()
                : Optional.of(VerdictFacts.of(report));
        return new CheckResult(verdict, reasons(report),
                facts.map(found -> state(found.core())),
                facts.map(found -> new ProfileFacts(found.named().id(), found.named().name(),
                        state(found.profile()))),
                findings(report), loaded.document(), report.pageChecks(), signature,
                limit.map(found -> new CheckLimit(false, found.message(), Optional.empty())),
                Answers.of(report, loaded.document(), signature), loaded.report());
    }

    /** The rows the {@code reasons} array of the JSON output carries. */
    private static List<CheckReason> reasons(Validation.Report report) {
        List<CheckReason> reasons = new ArrayList<>();
        if (report.status() == ValidationStatus.INDETERMINATE) {
            for (Coverage.Row row : report.coverage().gaps()) {
                reasons.add(new CheckReason(row.component(), row.cause().orElseThrow().token()));
            }
        }
        return reasons;
    }

    private static RuleState state(VerdictFacts.State state) {
        return switch (state) {
            case MET -> RuleState.MET;
            case VIOLATED -> RuleState.VIOLATED;
            case NOT_DECIDED -> RuleState.NOT_DECIDED;
            case NONE -> RuleState.NONE;
        };
    }

    /** Every finding, in the order the JSON output writes the blocks. */
    private static List<CheckFinding> findings(Validation.Report report) {
        List<CheckFinding> findings = new ArrayList<>();
        report.container().ifPresent(container -> {
            for (ContainerFinding finding : container.findings()) {
                findings.add(new CheckFinding(CheckFinding.Source.CONTAINER, "container",
                        finding.code(), finding.severity(), finding.severity(),
                        finding.message(), Optional.empty(), OptionalInt.empty(),
                        OptionalInt.empty(), List.of()));
            }
        });
        for (XmlFinding finding : report.syntaxFindings()) {
            findings.add(new CheckFinding(CheckFinding.Source.XML, "xml", finding.code(),
                    Severity.ERROR, Severity.ERROR, finding.message(), Optional.empty(),
                    OptionalInt.empty(), OptionalInt.empty(), List.of()));
        }
        artefacts(findings, CheckFinding.Source.ARTEFACTS, report.syntaxCheck());
        report.written().check().ifPresent(
                written -> artefacts(findings, CheckFinding.Source.WRITTEN, written));
        layer(findings, "l1", report.l1());
        layer(findings, "l2", report.l2());
        layer(findings, "l3", report.l3());
        for (RuleCheck.Levelled levelled : report.ruleCheck().findings()) {
            RuleFinding finding = levelled.finding();
            findings.add(new CheckFinding(CheckFinding.Source.RULES, finding.engine(),
                    finding.code(), levelled.severity(), levelled.standard(),
                    finding.message(), Optional.empty(), OptionalInt.empty(),
                    OptionalInt.empty(), finding.paths()));
        }
        return findings;
    }

    private static void artefacts(List<CheckFinding> findings, CheckFinding.Source source,
                                  SyntaxCheck check) {
        Optional<SyntaxReport> report = check.report();
        if (report.isEmpty()) {
            return;
        }
        for (SyntaxFinding finding : report.orElseThrow().findings()) {
            findings.add(new CheckFinding(source, finding.engine().token(), finding.code(),
                    finding.severity(), finding.flag(), finding.message(),
                    finding.location().isEmpty() ? Optional.empty()
                            : Optional.of(finding.location()),
                    number(finding.line()), number(finding.column()), List.of()));
        }
    }

    private static void layer(List<CheckFinding> findings, String engine,
                              Validation.Layer layer) {
        for (Finding finding : layer.findings()) {
            findings.add(new CheckFinding(CheckFinding.Source.LAYERS, engine,
                    finding.code().code(), finding.severity(), finding.severity(),
                    finding.message(), Optional.empty(), OptionalInt.empty(),
                    OptionalInt.empty(), List.of(finding.path().toString())));
        }
    }

    private static OptionalInt number(int value) {
        return value < 0 ? OptionalInt.empty() : OptionalInt.of(value);
    }
}

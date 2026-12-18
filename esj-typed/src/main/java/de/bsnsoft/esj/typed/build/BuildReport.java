package de.bsnsoft.esj.typed.build;

import de.bsnsoft.esj.EsjFormatException;
import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.internal.Problems;
import de.bsnsoft.esj.validate.Finding;
import de.bsnsoft.esj.validate.Severity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * What a check of a half-written invoice found, in three kinds.
 *
 * <p>The kinds are kept apart because they are statements of different weight.
 * {@code findings} are the structural layers L2 and L3 of the specification and say
 * whether the document is a conformant ESJ document. {@code missing} names the members
 * the model, or the profile the builder was opened with, asks for and the invoice does
 * not carry; a profile narrowing is not a finding of the format and is therefore not
 * reported as one. {@code violations} are business rules and are never a statement about
 * conformance to the ESJ format; only a fatal one stops a build, and the rest are carried
 * so that a caller sees what the rules had to say.
 *
 * <p>A caller that shows the report to a person, or marks the fields of a form, reads
 * {@link #problems()}: the three kinds as one list of {@link Problem}s, each with its code,
 * its place and its arguments.
 *
 * @param findings   what the structural validation of {@code esj-core} found
 * @param missing    the members the model or the profile asks for and the invoice lacks
 * @param violations what the business rules had to say, empty where none were run
 */
public record BuildReport(List<Finding> findings,
                          List<MissingTerm> missing,
                          List<RuleViolation> violations) {

    /** The code of a member the model or the profile asks for and the invoice lacks. */
    private static final String MISSING = "ESJ-ARG-MISSING";

    /**
     * Copies the three lists.
     *
     * @param findings   what the structural layers had to say
     * @param missing    the members the model or the profile asks for and the invoice lacks
     * @param violations what the business rules had to say, empty where none were run
     * @throws NullPointerException if a list is {@code null}
     */
    public BuildReport {
        findings = List.copyOf(findings);
        missing = List.copyOf(missing);
        violations = List.copyOf(violations);
    }

    /**
     * Tells whether the check found nothing that stops the build.
     *
     * <p>A finding that records something the validator did not evaluate rather than
     * something that is wrong ({@link de.bsnsoft.esj.validate.FindingCode
     * #recordsSomethingNotEvaluated()}) is not a defect of the invoice and does not stop
     * the build; it stays in the report.
     *
     * <p>A business rule violation stops the build only where the rule set calls it fatal.
     * A warning and a finding the rules could not decide stay in the report and refuse
     * nothing.
     *
     * @return whether there is no error finding about the document, no missing member and
     *         no fatal violation
     */
    public boolean ok() {
        return missing.isEmpty()
                && violations.stream().noneMatch(RuleViolation::fatal)
                && findings.stream().noneMatch(
                        finding -> finding.isError()
                                && !finding.code().recordsSomethingNotEvaluated());
    }

    /**
     * Returns one line per thing the check found, in the order of the three kinds.
     *
     * @return the lines, empty where the check found nothing
     */
    public List<String> lines() {
        List<String> lines = new ArrayList<>();
        for (MissingTerm term : missing) {
            lines.add(term.toString());
        }
        for (Finding finding : findings) {
            lines.add(finding.toString());
        }
        for (RuleViolation violation : violations) {
            lines.add(violation.toString());
        }
        return List.copyOf(lines);
    }

    /**
     * Returns everything the check found as one list of problems, in the canonical path
     * order of the specification, section 7.4: what is about no place first, then by path,
     * and in the order of {@link #findings()}, {@link #missing()} and {@link #violations()}
     * where two problems share a path.
     *
     * <p>A finding is {@link Problem#of(Finding)}. A missing member has the code
     * {@code ESJ-ARG-MISSING}, the group instance it is missing from as the path (the root
     * at the top level of the document), the member as the term and its name as the
     * argument {@code name}. A rule violation has the rule identifier as its code, the
     * severity {@link Severity#ERROR} where it is fatal and {@link Severity#WARNING} where
     * not, the first path it names as the path and the others as related places; a path
     * the rule names with a wildcard is no place and is left out.
     *
     * @return the problems, as many as the three lists hold together
     */
    public List<Problem> problems() {
        return sorted(all(false));
    }

    /**
     * Returns the problems that stop the build, in the order of {@link #problems()}.
     *
     * @return the problems that stop the build
     */
    List<Problem> stopping() {
        return sorted(all(true));
    }

    private List<Problem> all(boolean stoppingOnly) {
        List<Problem> problems = new ArrayList<>();
        for (Finding finding : findings) {
            if (!stoppingOnly
                    || (finding.isError() && !finding.code().recordsSomethingNotEvaluated())) {
                problems.add(Problem.of(finding));
            }
        }
        for (MissingTerm term : missing) {
            problems.add(Problems.of(Problem.Kind.DATA, term.toString())
                    .code(MISSING)
                    .path(term.in())
                    .term(term.term())
                    .argument("name", term.name())
                    .build());
        }
        for (RuleViolation violation : violations) {
            if (!stoppingOnly || violation.fatal()) {
                problems.add(problem(violation));
            }
        }
        return problems;
    }

    private static Problem problem(RuleViolation violation) {
        Problems.Builder problem = Problems.of(Problem.Kind.DATA, violation.message())
                .code(violation.rule())
                .severity(violation.fatal() ? Severity.ERROR : Severity.WARNING);
        boolean first = true;
        for (String text : violation.paths()) {
            Optional<SemanticPath> place = place(text);
            if (place.isEmpty()) {
                continue;
            }
            if (first) {
                problem.path(place.get());
                first = false;
            } else {
                problem.related(place.get());
            }
        }
        return problem.build();
    }

    /** Parses a path a rule names, or nothing where it is a pattern and names no place. */
    private static Optional<SemanticPath> place(String text) {
        if (text.isEmpty()) {
            return Optional.of(SemanticPath.root());
        }
        try {
            return Optional.of(SemanticPath.of(text));
        } catch (EsjFormatException notAValuePath) {
            try {
                return Optional.of(SemanticPath.group(text));
            } catch (EsjFormatException notAPath) {
                return Optional.empty();
            }
        }
    }

    private static List<Problem> sorted(List<Problem> problems) {
        List<Problem> copy = new ArrayList<>(problems);
        copy.sort(Comparator.comparing(Problem::path,
                (left, right) -> left.isEmpty()
                        ? (right.isEmpty() ? 0 : -1)
                        : right.isEmpty() ? 1 : left.get().compareTo(right.get())));
        return List.copyOf(copy);
    }
}

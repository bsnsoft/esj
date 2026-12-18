package de.bsnsoft.esj.typed.build;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.validate.Finding;
import de.bsnsoft.esj.validate.FindingCode;
import de.bsnsoft.esj.validate.Severity;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The three kinds of a build report as one list of problems in canonical path order, and
 * the problem a build exception carries.
 */
class BuildReportProblemsTest {

    private static final BuildReport REPORT = new BuildReport(
            List.of(new Finding(SemanticPath.of("/BG-25/1/BT-131"), "",
                            FindingCode.ESJ_L2_DECIMAL, Severity.ERROR, "not a decimal"),
                    new Finding(SemanticPath.of("/BT-2"), "", FindingCode.ESJ_L2_DATE,
                            Severity.ERROR, "not a date")),
            List.of(new MissingTerm("BT-1", "Invoice number", SemanticPath.root()),
                    new MissingTerm("BT-129", "Invoiced quantity",
                            SemanticPath.group("/BG-25/0"))),
            List.of(new RuleViolation("BR-CO-10", "the sum does not add up",
                            List.of("/BG-22/BT-106", "/BG-25/*/BT-131", "/BG-25/0/BT-131"),
                            true),
                    new RuleViolation("BR-XX-01", "a warning", List.of(), false)));

    @Test
    void theThreeKindsAreOneListInCanonicalOrder() {
        List<Problem> problems = REPORT.problems();
        assertEquals(REPORT.findings().size() + REPORT.missing().size()
                + REPORT.violations().size(), problems.size());
        assertEquals(List.of("BR-XX-01", "ESJ-ARG-MISSING", "ESJ-L2-DATE", "BR-CO-10",
                        "ESJ-ARG-MISSING", "ESJ-L2-DECIMAL"),
                problems.stream().map(problem -> problem.code().orElseThrow()).toList());
    }

    @Test
    void aMissingTermNamesItsInstanceAndItsTerm() {
        Problem missing = REPORT.problems().get(4);
        assertEquals(Optional.of(SemanticPath.group("/BG-25/0")), missing.path());
        assertEquals(Optional.of("BT-129"), missing.term());
        assertEquals(Map.of("name", "Invoiced quantity"), missing.arguments());
        Problem atRoot = REPORT.problems().get(1);
        assertEquals(Optional.of(SemanticPath.root()), atRoot.path());
        assertEquals(Optional.of("BT-1"), atRoot.term());
    }

    @Test
    void aRuleViolationNamesItsPlacesAndLeavesPatternsOut() {
        Problem violation = REPORT.problems().get(3);
        assertEquals(Optional.of(SemanticPath.of("/BG-22/BT-106")), violation.path());
        assertEquals(List.of(SemanticPath.of("/BG-25/0/BT-131")), violation.related());
        assertEquals(Severity.ERROR, violation.severity());
        assertEquals(Optional.of("BT-106"), violation.term());
        Problem warning = REPORT.problems().get(0);
        assertEquals(Severity.WARNING, warning.severity());
        assertEquals(Optional.empty(), warning.path());
    }

    @Test
    void aBuildExceptionCarriesTheFirstProblemThatStopsTheBuild() {
        Problem problem = new BuildException(REPORT).problem();
        assertEquals(Optional.of("ESJ-ARG-MISSING"), problem.code());
        assertEquals(Optional.of("BT-1"), problem.term());
        assertEquals(Problem.Kind.DATA, problem.kind());
    }
}

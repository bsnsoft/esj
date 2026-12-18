package de.bsnsoft.esj;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.validate.Finding;
import de.bsnsoft.esj.validate.FindingCode;
import de.bsnsoft.esj.validate.Severity;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The problem an exception carries as data: the refusals of {@link SemanticValue} name the
 * finding code a validator reports for the same value and the values a sentence needs, and
 * a writer places them with {@link EsjFormatException#at(SemanticPath)}.
 */
class ProblemTest {

    private static final SemanticPath START = SemanticPath.of("/BG-13/BG-14/BT-73");

    @Test
    void aYearOfThreeDigitsIsTheDateCodeWithItsBounds() {
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> SemanticValue.ofDate(LocalDate.of(226, 1, 1)));
        Problem problem = refused.problem();
        assertEquals(Problem.Kind.DATA, problem.kind());
        assertEquals(Optional.of("ESJ-L2-DATE"), problem.code());
        assertEquals(Optional.empty(), problem.path());
        assertEquals(Optional.empty(), problem.term());
        assertEquals(Map.of("value", "226", "min", "1000", "max", "9999"), problem.arguments());
        assertEquals(List.of("value", "min", "max"), List.copyOf(problem.arguments().keySet()));
        assertEquals(refused.getMessage(), problem.message());
        assertEquals(Severity.ERROR, problem.severity());
        assertEquals(Optional.of(FindingCode.ESJ_L2_DATE), refused.code());
    }

    @Test
    void aWriterPlacesTheRefusalAndKeepsTheOriginalAsCause() {
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> SemanticValue.ofDate(LocalDate.of(226, 1, 1)));
        EsjFormatException placed = refused.at(START);
        assertSame(refused, placed.getCause());
        assertEquals(START, placed.path());
        assertEquals("", placed.subject());
        assertEquals(refused.code(), placed.code());
        assertEquals(refused.getMessage() + " (at /BG-13/BG-14/BT-73)", placed.getMessage());
        Problem problem = placed.problem();
        assertEquals(Optional.of(START), problem.path());
        assertEquals(Optional.of("BT-73"), problem.term());
        assertEquals(refused.problem().arguments(), problem.arguments());
        assertEquals(Optional.of("ESJ-L2-DATE"), problem.code());
    }

    @Test
    void aPlaceAlreadyNamedIsNeverOverwritten() {
        EsjFormatException placed = assertThrows(EsjFormatException.class,
                () -> SemanticValue.ofDate(LocalDate.of(226, 1, 1))).at(START);
        assertSame(placed, placed.at(SemanticPath.of("/BT-2")));
    }

    @Test
    void anEmptyComponentIsPlacedAtItsMember() {
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> SemanticValue.identifier("4000001123452", ""));
        assertEquals(Optional.of(FindingCode.ESJ_L1_EMPTY_STRING), refused.code());
        assertEquals(Map.of("member", "scheme"), refused.problem().arguments());
        EsjFormatException placed = refused.at(SemanticPath.of("/BT-29"));
        assertEquals("values[\"/BT-29\"].scheme", placed.subject());
        assertEquals(Optional.of(SemanticPath.of("/BT-29")), placed.problem().path());
        assertEquals("values[\"/BT-29\"].scheme",
                placed.problem().arguments().get("subject"));
    }

    @Test
    void emptyContentIsPlacedAtTheValueItself() {
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> SemanticValue.of(""));
        assertEquals("values[\"/BT-1\"]", refused.at(SemanticPath.of("/BT-1")).subject());
    }

    @Test
    void aSchemeVersionWithoutSchemeIsAValueMemberProblem() {
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> new SemanticValue("x", null, "1", null, null));
        assertEquals(Optional.of(FindingCode.ESJ_L1_VALUE_MEMBER), refused.code());
        assertEquals("values[\"/BT-29\"].schemeVersion",
                refused.at(SemanticPath.of("/BT-29")).subject());
    }

    @Test
    void aNumberBeyondTheBoundIsTheDecimalCodeWithoutTheNumber() {
        BigDecimal huge = new BigDecimal("1E+100");
        Problem problem = assertThrows(EsjFormatException.class,
                () -> SemanticValue.ofDecimal(huge)).problem();
        assertEquals(Optional.of("ESJ-L2-DECIMAL"), problem.code());
        assertEquals(Map.of("length", "101", "max", "64"), problem.arguments());
    }

    @Test
    void aTimeWithAFractionIsTheTimeCode() {
        Problem problem = assertThrows(EsjFormatException.class,
                () -> SemanticValue.ofTime(OffsetTime.of(10, 0, 0, 5, ZoneOffset.UTC))).problem();
        assertEquals(Optional.of("ESJ-L2-TIME"), problem.code());
        assertEquals("5", problem.arguments().get("nanoseconds"));
    }

    @Test
    void readingContentThatIsNoDateNamesTheContent() {
        Problem problem = assertThrows(EsjFormatException.class,
                () -> SemanticValue.of("2026-02-30").asDate()).problem();
        assertEquals(Optional.of("ESJ-L2-DATE"), problem.code());
        assertEquals("2026-02-30", problem.arguments().get("value"));
    }

    @Test
    void anArgumentIsEscapedAndHeldToAnExcerpt() {
        String content = "x".repeat(10_000) + "\n";
        Problem problem = assertThrows(EsjFormatException.class,
                () -> SemanticValue.of(content).asDecimal()).problem();
        String value = problem.arguments().get("value");
        assertTrue(value.length() < 200, () -> value.length() + " characters");
        assertTrue(!value.contains("\n"));
    }

    @Test
    void aBuilderRefusalNamesThePathItWasAskedFor() {
        SemanticPath group = SemanticPath.group("/BG-13");
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> SemanticDocument.builder().set(group, SemanticValue.of("x")));
        assertEquals(Optional.of(group), refused.problem().path());
        assertEquals(group, refused.path());
    }

    @Test
    void aLimitCarriesItsBound() {
        EsjLimitException limit = new EsjLimitException("too many values",
                new EsjLimitException.Bound("values", 100_000, "values"));
        Problem problem = limit.problem();
        assertEquals(Problem.Kind.LIMIT, problem.kind());
        assertEquals(Optional.of("ESJ-L1-LIMIT"), problem.code());
        assertEquals(Map.of("bound", "values", "limit", "100000", "unit", "values"),
                problem.arguments());
        assertEquals(Optional.empty(), problem.path());
    }

    @Test
    void aFindingOfLayerThreeAtTheTopNamesTheRootAndTheTerm() {
        Problem problem = Problem.of(new Finding(SemanticPath.root(), "BT-1",
                FindingCode.ESJ_L3_MISSING_TERM, Severity.ERROR, "BT-1 is missing"));
        assertEquals(Optional.of(SemanticPath.root()), problem.path());
        assertEquals(Optional.of("BT-1"), problem.term());
        assertEquals(Map.of(), problem.arguments());
        assertEquals(Problem.Kind.DATA, problem.kind());
    }

    @Test
    void aFindingAboutAMemberCarriesItAsSubject() {
        Problem problem = Problem.of(new Finding(SemanticPath.of("/BT-29"),
                "values[\"/BT-29\"].scheme", FindingCode.ESJ_L1_EMPTY_STRING, Severity.ERROR,
                "empty"));
        assertEquals(Optional.of(SemanticPath.of("/BT-29")), problem.path());
        assertEquals(Optional.of("BT-29"), problem.term());
        assertEquals(Map.of("subject", "values[\"/BT-29\"].scheme"), problem.arguments());
    }

    @Test
    void aFindingAboutTheWholeDocumentHasNoPlace() {
        Problem problem = Problem.of(new Finding(SemanticPath.root(), "",
                FindingCode.ESJ_L1_LIMIT, Severity.ERROR, "limit"));
        assertEquals(Optional.empty(), problem.path());
        assertEquals(Problem.Kind.LIMIT, problem.kind());
    }

    @Test
    void aProblemIsAValueThatCopiesWhatItIsGiven() {
        Map<String, String> arguments = new LinkedHashMap<>();
        arguments.put("value", "1");
        Problem problem = new Problem(Problem.Kind.DATA, Optional.of("X"), Severity.ERROR,
                Optional.empty(), Optional.empty(), List.of(), arguments, "m");
        arguments.put("other", "2");
        assertEquals(Map.of("value", "1"), problem.arguments());
        assertThrows(UnsupportedOperationException.class,
                () -> problem.arguments().put("x", "y"));
        assertThrows(IllegalArgumentException.class, () -> new Problem(Problem.Kind.DATA,
                Optional.of(""), Severity.ERROR, Optional.empty(), Optional.empty(), List.of(),
                Map.of(), "m"));
        assertThrows(IllegalArgumentException.class, () -> new Problem(Problem.Kind.DATA,
                Optional.empty(), Severity.ERROR, Optional.empty(), Optional.of(""), List.of(),
                Map.of(), "m"));
    }

    @Test
    void aProblemAndAPlacedRefusalSurviveSerialization() throws Exception {
        EsjFormatException placed = assertThrows(EsjFormatException.class,
                () -> SemanticValue.ofDate(LocalDate.of(226, 1, 1))).at(START);
        Problem problem = new Problem(Problem.Kind.DATA, Optional.of("ESJ-ARG-ORDER"),
                Severity.ERROR, Optional.of(START), Optional.of("BT-73"),
                List.of(SemanticPath.of("/BG-13/BG-14/BT-74"), SemanticPath.group("/BG-25/0")),
                Map.of("start", "2026-02-01"), "m");
        assertEquals(problem, roundTrip(problem));
        EsjFormatException read = (EsjFormatException) roundTrip(placed);
        assertEquals(placed.problem(), read.problem());
    }

    @Test
    void everyExceptionOfThisModuleHasAProblem() {
        assertEquals(Problem.Kind.INTERNAL, new EsjException("m") { }.problem().kind());
        assertEquals(Problem.Kind.DATA,
                new de.bsnsoft.esj.xml.XmlEncodingException("m", "UTF-8", "ISO-8859-1", true)
                        .problem().kind());
    }

    private static Object roundTrip(Object value) throws IOException, ClassNotFoundException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(value);
        }
        try (ObjectInputStream in = new ObjectInputStream(
                new ByteArrayInputStream(bytes.toByteArray()))) {
            return in.readObject();
        }
    }
}

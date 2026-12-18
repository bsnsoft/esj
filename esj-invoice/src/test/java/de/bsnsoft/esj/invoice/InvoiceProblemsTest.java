package de.bsnsoft.esj.invoice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.bsnsoft.esj.EsjFormatException;
import de.bsnsoft.esj.HasProblem;
import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.invoice.code.AllowanceReason;
import de.bsnsoft.esj.invoice.code.Country;
import de.bsnsoft.esj.invoice.code.CurrencyCode;
import de.bsnsoft.esj.invoice.code.Unit;
import de.bsnsoft.esj.typed.build.Profile;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A value the domain API refuses carries its problem as data: the code, the term, the path
 * where the term has one place, and the values a sentence about it needs.
 */
class InvoiceProblemsTest {

    private static final SemanticPath START = SemanticPath.of("/BG-13/BG-14/BT-73");

    @Test
    void theIncidentNamesTheStartOfTheInvoicingPeriod() {
        Draft draft = Invoice.draft(Profile.EN16931);
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> draft.period(BillingPeriod.of(LocalDate.of(226, 1, 1),
                        LocalDate.of(2026, 1, 31))));
        Problem problem = refused.problem();
        assertEquals(Problem.Kind.DATA, problem.kind());
        assertEquals(Optional.of("ESJ-L2-DATE"), problem.code());
        assertEquals(Optional.of(START), problem.path());
        assertEquals(Optional.of("BT-73"), problem.term());
        assertEquals(Map.of("value", "226", "min", "1000", "max", "9999"), problem.arguments());
        assertInstanceOf(EsjFormatException.class, refused.getCause());
    }

    @Test
    void aCallerReadsTheProblemAndNotTheMessage() {
        Draft draft = Invoice.draft(Profile.EN16931);
        LocalDate start = LocalDate.of(226, 1, 1);
        LocalDate end = LocalDate.of(2026, 1, 31);
        // docs/java-api.md: Errors
        Problem problem = null;
        try {
            draft.period(BillingPeriod.of(start, end));
        } catch (RuntimeException e) {
            if (!(e instanceof HasProblem refused)
                    || refused.problem().kind() != Problem.Kind.DATA) {
                throw e;
            }
            problem = refused.problem();
        }
        // end
        assertEquals(Optional.of("ESJ-L2-DATE"), problem.code());
        assertEquals(Optional.of(START), problem.path());
        assertEquals("226", problem.arguments().get("value"));
    }

    /**
     * A period is the invoicing period (BG-14) or a line period (BG-26), and the record
     * does not know which: a place it named would mark the wrong field for one of them.
     */
    @Test
    void aPeriodThatEndsBeforeItStartsIsOutOfOrderAndNamesNoPlace() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> BillingPeriod.of(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 31)));
        Problem problem = assertInstanceOf(InvoiceArgumentException.class, refused).problem();
        assertEquals(Problem.Kind.DATA, problem.kind());
        assertEquals(Optional.of("ESJ-ARG-ORDER"), problem.code());
        assertEquals(Optional.empty(), problem.path());
        assertEquals(Optional.empty(), problem.term());
        assertEquals(List.of(), problem.related());
        assertEquals(List.of("start", "end"), List.copyOf(problem.arguments().keySet()));
        assertEquals(Map.of("start", "2026-02-01", "end", "2026-01-31"), problem.arguments());
        assertEquals(refused.getMessage(), problem.message());
    }

    @Test
    void aPeriodWithNeitherEndIsMissingAndNamesNoPlace() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> new BillingPeriod(Optional.empty(), Optional.empty()));
        Problem problem = assertInstanceOf(InvoiceArgumentException.class, refused).problem();
        assertEquals(Optional.of("ESJ-ARG-MISSING"), problem.code());
        assertEquals(Optional.empty(), problem.path());
        assertEquals(Optional.empty(), problem.term());
        assertEquals(List.of(), problem.related());
        assertEquals(Map.of(), problem.arguments());
    }

    @Test
    void aBlankTextNamesTheMemberItWasGivenFor() {
        Problem problem = problem(() -> Line.of(" "));
        assertEquals(Optional.of("ESJ-ARG-MISSING"), problem.code());
        assertEquals(Map.of("member", "name"), problem.arguments());
        assertEquals(Optional.empty(), problem.path());
    }

    @Test
    void aNumberThatIsNoDecimalIsTheDecimalCode() {
        Problem problem = problem(() -> Line.of("Sensor").unitPrice("12,50"));
        assertEquals(Optional.of("ESJ-L2-DECIMAL"), problem.code());
        assertEquals("12,50", problem.arguments().get("value"));
    }

    @Test
    void aBaseQuantityOfZeroIsOutOfRange() {
        Problem problem = problem(() -> Line.of("Sensor").baseQuantity(BigDecimal.ZERO));
        assertEquals(Optional.of("ESJ-ARG-RANGE"), problem.code());
        assertEquals(Optional.of("BT-149"), problem.term());
        assertEquals(Optional.empty(), problem.path());
        assertEquals(Map.of("value", "0", "above", "0"), problem.arguments());
    }

    @Test
    void negativePaymentDaysAreOutOfRangeAtTheDueDate() {
        Problem problem = problem(() -> PaymentTerms.days(-3));
        assertEquals(Optional.of("ESJ-ARG-RANGE"), problem.code());
        assertEquals(Optional.of(SemanticPath.of("/BT-9")), problem.path());
        assertEquals(Map.of("value", "-3", "min", "0"), problem.arguments());
    }

    @Test
    void aSecondBuyerIdentifierIsTheCardinalityCode() {
        Party party = Party.named("Muster AG").identifier("1", "0088").identifier("2", "0088");
        Problem problem = problem(() -> Invoice.draft(Profile.EN16931).buyer(party));
        assertEquals(Optional.of("ESJ-L3-MAX-CARDINALITY"), problem.code());
        assertEquals(Optional.of(SemanticPath.group("/BG-7")), problem.path());
        assertEquals(Optional.of("BT-46"), problem.term());
        assertEquals(Map.of("max", "1", "count", "2"), problem.arguments());
    }

    @Test
    void aMemberThePayeeHasNoTermForIsNotAllowed() {
        Problem problem = problem(() -> Invoice.draft(Profile.EN16931)
                .payee(Party.named("Factor GmbH").vatId("DE123456789")));
        assertEquals(Optional.of("ESJ-ARG-NOT-ALLOWED"), problem.code());
        assertEquals(Optional.of(SemanticPath.group("/BG-10")), problem.path());
        assertEquals(Optional.of("BT-31"), problem.term());
        assertEquals(Map.of("member", "vatId"), problem.arguments());
    }

    @Test
    void aDocumentLevelAllowanceWithoutVatNamesItsInstance() {
        Draft draft = Invoice.draft(Profile.EN16931)
                .allowance(Allowance.amount("1", AllowanceReason.DISCOUNT).vat(Vat.standard(19)));
        Problem problem = problem(() -> draft.allowance(
                Allowance.amount("2", AllowanceReason.DISCOUNT)));
        assertEquals(Optional.of("ESJ-ARG-MISSING"), problem.code());
        assertEquals(Optional.of(SemanticPath.group("/BG-20/1")), problem.path());
        assertEquals(Optional.of("BT-95"), problem.term());
    }

    @Test
    void aLinePercentageWithoutBaseNamesTheLineAllowance() {
        Problem problem = problem(() -> Invoice.draft(Profile.EN16931).number("RE-1")
                .issued(LocalDate.of(2026, 5, 12)).currency(CurrencyCode.EUR)
                .seller(Party.named("Example GmbH").vatId("DE123456789")
                        .address(Address.in(Country.DE)))
                .buyer(Party.named("Muster AG").address(Address.in(Country.DE)))
                .line(Line.of("Sensor").quantity(2, Unit.PIECE).vat(Vat.standard(19))
                        .allowance(Allowance.percent(10, AllowanceReason.DISCOUNT)))
                .build());
        assertEquals(Optional.of("ESJ-ARG-MISSING"), problem.code());
        assertEquals(Optional.of(SemanticPath.group("/BG-25/0/BG-27/0")), problem.path());
        assertEquals(Optional.of("BT-137"), problem.term());
    }

    @Test
    void anEmptyEmbeddedDocumentIsMissingItsBytes() {
        Problem problem = problem(() -> Attachment.embedded("A-1", new byte[0],
                "application/pdf", "a.pdf"));
        assertEquals(Optional.of("ESJ-ARG-MISSING"), problem.code());
        assertEquals(Optional.of("BT-125"), problem.term());
    }

    private static Problem problem(Runnable call) {
        RuntimeException refused = assertThrows(RuntimeException.class, call::run);
        assertInstanceOf(IllegalArgumentException.class, refused);
        return assertInstanceOf(HasProblem.class, refused).problem();
    }
}

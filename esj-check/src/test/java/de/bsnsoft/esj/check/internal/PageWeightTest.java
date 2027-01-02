package de.bsnsoft.esj.check.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.check.internal.AnswerRules.PageRow;
import de.bsnsoft.esj.check.internal.AnswerRules.Weight;
import de.bsnsoft.esj.pdf.PageCheck;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * The table of weights of {@link AnswerRules}: every row on values made up for it, and the
 * weight of each kind of value once.
 */
class PageWeightTest {

    private static final String DE = "DE89370400440532013000";
    private static final String DE_2 = "DE12500105170648489890";
    private static final String LT = "LT121000011101001000";

    private static PageCheck iban(String value, PageCheck.Status status, String... others) {
        return check(PageCheck.Kind.IBAN, "/BG-16/BG-17/0/BT-84", value, status, others);
    }

    private static PageCheck check(PageCheck.Kind kind, String path, String value,
                                   PageCheck.Status status, String... others) {
        return new PageCheck(kind, SemanticPath.of(path), value, status, Optional.empty(), 0,
                List.of(), List.of(others), List.of(), OptionalInt.empty(), OptionalInt.empty());
    }

    private static Optional<PageRow> row(PageCheck value, PageCheck... all) {
        return AnswerRules.row(value, List.of(all));
    }

    @Test
    void theTableHasAReasonInEveryRowAndEveryWeight() {
        for (PageRow row : PageRow.values()) {
            assertFalse(row.reason().isBlank(), row.name());
            assertFalse(row.reason().contains("\n"), row.name());
        }
        assertEquals(Set.of(Weight.values()), Arrays.stream(PageRow.values())
                .map(PageRow::weight).collect(Collectors.toSet()));
    }

    @Test
    void aForeignAccountOnThePageIsAnAlert() {
        PageCheck data = iban(DE, PageCheck.Status.MISSING, LT);
        assertEquals(Optional.of(PageRow.ACCOUNT_ABROAD), row(data, data));
        assertEquals(Weight.ALERT, PageRow.ACCOUNT_ABROAD.weight());
    }

    @Test
    void aForeignAccountInTheDataIsAnAlertToo() {
        PageCheck data = iban(LT, PageCheck.Status.MISSING, DE);
        assertEquals(Optional.of(PageRow.ACCOUNT_ABROAD), row(data, data));
    }

    @Test
    void theCountryIsReadWithoutRegardToCase() {
        PageCheck data = iban("de89370400440532013000", PageCheck.Status.MISSING, DE_2);
        assertEquals(Optional.of(PageRow.ACCOUNT_OTHER), row(data, data));
    }

    @Test
    void anotherAccountOfTheDataOnThePageDoesNotHideTheForeignOne() {
        PageCheck found = iban(DE, PageCheck.Status.FOUND);
        PageCheck missing = iban(LT, PageCheck.Status.MISSING);
        assertEquals(Optional.of(PageRow.ACCOUNT_ABROAD), row(missing, found, missing));
        assertEquals(Optional.empty(), row(found, found, missing));
    }

    @Test
    void anotherAccountInTheSameCountryIsAPoint() {
        PageCheck data = iban(DE, PageCheck.Status.MISSING, DE_2);
        assertEquals(Optional.of(PageRow.ACCOUNT_OTHER), row(data, data));
        assertEquals(Weight.POINT, PageRow.ACCOUNT_OTHER.weight());
    }

    @Test
    void noAccountOnThePageIsAPoint() {
        PageCheck data = iban(DE, PageCheck.Status.MISSING);
        assertEquals(Optional.of(PageRow.ACCOUNT_OTHER), row(data, data));
    }

    @Test
    void theAccountOfTheDataWithOthersBesideWeighsNothing() {
        PageCheck same = iban(DE, PageCheck.Status.FOUND, DE_2);
        assertEquals(Optional.of(PageRow.ACCOUNT_BESIDE), row(same, same));
        PageCheck abroad = iban(DE, PageCheck.Status.FOUND, LT);
        assertEquals(Optional.of(PageRow.ACCOUNT_BESIDE), row(abroad, abroad));
        assertEquals(Weight.NOTHING, PageRow.ACCOUNT_BESIDE.weight());
    }

    @Test
    void anAccountNotComparedWeighsNothing() {
        PageCheck data = iban(DE, PageCheck.Status.NOT_COMPARED, LT);
        assertEquals(Optional.empty(), row(data, data));
    }

    @Test
    void everyAmountIsAPoint() {
        for (PageCheck.Kind kind : List.of(PageCheck.Kind.NET_TOTAL, PageCheck.Kind.GROSS_TOTAL,
                PageCheck.Kind.AMOUNT_DUE, PageCheck.Kind.VAT_TOTAL, PageCheck.Kind.VAT_AMOUNT)) {
            PageCheck value = check(kind, "/BG-22/BT-109", "100.00", PageCheck.Status.MISSING);
            assertEquals(Optional.of(PageRow.AMOUNT), row(value, value), kind.name());
        }
        assertEquals(Weight.POINT, PageRow.AMOUNT.weight());
    }

    @Test
    void theInvoiceNumberIsAPoint() {
        PageCheck value = check(PageCheck.Kind.INVOICE_NUMBER, "/BT-1", "RE-1",
                PageCheck.Status.MISSING);
        assertEquals(Optional.of(PageRow.INVOICE_NUMBER), row(value, value));
        assertEquals(Weight.POINT, PageRow.INVOICE_NUMBER.weight());
    }

    @Test
    void everyDateAndTheRateIsARemark() {
        for (PageCheck.Kind kind : List.of(PageCheck.Kind.INVOICE_DATE,
                PageCheck.Kind.DELIVERY_DATE, PageCheck.Kind.PERIOD_START,
                PageCheck.Kind.PERIOD_END, PageCheck.Kind.DUE_DATE, PageCheck.Kind.VAT_RATE)) {
            PageCheck value = check(kind, "/BT-2", "2026-02-03", PageCheck.Status.MISSING);
            assertEquals(Optional.of(PageRow.DATE_OR_RATE), row(value, value), kind.name());
        }
        assertEquals(Weight.REMARK, PageRow.DATE_OR_RATE.weight());
    }

    @Test
    void aValueOnThePageWeighsNothing() {
        for (PageCheck.Kind kind : PageCheck.Kind.values()) {
            if (kind == PageCheck.Kind.IBAN) {
                continue;
            }
            PageCheck value = check(kind, "/BT-1", "1", PageCheck.Status.FOUND);
            assertEquals(Optional.empty(), row(value, value), kind.name());
        }
    }

    @Test
    void everyKindHasAWeight() {
        for (PageCheck.Kind kind : PageCheck.Kind.values()) {
            PageCheck value = check(kind, "/BT-1", kind == PageCheck.Kind.IBAN ? DE : "1",
                    PageCheck.Status.MISSING);
            assertTrue(row(value, value).isPresent(), kind.name());
        }
    }
}

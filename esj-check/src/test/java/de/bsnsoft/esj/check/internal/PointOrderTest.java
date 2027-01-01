package de.bsnsoft.esj.check.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.bsnsoft.esj.check.AnswerPoint;
import de.bsnsoft.esj.check.AnswerText;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Money first: another account, amounts, tax, mandatory data, the rest. */
class PointOrderTest {

    private static AnswerPoint point(AnswerPoint.Topic topic, String rule, String... paths) {
        AnswerText words = new AnswerText(rule, rule);
        return new AnswerPoint(topic, Optional.of(rule), List.of(paths), words, words,
                Optional.empty(), List.of(), Optional.empty());
    }

    @Test
    void theAccountComesFirstThenAmountsTaxMandatoryDataAndTheRest() {
        AnswerPoint rest = point(AnswerPoint.Topic.SIGNATURE, "signature");
        AnswerPoint mandatory = point(AnswerPoint.Topic.RULE, "BR-07", "/BG-7/BT-44");
        AnswerPoint missingField = point(AnswerPoint.Topic.RULE, "ESJ-L3-MISSING-TERM",
                "/BG-25/0");
        AnswerPoint tax = point(AnswerPoint.Topic.RULE, "BR-CO-17", "/BG-23/0/BT-117");
        AnswerPoint category = point(AnswerPoint.Topic.RULE, "BR-S-08", "/BG-23/0/BT-116");
        AnswerPoint amount = point(AnswerPoint.Topic.RULE, "BR-CO-15", "/BG-22/BT-112");
        AnswerPoint decimals = point(AnswerPoint.Topic.RULE, "BR-DEC-23", "/BG-25/0/BT-131");
        AnswerPoint pageAmount = point(AnswerPoint.Topic.PAGE_VALUE, "PAGE-VALUE-MISSING",
                "/BG-22/BT-115");
        AnswerPoint pageDate = point(AnswerPoint.Topic.PAGE_VALUE, "PAGE-VALUE-MISSING",
                "/BT-2");
        AnswerPoint noAccount = point(AnswerPoint.Topic.RULE, "BR-61", "/BG-16/0/BT-81");
        AnswerPoint otherAccount = point(AnswerPoint.Topic.PAGE_ACCOUNT, "PAGE-IBAN-OTHER",
                "/BG-16/0/BG-17/0/BT-84");

        List<AnswerPoint> sorted = PointOrder.sort(List.of(rest, mandatory, missingField, tax,
                category, pageDate, amount, decimals, pageAmount, noAccount, otherAccount));

        assertEquals(List.of(noAccount, otherAccount, amount, decimals, pageAmount, tax,
                category, mandatory, missingField, pageDate, rest), sorted);
    }

    @Test
    void activeContentComesAfterAccountsAndAmountsAndBeforeTax() {
        AnswerPoint active = point(AnswerPoint.Topic.CONTAINER, "PDF-ACTIVE-CONTENT");
        AnswerPoint container = point(AnswerPoint.Topic.CONTAINER, "PDF-EMBEDDED-SEVERAL");
        AnswerPoint tax = point(AnswerPoint.Topic.RULE, "BR-CO-17", "/BG-23/0/BT-117");
        AnswerPoint amount = point(AnswerPoint.Topic.RULE, "BR-CO-15", "/BG-22/BT-112");
        AnswerPoint otherAccount = point(AnswerPoint.Topic.PAGE_ACCOUNT, "PAGE-IBAN-OTHER");

        assertEquals(List.of(otherAccount, amount, active, tax, container),
                PointOrder.sort(List.of(container, tax, active, amount, otherAccount)));
    }

    @Test
    void theGroupsAreNumberedInThatOrder() {
        assertEquals(0, PointOrder.rank(point(AnswerPoint.Topic.PAGE_ACCOUNT, "x")));
        assertEquals(1, PointOrder.rank(point(AnswerPoint.Topic.RULE, "BR-CO-10")));
        assertEquals(2, PointOrder.rank(point(AnswerPoint.Topic.RULE, "BR-AE-10")));
        assertEquals(3, PointOrder.rank(point(AnswerPoint.Topic.RULE, "BR-CO-26")));
        assertEquals(4, PointOrder.rank(point(AnswerPoint.Topic.PROFILE_RULE, "BR-DE-15")));
        assertEquals(4, PointOrder.rank(point(AnswerPoint.Topic.SCHEMA, "schema")));
    }
}

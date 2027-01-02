package de.bsnsoft.esj.check.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.check.AnswerKind;
import de.bsnsoft.esj.check.AnswerPoint;
import de.bsnsoft.esj.check.AnswerText;
import de.bsnsoft.esj.check.NoInvoiceReason;
import de.bsnsoft.esj.check.RuleState;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/**
 * The table of {@code docs/answer.md}: every row of it at least once, on points that are
 * already worded, so that the choice is tested apart from the words.
 */
class AnswerRulesTest {

    private static AnswerPoint point(AnswerPoint.Topic topic, String name) {
        return new AnswerPoint(topic, Optional.of(name), List.of(), new AnswerText(name, name),
                new AnswerText(name, name), Optional.of(new AnswerText("ask " + name,
                        "ask " + name)), List.of(), Optional.empty());
    }

    private static final AnswerPoint SCHEMA = point(AnswerPoint.Topic.SCHEMA, "schema");
    private static final AnswerPoint BR_CO_15 = point(AnswerPoint.Topic.RULE, "BR-CO-15");
    private static final AnswerPoint BR_CO_14 = point(AnswerPoint.Topic.RULE, "BR-CO-14");
    private static final AnswerPoint PROFILE = point(AnswerPoint.Topic.PROFILE_RULE, "BR-DE-15");
    private static final AnswerPoint PROFILE_ALONE =
            point(AnswerPoint.Topic.PROFILE_RULE, "BR-DE-15 alone");
    private static final AnswerPoint EXTENSION = point(AnswerPoint.Topic.EXTENSION, "ext");
    private static final AnswerPoint SEVERAL = point(AnswerPoint.Topic.SEVERAL_INVOICES, "sev");
    private static final AnswerPoint ACCOUNT = point(AnswerPoint.Topic.PAGE_ACCOUNT, "account");
    private static final AnswerPoint VALUE = point(AnswerPoint.Topic.PAGE_VALUE, "value");
    private static final AnswerPoint ABROAD = point(AnswerPoint.Topic.PAGE_ACCOUNT, "abroad");
    private static final AnswerPoint REMARK = point(AnswerPoint.Topic.PAGE_VALUE, "remark");
    private static final AnswerPoint SIGNATURE = point(AnswerPoint.Topic.SIGNATURE, "sig");
    private static final AnswerPoint CONTAINER = point(AnswerPoint.Topic.CONTAINER, "cont");

    /** Facts of a run that met everything, changed by the function. */
    private static AnswerRules.Derived derive(UnaryOperator<Builder> change) {
        return AnswerRules.derive(change.apply(new Builder()).facts());
    }

    @Test
    void row1NoEInvoiceAsksNothingElse() {
        AnswerRules.Derived derived = derive(b -> b.noInvoice(NoInvoiceReason.ZUGFERD_1)
                .coreRules(BR_CO_15).accounts(ACCOUNT));
        assertEquals(AnswerKind.NO_INVOICE, derived.kind());
        assertEquals(List.of(), derived.points());
        assertEquals(List.of("detail.no-invoice.zugferd-1"), derived.details());
    }

    @Test
    void row3XmlItsSchemaRefusesAsksForACorrection() {
        AnswerRules.Derived derived = derive(b -> b.unreadable(SCHEMA).core(null)
                .gaps(AnswerRules.Gap.LEFT_OUT));
        assertEquals(AnswerKind.CORRECTION, derived.kind());
        assertEquals(List.of(SCHEMA), derived.points());
        assertEquals(List.of(), derived.details(), "what did not run after it is no gap");
    }

    @Test
    void row4AProfileThatAllowsTheDepartureMakesNoPoint() {
        AnswerRules.Derived derived = derive(b -> b.core(RuleState.VIOLATED)
                .profile(RuleState.MET).coreRules(BR_CO_15).relaxed("relaxed"));
        assertEquals(AnswerKind.CLEAR, derived.kind());
        assertEquals(List.of(), derived.points());
        assertEquals(List.of("relaxed"), derived.details());
    }

    @Test
    void row5AnExtensionWithoutRulesIsOnePointToReview() {
        AnswerRules.Derived derived = derive(b -> b.core(RuleState.VIOLATED)
                .profile(RuleState.NOT_DECIDED).coreRules(BR_CO_15).extension(EXTENSION));
        assertEquals(AnswerKind.REVIEW, derived.kind());
        assertEquals(List.of(EXTENSION.withoutRequest()), derived.points());
    }

    @Test
    void row6ABrokenRuleOfTheStandardAsksForACorrectionOnePointPerRule() {
        AnswerRules.Derived derived = derive(b -> b.core(RuleState.VIOLATED)
                .profile(RuleState.VIOLATED).coreRules(BR_CO_14, BR_CO_15)
                .profileRules(PROFILE).profileAlone(PROFILE_ALONE));
        assertEquals(AnswerKind.CORRECTION, derived.kind());
        // Money first: the amount (BR-CO-15) before the tax (BR-CO-14).
        assertEquals(List.of(BR_CO_15, BR_CO_14, PROFILE), derived.points());
        assertTrue(derived.points().get(0).request().isPresent(),
                "a correction keeps the text for the supplier");
    }

    @Test
    void row7SeveralInvoicesInOnePdfAreAPoint() {
        AnswerRules.Derived derived = derive(b -> b.several(SEVERAL));
        assertEquals(AnswerKind.REVIEW, derived.kind());
        assertEquals(List.of(SEVERAL.withoutRequest()), derived.points());
    }

    @Test
    void row8TheStandardKeptAndTheProfileBrokenIsAPointToReview() {
        AnswerRules.Derived derived = derive(b -> b.profile(RuleState.VIOLATED)
                .profileRules(PROFILE).profileAlone(PROFILE_ALONE));
        assertEquals(AnswerKind.REVIEW, derived.kind());
        assertEquals(List.of(PROFILE_ALONE.withoutRequest()), derived.points());
    }

    @Test
    void row9AnotherAccountComesFirstAndEveryMissingValueIsAPoint() {
        AnswerRules.Derived derived = derive(b -> b.core(RuleState.VIOLATED)
                .coreRules(BR_CO_15).accounts(ACCOUNT).pageValues(VALUE));
        assertEquals(AnswerKind.CORRECTION, derived.kind());
        assertEquals(List.of(ACCOUNT, BR_CO_15, VALUE), derived.points());
        assertEquals(AnswerKind.REVIEW, derive(b -> b.pageValues(VALUE)).kind());
    }

    @Test
    void row10ASignatureThatDoesNotHoldIsAPoint() {
        AnswerRules.Derived derived = derive(b -> b.signature(SIGNATURE));
        assertEquals(AnswerKind.REVIEW, derived.kind());
        assertEquals(List.of(SIGNATURE.withoutRequest()), derived.points());
    }

    @Test
    void row11AnUnsafeAttachmentIsAPointAndMetadataOnlyADetail() {
        assertEquals(List.of(CONTAINER.withoutRequest()),
                derive(b -> b.container(CONTAINER)).points());
        AnswerRules.Derived metadata = derive(b -> b.notes("detail.metadata"));
        assertEquals(AnswerKind.CLEAR, metadata.kind());
        assertEquals(List.of("detail.metadata"), metadata.details());
    }

    @Test
    void row12PointsWithoutACorrectionAreToReviewAndCarryNoRequest() {
        AnswerRules.Derived derived = derive(b -> b.accounts(ACCOUNT).signature(SIGNATURE)
                .container(CONTAINER));
        assertEquals(AnswerKind.REVIEW, derived.kind());
        assertEquals(List.of(ACCOUNT.withoutRequest(), SIGNATURE.withoutRequest(),
                CONTAINER.withoutRequest()), derived.points());
        assertTrue(derived.points().stream().allMatch(p -> p.request().isEmpty()));
    }

    @Test
    void row13APartLeftOutMakesItPartialAndAnEarlierAnswerStands() {
        AnswerRules.Derived left = derive(b -> b.gaps(AnswerRules.Gap.LEFT_OUT));
        assertEquals(AnswerKind.PARTIAL, left.kind());
        assertEquals(List.of("detail.left-out"), left.details());

        AnswerRules.Derived limit = derive(b -> b.core(null).profile(null));
        assertEquals(AnswerKind.PARTIAL, limit.kind());
        assertEquals(List.of("detail.limit"), limit.details());

        AnswerRules.Derived edition = derive(b -> b.core(RuleState.NOT_DECIDED)
                .gaps(AnswerRules.Gap.EDITION));
        assertEquals(AnswerKind.PARTIAL, edition.kind());

        AnswerRules.Derived correction = derive(b -> b.core(RuleState.VIOLATED)
                .coreRules(BR_CO_15).gaps(AnswerRules.Gap.LEFT_OUT));
        assertEquals(AnswerKind.CORRECTION, correction.kind());
        assertEquals(List.of("detail.left-out"), correction.details());

        AnswerRules.Derived review = derive(b -> b.signature(SIGNATURE)
                .gaps(AnswerRules.Gap.LIMIT));
        assertEquals(AnswerKind.REVIEW, review.kind());
    }

    @Test
    void row14NothingFoundIsClearAndAProfileWithoutRulesIsADetail() {
        AnswerRules.Derived derived = derive(b -> b.notes("detail.profile-unchecked"));
        assertEquals(AnswerKind.CLEAR, derived.kind());
        assertEquals(List.of(), derived.points());
        assertEquals(List.of("detail.profile-unchecked"), derived.details());
    }

    @Test
    void row2AnAccountInAnotherCountryWarnsBeforeEveryOtherAnswer() {
        AnswerRules.Derived derived = derive(b -> b.core(RuleState.VIOLATED)
                .coreRules(BR_CO_15).alerts(ABROAD).pageValues(VALUE).remarks(REMARK));
        assertEquals(AnswerKind.DO_NOT_PAY, derived.kind());
        assertEquals(List.of(ABROAD.withoutRequest(), BR_CO_15.withoutRequest(),
                VALUE.withoutRequest()), derived.points(), "the correction points stand below");
        assertTrue(derived.points().stream().allMatch(p -> p.request().isEmpty()),
                "no text for the supplier, who may be the one that forged it");
        assertEquals(List.of(REMARK), derived.remarks());
        assertEquals(AnswerKind.NO_INVOICE, derive(b -> b.noInvoice(NoInvoiceReason.ZUGFERD_1)
                .alerts(ABROAD)).kind());
        assertEquals(AnswerKind.DO_NOT_PAY, derive(b -> b.alerts(ABROAD)
                .gaps(AnswerRules.Gap.LIMIT)).kind(), "a part left out does not hide it");
    }

    @Test
    void smallDifferencesAloneLeaveTheAnswerClear() {
        AnswerRules.Derived derived = derive(b -> b.remarks(REMARK));
        assertEquals(AnswerKind.CLEAR, derived.kind());
        assertEquals(List.of(), derived.points());
        assertEquals(List.of(REMARK), derived.remarks());
        assertEquals(List.of(REMARK), derive(b -> b.signature(SIGNATURE).remarks(REMARK))
                .remarks());
        assertEquals(List.of(), derive(b -> b.noInvoice(NoInvoiceReason.ZUGFERD_1)
                .remarks(REMARK)).remarks());
    }

    /** Facts of a run that met everything, to change one fact at a time. */
    private static final class Builder {
        private Optional<NoInvoiceReason> noInvoice = Optional.empty();
        private List<AnswerPoint> unreadable = List.of();
        private RuleState core = RuleState.MET;
        private RuleState profile = RuleState.NONE;
        private Optional<AnswerPoint> extension = Optional.empty();
        private List<AnswerPoint> coreRules = List.of();
        private List<AnswerPoint> profileRules = List.of();
        private List<AnswerPoint> profileAlone = List.of();
        private Optional<AnswerPoint> several = Optional.empty();
        private List<AnswerPoint> alerts = List.of();
        private List<AnswerPoint> accounts = List.of();
        private List<AnswerPoint> pageValues = List.of();
        private List<AnswerPoint> remarks = List.of();
        private Optional<AnswerPoint> signature = Optional.empty();
        private List<AnswerPoint> container = List.of();
        private List<AnswerRules.Gap> gaps = List.of();
        private Optional<String> relaxed = Optional.empty();
        private List<String> notes = List.of();

        Builder noInvoice(NoInvoiceReason value) {
            noInvoice = Optional.of(value);
            return this;
        }

        Builder unreadable(AnswerPoint... value) {
            unreadable = List.of(value);
            return this;
        }

        Builder core(RuleState value) {
            core = value;
            return this;
        }

        Builder profile(RuleState value) {
            profile = value;
            return this;
        }

        Builder extension(AnswerPoint value) {
            extension = Optional.of(value);
            return this;
        }

        Builder coreRules(AnswerPoint... value) {
            coreRules = List.of(value);
            return this;
        }

        Builder profileRules(AnswerPoint... value) {
            profileRules = List.of(value);
            return this;
        }

        Builder profileAlone(AnswerPoint... value) {
            profileAlone = List.of(value);
            return this;
        }

        Builder several(AnswerPoint value) {
            several = Optional.of(value);
            return this;
        }

        Builder alerts(AnswerPoint... value) {
            alerts = List.of(value);
            return this;
        }

        Builder remarks(AnswerPoint... value) {
            remarks = List.of(value);
            return this;
        }

        Builder accounts(AnswerPoint... value) {
            accounts = List.of(value);
            return this;
        }

        Builder pageValues(AnswerPoint... value) {
            pageValues = List.of(value);
            return this;
        }

        Builder signature(AnswerPoint value) {
            signature = Optional.of(value);
            return this;
        }

        Builder container(AnswerPoint... value) {
            container = List.of(value);
            return this;
        }

        Builder gaps(AnswerRules.Gap... value) {
            gaps = List.of(value);
            return this;
        }

        Builder relaxed(String value) {
            relaxed = Optional.of(value);
            return this;
        }

        Builder notes(String... value) {
            notes = List.of(value);
            return this;
        }

        AnswerRules.Facts facts() {
            return new AnswerRules.Facts(noInvoice, unreadable, Optional.ofNullable(core),
                    Optional.ofNullable(profile), extension, coreRules, profileRules,
                    profileAlone, several, alerts, accounts, pageValues, remarks, signature,
                    container, gaps, relaxed, notes);
        }
    }
}

package de.bsnsoft.esj.internal.report;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Whether the values of an invoice stand in the text of the PDF pages it came with, in the
 * form a report and the page of {@code esj view} are written from.
 *
 * <p>It stands beside the {@link ValidationOutcome.Block blocks} of a run and is none of
 * them: a block carries findings that weigh for the verdict, and nothing here does. What it
 * found is a finding all the same, and a report lists and counts it as one.
 *
 * @param state    what the comparison came to over every value
 * @param reason   why nothing was compared, for {@link State#NOT_COMPARED}
 * @param currency the currency of the invoice (BT-5), empty where the document names none
 * @param values   what became of each value, in report order
 * @param findings what a person is told about it, the most important first
 */
public record PageComparison(State state,
                             Optional<Reason> reason,
                             String currency,
                             List<Value> values,
                             List<ValidationOutcome.Finding> findings) {

    /**
     * Copies the lists and refuses a missing member.
     *
     * @param state    what the comparison came to over every value
     * @param reason   why nothing was compared
     * @param currency the currency of the invoice, or an empty text
     * @param values   what became of each value
     * @param findings what a person is told about it
     */
    public PageComparison {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(currency, "currency");
        values = List.copyOf(values);
        findings = List.copyOf(findings);
    }

    /**
     * Returns the values that are not on the pages.
     *
     * @return the values with {@link State#MISMATCH}, in report order
     */
    public List<Value> missing() {
        return values.stream().filter(value -> value.state() == State.MISMATCH).toList();
    }

    /**
     * Returns what a payment depends on and was not compared: an account, the total with VAT
     * and the amount due.
     *
     * @return the values, in report order
     */
    public List<Value> openPayment() {
        return values.stream().filter(value -> value.state() == State.NOT_COMPARED
                && switch (value.kind()) {
                    case IBAN, GROSS_TOTAL, AMOUNT_DUE -> true;
                    default -> false;
                }).toList();
    }

    /** What a comparison came to, of one value or of all of them. */
    public enum State {

        /** It is on a page; of all values, each one that was compared is. */
        MATCH,

        /** It is on no page; of all values, at least one is. */
        MISMATCH,

        /**
         * Nothing can be said, and the reason says why; of all values, also where an account
         * or an amount to pay was not compared and nothing is missing.
         */
        NOT_COMPARED
    }

    /** What a value is. */
    public enum Kind {

        /** An account the invoice is paid to (BT-84). */
        IBAN,

        /** The invoice number (BT-1). */
        INVOICE_NUMBER,

        /** The invoice date (BT-2). */
        INVOICE_DATE,

        /** The total without VAT (BT-109). */
        NET_TOTAL,

        /** The total with VAT (BT-112). */
        GROSS_TOTAL,

        /** The amount due (BT-115). */
        AMOUNT_DUE,

        /** The VAT total (BT-110). */
        VAT_TOTAL,

        /** The VAT amount of one breakdown (BT-117). */
        VAT_AMOUNT,

        /** The VAT rate of one breakdown (BT-119). */
        VAT_RATE,

        /** The delivery date (BT-72). */
        DELIVERY_DATE,

        /** The first day of the invoicing period (BT-73). */
        PERIOD_START,

        /** The last day of the invoicing period (BT-74). */
        PERIOD_END,

        /** The due date (BT-9). */
        DUE_DATE
    }

    /** Why a value, or all of them, could not be compared. */
    public enum Reason {

        /** A page shows something and carries no text: a scan. */
        NO_TEXT,

        /** A page carries text in a font that does not say which characters it draws. */
        UNREADABLE_TEXT,

        /** A bound of the check was reached before every page was read. */
        BOUND,

        /** The pages could not be read. */
        FAILED,

        /** The invoice states none of the values this check looks for. */
        NO_VALUES,

        /** The account number of the invoice is no IBAN. */
        NOT_AN_IBAN,

        /** The invoice states something else than a value of this kind. */
        NOT_A_VALUE,

        /** The number of a VAT rate stands on a page without a percent sign beside it. */
        NO_PERCENT_SIGN,

        /** The number of a whole amount stands on a page without a currency beside it. */
        NO_CURRENCY,

        /** The number stands on a page right behind another one, and may be the end of it. */
        NUMBER_BEFORE,

        /** A page writes a date with the name of a month this check does not know. */
        UNKNOWN_MONTH,

        /** The value may be part of a picture or a drawing, such as a letterhead. */
        IN_A_PICTURE,

        /** The file leaves it to the viewer to draw its form fields, or a note on a page. */
        FORM_FIELDS,

        /** The value stands on a page where nobody sees it. */
        INVISIBLE,

        /** Of a due date that was found: as a number of days from the invoice date. */
        PAYMENT_PERIOD,

        /** Of a due date: it ends a cash discount, and the pages grant longer without it. */
        CASH_DISCOUNT,

        /** Of a due date: the pages state the terms of payment in other words. */
        NO_PAYMENT_PERIOD,

        /** Of a due date: it is the invoice date. */
        INVOICE_DAY,

        /** Of a time of supply that was found: the pages name the month it lies in. */
        MONTH,

        /** Of a delivery date that was found: the pages name a range of dates it lies in. */
        IN_A_RANGE,

        /** Of a time of supply: the pages name no date apart from those of other values. */
        NO_OTHER_DATE
    }

    /**
     * What became of one value of the invoice.
     *
     * @param kind   what it is
     * @param value  the value, as the document carries it
     * @param state  whether it is on a page
     * @param reason why it was not compared, or why what is there does not count
     * @param pages  the pages it is on, from 1, ascending and without repetition
     * @param others for an account, the other accounts the pages name, whether or not the
     *               account itself is on one
     * @param onPage of a value that is not on the pages, what they name in its place, in the
     *               form of the invoice: a date as {@code 2026-05-15}, a number as the page
     *               writes it; empty for none
     * @param minor  of a value that is not on the pages, whether that weighs only as a remark
     *               of the answer: a date or a rate, which changes neither whom nor how much
     *               is paid
     */
    public record Value(Kind kind,
                        String value,
                        State state,
                        Optional<Reason> reason,
                        List<Integer> pages,
                        List<String> others,
                        List<String> onPage,
                        boolean minor) {

        /**
         * Copies the lists and refuses a missing member.
         *
         * @param kind   what it is
         * @param value  the value
         * @param state  whether it is on a page
         * @param reason why it was not compared, or why what is there does not count
         * @param pages  the pages it is on
         * @param others the other accounts the pages name
         * @param onPage what the pages name in the place of the value
         * @param minor  whether a value that is not on the pages weighs only as a remark
         */
        public Value {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(value, "value");
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(reason, "reason");
            pages = List.copyOf(pages);
            others = List.copyOf(others);
            onPage = List.copyOf(onPage);
        }

        /**
         * Creates a value of which the pages name nothing in its place.
         *
         * @param kind   what it is
         * @param value  the value
         * @param state  whether it is on a page
         * @param reason why it was not compared, or why what is there does not count
         * @param pages  the pages it is on
         * @param others the other accounts the pages name
         */
        public Value(Kind kind, String value, State state, Optional<Reason> reason,
                     List<Integer> pages, List<String> others) {
            this(kind, value, state, reason, pages, others, List.of(), false);
        }

        /**
         * Creates a value whose absence from the pages weighs as a point, where it is absent.
         *
         * @param kind   what it is
         * @param value  the value
         * @param state  whether it is on a page
         * @param reason why it was not compared, or why what is there does not count
         * @param pages  the pages it is on
         * @param others the other accounts the pages name
         * @param onPage what the pages name in the place of the value
         */
        public Value(Kind kind, String value, State state, Optional<Reason> reason,
                     List<Integer> pages, List<String> others, List<String> onPage) {
            this(kind, value, state, reason, pages, others, onPage, false);
        }
    }
}

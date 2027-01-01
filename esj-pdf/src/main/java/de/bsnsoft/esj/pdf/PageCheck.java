package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.SemanticPath;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Pattern;

/**
 * One value of the invoice, looked up in the text of the pages.
 *
 * @param kind        what the value is
 * @param path        where the invoice states it
 * @param value       the value as the invoice writes it, cut where it is longer than a line
 * @param status      whether the pages show it
 * @param reason      why it was not compared, or why it counts as missing although the
 *                    pages carry it; of a value that was found, how the pages state it
 *                    where that is not the value itself ({@link Reason#PAYMENT_PERIOD},
 *                    {@link Reason#MONTH}, {@link Reason#IN_A_RANGE}), else empty
 * @param count       how often the pages show it; counting stops at
 *                    {@link PageCheckReport#MAX_COUNT}
 * @param occurrences where, in the order of the pages: the first places, at most
 *                    {@link PageCheckOptions#maxOccurrences()} of them
 * @param otherIbans  for an account number, the other account numbers the pages show: valid
 *                    ones the invoice does not name anywhere, whether or not its own is
 *                    there
 * @param onPage      of a value that was not found, what the pages name in its place, at
 *                    most three different ones: an invoice number with more joined to it
 *                    that may be another invoice, a date with a word for the same kind of
 *                    date right before it or a column head of it right above it, and of a due
 *                    date that ends a cash discount, the date the pages grant without it.
 *                    Empty where the value was found or the pages name nothing that can be
 *                    told apart from the rest of their text
 * @param days        of a due date, the days from the invoice date to it; empty for other
 *                    values and where there is no invoice date to count from
 * @param pageDays    of a due date the pages state as a payment period, or that ends a cash
 *                    discount the pages grant a longer period beside, the days of that
 *                    period; empty otherwise
 */
@Preview
public record PageCheck(Kind kind,
                        SemanticPath path,
                        String value,
                        Status status,
                        Optional<Reason> reason,
                        int count,
                        List<PageOccurrence> occurrences,
                        List<String> otherIbans,
                        List<PageReading> onPage,
                        OptionalInt days,
                        OptionalInt pageDays) {

    /** A text that reads the same on every terminal and needs no quotes to be told apart. */
    private static final Pattern PLAIN = Pattern.compile("[A-Za-z0-9 ./:_+#-]{1,64}");

    /** A number that is short enough to be written out. */
    private static final Pattern DECIMAL = Pattern.compile("-?[0-9]{1,40}(\\.[0-9]{1,20})?");

    /**
     * Checks that no member is {@code null} and copies the lists.
     *
     * @param kind        what the value is
     * @param path        where the invoice states it
     * @param value       the value as the invoice writes it
     * @param status      whether the pages show it
     * @param reason      why it was not compared or counts as missing, or how a value that
     *                    was found is stated
     * @param count       how often the pages show it
     * @param occurrences where the pages show it
     * @param otherIbans  the other account numbers the pages show
     * @param onPage      what the pages name in the place of a value that was not found
     * @param days        of a due date, the days from the invoice date to it
     * @param pageDays    of a due date, the days of the period the pages name for it
     * @throws NullPointerException if a member is {@code null}
     */
    public PageCheck {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(reason, "reason");
        occurrences = List.copyOf(Objects.requireNonNull(occurrences, "occurrences"));
        otherIbans = List.copyOf(Objects.requireNonNull(otherIbans, "otherIbans"));
        onPage = List.copyOf(Objects.requireNonNull(onPage, "onPage"));
        Objects.requireNonNull(days, "days");
        Objects.requireNonNull(pageDays, "pageDays");
    }

    /**
     * Creates a result that says nothing of what the pages name in place of the value, in the
     * form of the versions before 1.7.0.
     *
     * @param kind        what the value is
     * @param path        where the invoice states it
     * @param value       the value as the invoice writes it
     * @param status      whether the pages show it
     * @param reason      why it was not compared or counts as missing, or how a value that
     *                    was found is stated
     * @param count       how often the pages show it
     * @param occurrences where the pages show it
     * @param otherIbans  the other account numbers the pages show
     * @throws NullPointerException if a member is {@code null}
     */
    public PageCheck(Kind kind, SemanticPath path, String value, Status status,
                     Optional<Reason> reason, int count, List<PageOccurrence> occurrences,
                     List<String> otherIbans) {
        this(kind, path, value, status, reason, count, occurrences, otherIbans, List.of(),
                OptionalInt.empty(), OptionalInt.empty());
    }

    /**
     * Returns what the pages name in place of the value as a line may carry it: each value
     * of {@link #onPage()} once, a date as the invoice writes one, a text that is more than
     * letters, digits and the usual signs of a number escaped and in quotes.
     *
     * @return the values, in the order of the pages
     */
    public List<String> shownOnPage() {
        return onPage.stream().map(PageReading::value).map(PageCheck::plain).toList();
    }

    /**
     * Returns the value as a sentence or a line may carry it: an IBAN in groups of four, an
     * amount with at least two decimals, a rate with its percent sign, and a text that is
     * more than letters, digits and the usual signs of a number escaped and in quotes. It is
     * no form to compute with; {@link #value()} is what the invoice states.
     *
     * @return the value on one line
     */
    public String shownValue() {
        return switch (kind) {
            case IBAN -> {
                String iban = Ibans.of(value);
                yield iban == null ? plain(value) : Ibans.blocks(iban);
            }
            case NET_TOTAL, GROSS_TOTAL, AMOUNT_DUE, VAT_TOTAL, VAT_AMOUNT ->
                    DECIMAL.matcher(value).matches() ? twoDecimals(value) : plain(value);
            case VAT_RATE -> plain(value) + " %";
            case INVOICE_NUMBER, INVOICE_DATE, DELIVERY_DATE, PERIOD_START, PERIOD_END,
                    DUE_DATE -> plain(value);
        };
    }

    /**
     * Returns the other account numbers as a line may carry them, in groups of four.
     *
     * @return the numbers, in the order the pages show them
     */
    public List<String> shownOtherIbans() {
        return otherIbans.stream().map(Ibans::blocks).toList();
    }

    private static String twoDecimals(String decimal) {
        BigDecimal number = new BigDecimal(decimal);
        return (number.scale() < 2 ? number.setScale(2) : number).toPlainString();
    }

    private static String plain(String text) {
        return PLAIN.matcher(text).matches() ? text : Messages.quoted(text);
    }

    /** What a value is. */
    public enum Kind {

        /** An account number to pay to, BT-84. */
        IBAN("iban", "IBAN"),
        /** The invoice number, BT-1. */
        INVOICE_NUMBER("invoice-number", "invoice number"),
        /** The date of the invoice, BT-2. */
        INVOICE_DATE("invoice-date", "invoice date"),
        /** The total without VAT, BT-109. */
        NET_TOTAL("net-total", "total without VAT"),
        /** The total with VAT, BT-112. */
        GROSS_TOTAL("gross-total", "total with VAT"),
        /** The amount due, BT-115. */
        AMOUNT_DUE("amount-due", "amount due"),
        /** The total of the VAT, BT-110. */
        VAT_TOTAL("vat-total", "VAT total"),
        /** The VAT of one rate, BT-117. */
        VAT_AMOUNT("vat-amount", "VAT amount"),
        /** A VAT rate, BT-119. */
        VAT_RATE("vat-rate", "VAT rate"),
        /** The date of the delivery, BT-72. */
        DELIVERY_DATE("delivery-date", "delivery date"),
        /** The first day of the invoicing period, BT-73. */
        PERIOD_START("period-start", "invoicing period from"),
        /** The last day of the invoicing period, BT-74. */
        PERIOD_END("period-end", "invoicing period to"),
        /**
         * The due date, BT-9. It is found as a date, or as the number of days of a payment
         * period counted from the invoice date. Where the pages state it in no such way, it
         * is not compared, and that weighs nothing for the answer of the file.
         */
        DUE_DATE("due-date", "due date");

        private final String id;
        private final String label;

        Kind(String id, String label) {
            this.id = id;
            this.label = label;
        }

        /**
         * Returns the token a report writes for this kind.
         *
         * @return the token, such as {@code invoice-number}
         */
        public String id() {
            return id;
        }

        /**
         * Tells whether a payment depends on it: the account, the total with VAT and the
         * amount due. A file is no match while one of them was not compared.
         *
         * @return whether it is one of the three
         */
        public boolean isPayment() {
            return this == IBAN || this == GROSS_TOTAL || this == AMOUNT_DUE;
        }

        /**
         * Returns the name a report prints for this kind.
         *
         * @return the name, in English
         */
        public String label() {
            return label;
        }
    }

    /** What the pages say about a value. */
    public enum Status {

        /** The text of a page contains it. */
        FOUND("found"),
        /** All text of the pages was read, and none of it is the value. */
        MISSING("missing"),
        /** The pages do not let that be said; the reason says why. */
        NOT_COMPARED("not-compared");

        private final String id;

        Status(String id) {
            this.id = id;
        }

        /**
         * Returns the token a report writes for this status.
         *
         * @return the token, such as {@code not-compared}
         */
        public String id() {
            return id;
        }
    }

    /** Why a value was not compared, or counts as missing although it is in the file. */
    public enum Reason {

        /** A page shows a picture or a drawing and carries no text, as a scan does. */
        NO_TEXT("no-text", "a page shows something and carries no text"),
        /** The fonts of the text do not say which characters they draw. */
        UNREADABLE_TEXT("unreadable-text",
                "the fonts of the pages do not say which characters they show"),
        /** A bound of the check was reached before all pages had been read. */
        BOUND("bound", "a bound of this check was reached before all pages were read"),
        /** The pages could not be read. */
        FAILED("failed", "the pages could not be read"),
        /** The invoice states none of the values this check looks for. */
        NO_VALUES("no-values", "the invoice states no value to look for"),
        /** The payment account is no IBAN whose digits check. */
        NOT_AN_IBAN("not-an-iban", "it is no IBAN"),
        /** The invoice states something else than a value of this kind. */
        NOT_A_VALUE("not-a-value", "the invoice states no value of this kind that a page"
                + " could show"),
        /** The number of a VAT rate stands on a page without a percent sign beside it. */
        NO_PERCENT_SIGN("no-percent-sign",
                "the number stands on a page without a percent sign beside it"),
        /** The number of a whole amount stands on a page without a currency beside it. */
        NO_CURRENCY("no-currency",
                "the number stands on a page without a currency beside it"),
        /** The number stands on a page right behind another one, and may be the end of it. */
        NUMBER_BEFORE("number-before",
                "the number stands on a page right behind another one, and the two may be one"),
        /** The day and the year stand on a page with a month in a word that is not known. */
        UNKNOWN_MONTH("unknown-month",
                "the day and the year stand on a page with a month in a language this check"
                        + " does not know"),
        /** The value may be part of a picture or a drawing, such as a letterhead. */
        IN_A_PICTURE("in-a-picture",
                "the pages have pictures, and what they show is not read"),
        /** The file leaves it to the viewer to draw its form fields, or a note on a page. */
        FORM_FIELDS("form-fields",
                "the pages have form fields or notes that a viewer draws, not the file"),
        /** The value is in the file and no reader of the page sees it. */
        INVISIBLE("invisible", "it stands in text of the page that nobody sees"),
        /**
         * Of a due date that was found: the pages do not show the date, they name a payment
         * period of so many days from the invoice date, and it ends on the due date.
         */
        PAYMENT_PERIOD("payment-period",
                "the pages name a period of payment in days from the invoice date that ends on"
                        + " it"),
        /**
         * Of a due date that is missing: it is the last day of a cash discount, and the pages
         * grant a longer period without the discount in the same statement about payment.
         */
        CASH_DISCOUNT("cash-discount",
                "it is the last day of a cash discount, and the pages grant a longer period"
                        + " without it"),
        /**
         * Of a due date that was not compared: the pages state neither the date nor a number
         * of days from the invoice date that ends on it, as they are free to.
         */
        NO_PAYMENT_PERIOD("no-payment-period",
                "the pages state the terms of payment in other words than this date or a"
                        + " number of days"),
        /** Of a due date that was not compared: it is the invoice date. */
        INVOICE_DAY("invoice-day", "it is the invoice date, which is looked for as such"),
        /**
         * Of a delivery date or a day of an invoicing period that was found: the pages do not
         * show the date, they name the month it lies in, with its year. The law lets an
         * invoice name the month of the supply, and the XML has to name a day of it.
         */
        MONTH("month", "the pages name the month it lies in"),
        /**
         * Of a delivery date that was found: the pages do not show the date, they name a
         * range of dates that it lies in and that is not the invoicing period of the XML.
         */
        IN_A_RANGE("in-a-range", "the pages name a range of dates it lies in"),
        /**
         * Of a delivery date or a day of an invoicing period that was not compared: all text
         * of the pages was read, and it names no date apart from those of other values of the
         * invoice, so it says nothing about the time of the supply.
         */
        NO_OTHER_DATE("no-other-date", "the pages name no other date");

        private final String id;
        private final String description;

        Reason(String id, String description) {
            this.id = id;
            this.description = description;
        }

        /**
         * Returns the token a report writes for this reason.
         *
         * @return the token, such as {@code no-text}
         */
        public String id() {
            return id;
        }

        /**
         * Returns the reason in words.
         *
         * @return a clause in English
         */
        public String description() {
            return description;
        }
    }
}

package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.check.internal.Sentences;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The answer of a check for the person who received the invoice: one of six
 * {@link AnswerKind kinds}, the points behind it in plain words, the most important first,
 * the remarks that weigh nothing for it, what was checked, and what ESJ never checks.
 *
 * <p>It is derived from the facts of the check and changes neither the verdict nor the exit
 * code. It says nothing about tax or law and never promises that an invoice is right.
 * {@link Badge} draws it as a small picture.
 *
 * <p>Instances are immutable and safe to share between threads.
 */
@Preview
public final class Answer {

    private final AnswerKind kind;
    private final Optional<NoInvoiceReason> noInvoice;
    private final List<AnswerPoint> points;
    private final List<AnswerPoint> remarks;
    private final List<AnswerText> details;
    private final AnswerText checked;

    /**
     * Creates an answer without remarks.
     *
     * @param kind      the kind
     * @param noInvoice why there is no e-invoice; present exactly where the kind is
     *                  {@link AnswerKind#NO_INVOICE}
     * @param points    the points, the most important first; at least one for
     *                  {@link AnswerKind#REVIEW}, {@link AnswerKind#CORRECTION} and
     *                  {@link AnswerKind#DO_NOT_PAY}, none for the other kinds
     * @param details   further sentences: what was left out, what the check did not count
     * @param checked   what was checked, in one sentence
     * @throws IllegalArgumentException where the reason or the points do not fit the kind
     */
    public Answer(AnswerKind kind, Optional<NoInvoiceReason> noInvoice, List<AnswerPoint> points,
                  List<AnswerText> details, AnswerText checked) {
        this(kind, noInvoice, points, List.of(), details, checked);
    }

    /**
     * Creates an answer.
     *
     * @param kind      the kind
     * @param noInvoice why there is no e-invoice; present exactly where the kind is
     *                  {@link AnswerKind#NO_INVOICE}
     * @param points    the points, the most important first; at least one for
     *                  {@link AnswerKind#REVIEW}, {@link AnswerKind#CORRECTION} and
     *                  {@link AnswerKind#DO_NOT_PAY}, none for the other kinds
     * @param remarks   the remarks, in the shape of a point: differences that weigh nothing
     *                  for the kind, such as a delivery date the page gives otherwise; none
     *                  where the kind is {@link AnswerKind#NO_INVOICE}
     * @param details   further sentences: what was left out, what the check did not count
     * @param checked   what was checked, in one sentence
     * @throws IllegalArgumentException where the reason, the points or the remarks do not fit
     *                                  the kind
     */
    public Answer(AnswerKind kind, Optional<NoInvoiceReason> noInvoice, List<AnswerPoint> points,
                  List<AnswerPoint> remarks, List<AnswerText> details, AnswerText checked) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.noInvoice = Objects.requireNonNull(noInvoice, "noInvoice");
        this.points = List.copyOf(points);
        this.remarks = List.copyOf(remarks);
        this.details = List.copyOf(details);
        this.checked = Objects.requireNonNull(checked, "checked");
        if (noInvoice.isPresent() != (kind == AnswerKind.NO_INVOICE)) {
            throw new IllegalArgumentException("a reason for no e-invoice belongs to the kind"
                    + " no-invoice and to no other");
        }
        boolean needsPoints = kind == AnswerKind.REVIEW || kind == AnswerKind.CORRECTION
                || kind == AnswerKind.DO_NOT_PAY;
        if (needsPoints == this.points.isEmpty()) {
            throw new IllegalArgumentException("the kind " + kind.token()
                    + (needsPoints ? " needs a point" : " has no points"));
        }
        if (kind == AnswerKind.NO_INVOICE && !this.remarks.isEmpty()) {
            throw new IllegalArgumentException("the kind no-invoice has no remarks");
        }
    }

    /**
     * Returns the kind.
     *
     * @return the kind
     */
    public AnswerKind kind() {
        return kind;
    }

    /**
     * Returns why the file holds no e-invoice.
     *
     * @return the reason, present exactly where the kind is {@link AnswerKind#NO_INVOICE}
     */
    public Optional<NoInvoiceReason> noInvoice() {
        return noInvoice;
    }

    /**
     * Returns the points, the most important first.
     *
     * @return the points
     */
    public List<AnswerPoint> points() {
        return points;
    }

    /**
     * Returns the remarks: differences between the pages and the data that a person may want
     * to know of and that weigh nothing for the kind, such as a delivery date the page gives
     * otherwise. They have the shape of a point and never a text for the supplier.
     *
     * @return the remarks, in the order of the page check
     */
    public List<AnswerPoint> remarks() {
        return remarks;
    }

    /**
     * Returns the headline: the words of the kind, with the number of points where there is
     * something to look at. Remarks are not counted.
     *
     * @return the headline, such as {@code Bitte ansehen: 2 Punkte}
     */
    public AnswerText headline() {
        return Sentences.headline(kind, noInvoice, points.size());
    }

    /**
     * Returns further sentences: what was left out of the check, why there is no e-invoice,
     * and what the check saw and did not count.
     *
     * @return the sentences
     */
    public List<AnswerText> details() {
        return details;
    }

    /**
     * Returns what was checked, in one sentence.
     *
     * @return the sentence
     */
    public AnswerText checked() {
        return checked;
    }

    /**
     * Returns what ESJ never checks: whether the goods were ordered and delivered, and
     * whether the account belongs to the supplier.
     *
     * @return the sentence
     */
    public AnswerText neverChecked() {
        return Sentences.neverChecked();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Answer answer && kind == answer.kind
                && noInvoice.equals(answer.noInvoice) && points.equals(answer.points)
                && remarks.equals(answer.remarks) && details.equals(answer.details)
                && checked.equals(answer.checked);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, noInvoice, points, remarks, details, checked);
    }

    @Override
    public String toString() {
        return "Answer[" + kind.token() + ", points=" + points.size() + ", remarks="
                + remarks.size() + "]";
    }
}

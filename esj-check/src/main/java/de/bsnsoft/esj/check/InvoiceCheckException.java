package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.check.internal.Answers;
import java.util.Objects;

/**
 * Signals that the bytes handed to a check carry no invoice it can judge. The
 * {@link #reason()} says which case it is, so that no program has to read the message.
 *
 * <p>A bound of the check is not signalled this way: a check that met one returns a
 * {@link CheckResult} without a verdict.
 */
@Preview
public final class InvoiceCheckException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Why there was nothing to judge. */
    @Preview
    public enum Reason {

        /** A PDF that carries no electronic invoice. */
        NO_INVOICE_IN_PDF,

        /** A PDF that carries more than one, of which none can be picked without guessing. */
        SEVERAL_INVOICES,

        /** Bytes that are neither a PDF, nor an XML invoice, nor an ESJ document. */
        UNKNOWN_KIND,

        /** XML, or an ESJ document, that is not well-formed. */
        NOT_WELL_FORMED,

        /**
         * An invoice in a format that is no binding of EN 16931, such as ZUGFeRD 1.0, which
         * is recognized and not read.
         */
        UNSUPPORTED,

        /** A PDF that is protected by a password, which ESJ does not take. */
        PASSWORD,

        /** Any other input that cannot be read: an empty file, or a damaged PDF. */
        UNREADABLE
    }

    /** Why there was nothing to judge. */
    private final Reason reason;

    /**
     * Creates the exception.
     *
     * @param reason  why there was nothing to judge
     * @param message what was found, in English
     * @param cause   the failure underneath, or {@code null}
     */
    public InvoiceCheckException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    /**
     * Returns why there was nothing to judge.
     *
     * @return the reason
     */
    public Reason reason() {
        return reason;
    }

    /**
     * Returns the answer for the person who received the file: no e-invoice for a file
     * without one, a correction for XML that is not well-formed, a point to look at for a PDF
     * with several invoices.
     *
     * @return the answer
     */
    public Answer answer() {
        return Answers.refused(reason, getMessage());
    }
}

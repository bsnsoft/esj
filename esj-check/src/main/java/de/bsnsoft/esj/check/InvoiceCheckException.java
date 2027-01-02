package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.check.internal.Answers;
import java.util.Objects;
import java.util.Optional;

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
         * An invoice of ZUGFeRD 1.0, a format older than EN 16931 that is no binding of it,
         * which is recognized and not read.
         */
        UNSUPPORTED,

        /**
         * An invoice ESJ recognizes and cannot check, such as one of an edition or a syntax
         * this build carries no rules for.
         */
        NOT_CHECKABLE,

        /** A PDF that is protected by a password, which ESJ does not take. */
        PASSWORD,

        /** Any other input that cannot be read, such as a damaged PDF. */
        UNREADABLE,

        /** A file with no bytes, or with nothing but blanks. */
        EMPTY,

        /**
         * An XML invoice of a format of its own that ESJ names and does not read, such as
         * FatturaPA; {@link #format()} names it.
         */
        OTHER_FORMAT,

        /** An XML file that is no invoice in a format EN 16931 knows. */
        OTHER_XML
    }

    /** Why there was nothing to judge. */
    private final Reason reason;

    /** The name of the format, for {@link Reason#OTHER_FORMAT}. */
    private final String format;

    /**
     * Creates the exception.
     *
     * @param reason  why there was nothing to judge
     * @param message what was found, in English
     * @param cause   the failure underneath, or {@code null}
     */
    public InvoiceCheckException(Reason reason, String message, Throwable cause) {
        this(reason, null, message, cause);
    }

    /**
     * Creates the exception for an invoice of a format ESJ names and does not read.
     *
     * @param reason  why there was nothing to judge
     * @param format  the name of the format, or {@code null}
     * @param message what was found, in English
     * @param cause   the failure underneath, or {@code null}
     */
    public InvoiceCheckException(Reason reason, String format, String message,
                                 Throwable cause) {
        super(message, cause);
        this.reason = Objects.requireNonNull(reason, "reason");
        this.format = format;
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
     * Returns the name of the format the file was found to be, where the reason is
     * {@link Reason#OTHER_FORMAT}.
     *
     * @return the name, such as {@code FatturaPA}, or an empty optional
     */
    public Optional<String> format() {
        return Optional.ofNullable(format);
    }

    /**
     * Returns the answer for the person who received the file: no e-invoice for a file
     * without one, a correction for XML that is not well-formed, a point to look at for a PDF
     * with several invoices.
     *
     * @return the answer
     */
    public Answer answer() {
        return Answers.refused(reason, format(), getMessage());
    }
}

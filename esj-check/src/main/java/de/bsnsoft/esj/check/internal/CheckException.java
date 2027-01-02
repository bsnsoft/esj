package de.bsnsoft.esj.check.internal;

import java.util.Objects;
import java.util.Optional;

/**
 * A condition that ends a check before it reached a result, with the kind of condition it
 * is and the sentence that says what happened.
 *
 * <p>The command line turns the kind into an exit code and prints the sentence;
 * {@code InvoiceCheck} turns it into what a library caller branches on. Neither reads the
 * sentence to decide.
 */
public class CheckException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** The kinds of condition. */
    public enum Kind {

        /** The input, or an option about it, is not usable. */
        INPUT,

        /** A request this version understands and does not serve. */
        UNSUPPORTED,

        /** A bound of the run was reached: nothing was said about the document. */
        LIMIT,

        /** An output could not be written. */
        OUTPUT,

        /** An output could be written only by giving up something the caller asked for. */
        CONSTRAINED
    }

    /** What the input was found to be, where it is no single invoice that can be read. */
    public enum Refusal {

        /** A PDF that carries no electronic invoice. */
        NO_INVOICE_IN_PDF,

        /** A PDF that carries more than one electronic invoice and no choice among them. */
        SEVERAL_INVOICES,

        /** Bytes of another kind: neither ESJ, nor UBL, nor CII, nor PDF. */
        UNKNOWN_KIND,

        /** XML that is not well-formed. */
        NOT_WELL_FORMED,

        /** A PDF protected by a password, which this tool does not take. */
        PASSWORD,

        /** A file of a known kind that cannot be read for another reason. */
        UNREADABLE,

        /** A file with no bytes, or with nothing but blanks. */
        EMPTY,

        /** An XML file of ZUGFeRD 1.0, a format older than EN 16931. */
        ZUGFERD_1,

        /** An XML invoice of a format of its own that this tool names and does not read. */
        OTHER_FORMAT,

        /** An XML file of any other kind. */
        OTHER_XML
    }

    private final transient Kind kind;
    private final transient Refusal refusal;
    private final transient boolean outOfTime;
    private final transient String format;

    /**
     * Creates a condition.
     *
     * @param kind    the kind of condition
     * @param refusal what the input was found to be, or {@code null}
     * @param message the sentence
     * @param cause   the exception that reported it, or {@code null}
     */
    protected CheckException(Kind kind, Refusal refusal, String message, Throwable cause) {
        this(kind, refusal, null, message, cause);
    }

    private CheckException(Kind kind, Refusal refusal, String format, String message,
                           Throwable cause) {
        super(message, cause);
        this.kind = Objects.requireNonNull(kind, "kind");
        this.refusal = refusal;
        this.format = format;
        this.outOfTime = false;
    }

    private CheckException(String message, Throwable cause) {
        super(message, cause);
        this.kind = Kind.LIMIT;
        this.refusal = null;
        this.format = null;
        this.outOfTime = true;
    }

    /**
     * Returns a condition of the input.
     *
     * @param message the sentence
     * @return the condition
     */
    public static CheckException input(String message) {
        return new CheckException(Kind.INPUT, null, message, null);
    }

    /**
     * Returns a condition of the input that another exception reported.
     *
     * @param message the sentence
     * @param cause   the exception
     * @return the condition
     */
    public static CheckException input(String message, Throwable cause) {
        return new CheckException(Kind.INPUT, null, message, cause);
    }

    /**
     * Returns a condition of the input that says what the input was found to be.
     *
     * @param refusal what the input was found to be
     * @param message the sentence
     * @param cause   the exception that reported it, or {@code null}
     * @return the condition
     */
    public static CheckException refused(Refusal refusal, String message, Throwable cause) {
        return new CheckException(Kind.INPUT, Objects.requireNonNull(refusal, "refusal"),
                message, cause);
    }

    /**
     * Returns a condition of the input that is an invoice of a format this tool names and
     * does not read.
     *
     * @param format  the name of the format, such as {@code FatturaPA}
     * @param message the sentence
     * @return the condition, whose refusal is {@link Refusal#OTHER_FORMAT}
     */
    public static CheckException otherFormat(String format, String message) {
        return new CheckException(Kind.INPUT, Refusal.OTHER_FORMAT,
                Objects.requireNonNull(format, "format"), message, null);
    }

    /**
     * Returns a bound of this run that was reached.
     *
     * @param message the sentence
     * @return the condition
     */
    public static CheckException limit(String message) {
        return new CheckException(Kind.LIMIT, null, message, null);
    }

    /**
     * Returns a bound of this run that another exception reported.
     *
     * @param message the sentence
     * @param cause   the exception
     * @return the condition
     */
    public static CheckException limit(String message, Throwable cause) {
        return new CheckException(Kind.LIMIT, null, message, cause);
    }

    /**
     * Returns the refusal of a run whose time ran out.
     *
     * @param message what was still running, or what did not start
     * @param cause   the failure underneath, or {@code null}
     * @return the exception, of the kind {@link Kind#LIMIT}
     */
    public static CheckException outOfTime(String message, Throwable cause) {
        return new CheckException(message, cause);
    }

    /**
     * Returns a request this version understands and does not serve.
     *
     * @param message the sentence
     * @return the condition
     */
    public static CheckException unsupported(String message) {
        return new CheckException(Kind.UNSUPPORTED, null, message, null);
    }

    /**
     * Returns the same condition, saying what the input was found to be.
     *
     * @param found what the input was found to be
     * @return the condition
     */
    public CheckException as(Refusal found) {
        CheckException said = outOfTime ? new CheckException(getMessage(), getCause())
                : new CheckException(kind, found, format, getMessage(), getCause());
        said.setStackTrace(getStackTrace());
        return said;
    }

    /**
     * Tells whether the time of the run ran out, rather than a bound on what it reads.
     *
     * @return whether it was the time
     */
    public boolean outOfTime() {
        return outOfTime;
    }

    /**
     * Returns the kind of condition.
     *
     * @return the kind
     */
    public Kind kind() {
        return kind;
    }

    /**
     * Returns what the input was found to be, where the condition says so.
     *
     * @return the refusal, or an empty optional
     */
    public Optional<Refusal> refusal() {
        return Optional.ofNullable(refusal);
    }

    /**
     * Returns the name of the format the input was found to be, where the refusal is
     * {@link Refusal#OTHER_FORMAT}.
     *
     * @return the name, or an empty optional
     */
    public Optional<String> format() {
        return Optional.ofNullable(format);
    }
}

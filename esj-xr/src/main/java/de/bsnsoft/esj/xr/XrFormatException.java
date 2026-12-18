package de.bsnsoft.esj.xr;

import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.internal.Problems;

/**
 * Signals that a document could not be parsed as XML, or that transforming it into the
 * XR representation failed.
 *
 * <p>Two causes are worth naming, because neither reads as a defect of the document to
 * the person who sent it. A document type declaration is refused: it is legal XML, and
 * the importer takes it as the one construct it will not read, because a declaration is
 * what entity expansion and external entity resolution arrive in. And a date whose
 * digits pass the range checks of the stylesheets but name no day of the calendar — the
 * 30th of February — makes the stylesheet fail while it builds the date, which costs the
 * whole document rather than the one value.
 *
 * <p>The message describes what went wrong; it does not reproduce the document, because
 * the content of a document does not get to decide how long a log line is.
 *
 * <p>The same type also reports a failure of this module's own setup — a stylesheet it ships
 * that is missing or does not compile, an XML parser without the settings it requires — so
 * that a caller that catches it today keeps catching it; {@link #problem()} tells the two
 * apart by its kind.
 */
public final class XrFormatException extends XrException {

    private static final long serialVersionUID = 1L;

    /**
     * Whether the failure is the document's or this module's setup.
     *
     * @serial {@link Problem.Kind#SETUP} for a failure of the setup; {@code null} or
     *         {@link Problem.Kind#DATA} for a failure of the document
     */
    private final Problem.Kind kind;

    /**
     * Creates an exception with a message.
     *
     * @param message the detail message, in English
     */
    public XrFormatException(String message) {
        super(message);
        this.kind = Problem.Kind.DATA;
    }

    /**
     * Creates an exception with a message and a cause.
     *
     * @param message the detail message, in English
     * @param cause   the underlying failure
     */
    public XrFormatException(String message, Throwable cause) {
        super(message, cause);
        this.kind = Problem.Kind.DATA;
    }

    private XrFormatException(String message, Throwable cause, Problem.Kind kind) {
        super(message, cause);
        this.kind = kind;
    }

    /**
     * Creates an exception for a failure of this module's setup rather than of the
     * document: a stylesheet it ships that is missing or does not compile, or an XML parser
     * without the settings it requires. Its problem has the kind {@link Problem.Kind#SETUP}.
     *
     * @param message the detail message, in English
     * @param cause   the underlying failure, or {@code null}
     * @return the exception
     */
    public static XrFormatException setup(String message, Throwable cause) {
        return new XrFormatException(message, cause, Problem.Kind.SETUP);
    }

    /**
     * Returns the problem as data: the kind {@link Problem.Kind#DATA}, or
     * {@link Problem.Kind#SETUP} where the exception was created by
     * {@link #setup(String, Throwable)}; no code.
     *
     * @return the problem
     */
    @Override
    public Problem problem() {
        return Problems.of(kind == Problem.Kind.SETUP ? Problem.Kind.SETUP : Problem.Kind.DATA,
                getMessage()).build();
    }
}

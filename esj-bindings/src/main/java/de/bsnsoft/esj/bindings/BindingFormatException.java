package de.bsnsoft.esj.bindings;

import de.bsnsoft.esj.EsjFormatException;
import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.internal.Problems;
import de.bsnsoft.esj.validate.FindingCode;

/**
 * Signals that something this module was handed is not what it claims to be: a document
 * that is not well-formed XML this module accepts, a binding table that says something
 * the reader cannot represent, or — where the reader was asked to be strict — a value
 * that does not spell the semantic data type its term declares.
 *
 * <p>Its {@link #problem()} tells the two apart: a document that is not what it claims is
 * of the kind {@link Problem.Kind#DATA}, and where the reader refused a value it names the
 * path and the code a validator reports for that value; a binding table that is not what
 * it claims is of the kind {@link Problem.Kind#SETUP}.
 */
public final class BindingFormatException extends BindingException {

    private static final long serialVersionUID = 1L;

    /** What kind of problem this is; a document unless a binding table is at fault. */
    private final transient Problem.Kind kind;

    /** The path of the refused value, or {@code null}. */
    private final transient SemanticPath path;

    /** The code of the refusal where the cause carries none, or {@code null}. */
    private final transient FindingCode code;

    /**
     * Creates an exception with a message.
     *
     * @param message the detail message, in English
     */
    public BindingFormatException(String message) {
        this(message, null, Problem.Kind.DATA, null, null);
    }

    /**
     * Creates an exception with a message and a cause.
     *
     * @param message the detail message, in English
     * @param cause   the underlying failure
     */
    public BindingFormatException(String message, Throwable cause) {
        this(message, cause, Problem.Kind.DATA, null, null);
    }

    /**
     * Creates an exception of a stated kind, at a path where one is known.
     *
     * @param message the detail message, in English
     * @param cause   the underlying failure, or {@code null}
     * @param kind    {@link Problem.Kind#SETUP} for a binding table at fault,
     *                {@link Problem.Kind#DATA} for a document
     * @param path    the path of the refused value, or {@code null}
     * @param code    the code of the refusal where the cause carries none, or {@code null}
     */
    BindingFormatException(String message, Throwable cause, Problem.Kind kind,
                           SemanticPath path, FindingCode code) {
        super(message, cause);
        this.kind = kind;
        this.path = path;
        this.code = code;
    }

    /**
     * Returns an exception about a binding table, which is the setup of this module and
     * not the document it reads or writes.
     *
     * @param message the detail message, in English
     * @return the exception, of the kind {@link Problem.Kind#SETUP}
     */
    static BindingFormatException ofTable(String message) {
        return ofTable(message, null);
    }

    /**
     * Returns an exception about a binding table, with its cause.
     *
     * @param message the detail message, in English
     * @param cause   the underlying failure, or {@code null}
     * @return the exception, of the kind {@link Problem.Kind#SETUP}
     */
    static BindingFormatException ofTable(String message, Throwable cause) {
        return new BindingFormatException(message, cause, Problem.Kind.SETUP, null, null);
    }

    /**
     * Returns the problem as data: the kind (a document or a binding table), and where the
     * reader refused a value, its path, the term and the code and the arguments of the
     * refusal — {@code ESJ-L2-DATE} for a date that is no date, and so on.
     *
     * @return the problem
     */
    @Override
    public Problem problem() {
        Problems.Builder problem = Problems.of(kind == null ? Problem.Kind.DATA : kind,
                getMessage());
        if (getCause() instanceof EsjFormatException refused) {
            Problem cause = refused.problem();
            problem.code(cause.code().orElse(null)).arguments(cause.arguments());
        }
        if (code != null) {
            problem.code(code);
        }
        if (path != null && !path.isRoot()) {
            problem.path(path);
        }
        return problem.build();
    }
}

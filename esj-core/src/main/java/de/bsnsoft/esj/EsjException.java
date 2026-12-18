package de.bsnsoft.esj;

import de.bsnsoft.esj.internal.Problems;

/**
 * Base class of the unchecked exceptions the libraries of this project throw.
 *
 * <p>Every module throws exceptions of its own, and every one of them is an
 * {@code EsjException}, so that a caller who handles them all in one place catches this
 * type and a caller who cares about one kind catches that kind. Invalid user data is
 * reported as findings, not as exceptions (specification, section 9.5); an exception says
 * that something could not be done at all. Two kinds are defined here because every
 * module meets them:
 *
 * <ul>
 *   <li>{@link EsjFormatException}: a value or path that this implementation was asked to
 *       construct although it cannot exist in a conformant document;</li>
 *   <li>{@link EsjLimitException}: a resource bound that was reached, in any module. A
 *       limit is the policy of the party that reads, writes or renders, and never a
 *       statement about the document, so it has one type wherever it is met.</li>
 * </ul>
 *
 * <p>The other kinds belong to the module that throws them: a document in no syntax a
 * reader knows, a PDF without an invoice, a template that is not a template, a rule pack
 * that does not load. {@link de.bsnsoft.esj.xml.XmlEncodingException} is the one of
 * those this module defines, because both readers of an XML invoice throw it.
 * Input/output failures keep their own exception types.
 *
 * <p>Every one of them carries its problem as data ({@link #problem()}): the kind, which
 * says who can act on it, and where the exception is about a value, the code, the place
 * and the values a sentence about it needs. A program reads those and never parses the
 * message, which is English and may change. Each class below this one states its own
 * kind; {@code docs/java-api.md} lists them, with every code and the names of its
 * arguments.
 */
public abstract class EsjException extends RuntimeException implements HasProblem {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     *
     * @param message the detail message, in English
     */
    protected EsjException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a message and a cause.
     *
     * @param message the detail message, in English
     * @param cause   the underlying failure
     */
    protected EsjException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Returns the problem this exception reports, as data.
     *
     * <p>This implementation gives the kind {@link Problem.Kind#INTERNAL} and no code, path
     * or argument; every class of this project overrides it with its own kind, and the
     * classes that are about a value add the code, the place and the arguments.
     *
     * @return the problem, whose message is {@link #getMessage()}
     */
    @Override
    public Problem problem() {
        return Problems.of(Problem.Kind.INTERNAL, getMessage()).build();
    }
}

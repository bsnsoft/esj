package de.bsnsoft.esj;

/**
 * An exception that carries its problem as data beside its English message.
 *
 * <p>Every {@link EsjException} is one, and so is the {@code InvoiceArgumentException} of
 * the domain API, which is an {@link IllegalArgumentException} as well. A caller that
 * shows the problem to a person, in any language, or marks the input field it belongs to,
 * catches the exception, asks for {@link #problem()} and reads the kind, the code, the
 * path and the arguments; the message is for a log line.
 *
 * <pre>{@code
 * catch (RuntimeException e) {
 *     if (e instanceof HasProblem p && p.problem().kind() == Problem.Kind.DATA) {
 *         form.mark(p.problem().path(), p.problem().code(), p.problem().arguments());
 *     } else {
 *         throw e;
 *     }
 * }
 * }</pre>
 */
public interface HasProblem {

    /**
     * Returns the problem this exception reports.
     *
     * @return the problem; its message is the exception's message
     */
    Problem problem();
}

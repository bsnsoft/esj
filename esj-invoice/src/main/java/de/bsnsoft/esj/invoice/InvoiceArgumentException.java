package de.bsnsoft.esj.invoice;

import de.bsnsoft.esj.HasProblem;
import de.bsnsoft.esj.Problem;
import java.io.Serial;
import java.util.Objects;

/**
 * Signals that the domain API refused a value the caller handed it, and says which and
 * why as data.
 *
 * <p>It is an {@link IllegalArgumentException}, as the refusals of this API have always
 * been, so a caller that catches that keeps working. A caller that shows the refusal to a
 * person, in any language, or marks the input field it came from, reads
 * {@link #problem()}: the kind {@link Problem.Kind#DATA}, a code — one of the
 * specification where a validator would report the same value ({@code ESJ-L2-DECIMAL},
 * {@code ESJ-L3-MAX-CARDINALITY}), otherwise one of the {@code ESJ-ARG-} codes of this
 * API — the business term, the path where the term has one place in every invoice, and
 * the values a sentence about it needs. {@code docs/java-api.md} lists the codes and the
 * names of their arguments.
 *
 * <p>A value of this API is built before it is placed in an invoice, so it knows the
 * business term it will be, and not which instance: a refused line attribute names its
 * term and no path, because the line it belongs to does not exist yet. A refusal of the
 * draft, which knows where it writes, names the path.
 */
public final class InvoiceArgumentException extends IllegalArgumentException
        implements HasProblem {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * The problem the exception reports.
     *
     * @serial the problem, in its serial form
     */
    private final Problem problem;

    /**
     * Creates the exception for a problem; its message is the problem's message.
     *
     * @param problem the problem
     * @throws NullPointerException if {@code problem} is {@code null}
     */
    public InvoiceArgumentException(Problem problem) {
        this(problem, null);
    }

    /**
     * Creates the exception for a problem, with the failure it came from.
     *
     * @param problem the problem
     * @param cause   the underlying failure, or {@code null}
     * @throws NullPointerException if {@code problem} is {@code null}
     */
    public InvoiceArgumentException(Problem problem, Throwable cause) {
        super(Objects.requireNonNull(problem, "problem").message(), cause);
        this.problem = problem;
    }

    /**
     * Returns the problem the domain API refused the value for.
     *
     * @return the problem
     */
    @Override
    public Problem problem() {
        return problem;
    }
}

package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.EsjException;
import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.internal.Problems;

/**
 * Signals that a file is not one {@link InvoiceSigner} signs: it is signed already, it is not
 * written in UTF-8, it is not well-formed XML, or its root element is of no invoice syntax this
 * project reads.
 */
@Preview
public final class SigningRefusedException extends EsjException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     *
     * @param message the detail message, in English
     */
    public SigningRefusedException(String message) {
        super(message);
    }

    /**
     * Returns the problem as data: the kind {@link Problem.Kind#DATA}, no code.
     *
     * @return the problem
     */
    @Override
    public Problem problem() {
        return Problems.of(Problem.Kind.DATA, getMessage()).build();
    }
}

package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.EsjException;
import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.internal.Problems;

/**
 * Signals that a text is not a private key this module signs with.
 *
 * <p>The message says what is wrong and never quotes the text.
 */
@Preview
public final class SignatureKeyException extends EsjException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     *
     * @param message the detail message, in English
     */
    public SignatureKeyException(String message) {
        super(message);
    }

    /**
     * Returns the problem as data: the kind {@link Problem.Kind#SETUP}, because a key is what
     * the operator mends; no code.
     *
     * @return the problem
     */
    @Override
    public Problem problem() {
        return Problems.of(Problem.Kind.SETUP, getMessage()).build();
    }
}

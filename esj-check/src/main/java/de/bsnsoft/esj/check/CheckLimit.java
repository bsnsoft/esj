package de.bsnsoft.esj.check;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.Preview;
import java.util.Objects;
import java.util.Optional;

/**
 * A bound of the check that the input outgrew, or the time limit that ran out. A check that
 * met one has formed no judgement on the invoice.
 *
 * @param outOfTime whether it was the time limit
 * @param message   what was met, in English
 * @param bound     the bound with its value, where the reader that met it named it
 */
@Preview
public record CheckLimit(boolean outOfTime, String message, Optional<EsjLimitException.Bound> bound) {

    /**
     * Checks that nothing is missing.
     *
     * @param outOfTime whether it was the time limit
     * @param message   what was met
     * @param bound     the bound with its value, where known
     */
    public CheckLimit {
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(bound, "bound");
    }
}

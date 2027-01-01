package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import java.util.Objects;

/**
 * One part of the complete check that did not run, or did not finish, and why. It is what
 * makes an indeterminate verdict actionable.
 *
 * <p>The words are those of the {@code reasons} array of {@code esj validate --output json};
 * {@code docs/validation.md} lists them.
 *
 * @param component the part of the check, for example {@code business-rules}
 * @param cause     why it did not run, for example {@code no-pack-for-profile}
 */
@Preview
public record CheckReason(String component, String cause) {

    /**
     * Checks that nothing is missing.
     *
     * @param component the part of the check
     * @param cause     why it did not run
     */
    public CheckReason {
        Objects.requireNonNull(component, "component");
        Objects.requireNonNull(cause, "cause");
    }
}

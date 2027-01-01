package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import java.util.Objects;
import java.util.Optional;

/**
 * What a check found about the profile an invoice names in BT-24.
 *
 * @param id    the customization identifier, empty where none could be read
 * @param name  the name of the profile, where a pack of the check knows one
 * @param state what the rules of the profile came to
 */
@Preview
public record ProfileFacts(Optional<String> id, Optional<String> name, RuleState state) {

    /**
     * Checks that nothing is missing.
     *
     * @param id    the customization identifier, empty where none could be read
     * @param name  the name of the profile, where a pack of the check knows one
     * @param state what the rules of the profile came to
     */
    public ProfileFacts {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(state, "state");
    }
}

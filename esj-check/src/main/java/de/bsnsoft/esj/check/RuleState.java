package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;

/**
 * What a check found about one set of rules: the rules of the core model of EN 16931, or the
 * rules of the profile an invoice names. The JSON output of {@code esj validate} writes the
 * same states under {@code conformance}.
 */
@Preview
public enum RuleState {

    /** The rules ran and found nothing they count as fatal. */
    MET("met"),

    /** A rule the set counts as fatal was broken. */
    VIOLATED("violated"),

    /** The rules did not run, or did not finish, and nothing was found broken. */
    NOT_DECIDED("not-decided"),

    /** The invoice names EN 16931 and nothing else, so there is no profile. */
    NONE("none");

    private final String token;

    RuleState(String token) {
        this.token = token;
    }

    /**
     * Returns the word the JSON output of {@code esj validate} writes.
     *
     * @return the word
     */
    public String token() {
        return token;
    }
}

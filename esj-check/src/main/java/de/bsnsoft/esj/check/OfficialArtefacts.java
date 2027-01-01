package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;

/**
 * How much of the official artefacts of a profile a check runs: the XML Schema of the syntax
 * and the Schematron rule sets of CEN and of the profile.
 */
@Preview
public enum OfficialArtefacts {

    /** The schema and every rule set of the profile, as {@code esj validate} runs them. */
    FULL,

    /**
     * The schema alone, as {@code esj validate --schema-only}. A schema error makes the
     * verdict invalid; otherwise it is indeterminate, because the rules of the profile did
     * not run.
     */
    SCHEMA_ONLY,

    /**
     * Nothing of them, as {@code esj validate --no-syntax}. The verdict is never valid.
     */
    NONE
}

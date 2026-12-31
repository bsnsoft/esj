package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;

/**
 * What the check of a domain signature came to.
 *
 * <p>None of these is a statement about the invoice as an invoice: a signed file can break
 * every rule of EN 16931, and an unsigned one can be sound.
 */
@Preview
public enum SignatureStatus {

    /** The file is, byte for byte, what the named domain signed, with a key valid at that time. */
    INTACT("intact"),

    /** The file carries a signature that does not fit it. */
    BROKEN("broken"),

    /** The file is signed, and the domain it names publishes no such key. */
    KEY_UNKNOWN("key-unknown"),

    /** The file is signed, and the key the domain publishes does not count for it. */
    KEY_NOT_VALID("key-not-valid"),

    /**
     * The file carries no signature of the seller's domain, and that domain says that it signs
     * every invoice.
     */
    MISSING("missing"),

    /** The file is not signed, and nothing the seller's domain publishes says it should be. */
    UNSIGNED("unsigned"),

    /** The question has no answer: the DNS gave none, or the signature is of another version. */
    NOT_CHECKED("not-checked");

    private final String token;

    SignatureStatus(String token) {
        this.token = token;
    }

    /**
     * Returns the stable lower case name of this status, which reports and vectors use.
     *
     * @return the token, for example {@code key-unknown}
     */
    public String token() {
        return token;
    }

    /**
     * Tells whether a recipient who asked for the check has something to look into: every
     * status but {@link #INTACT} and {@link #UNSIGNED}.
     *
     * @return {@code true} if the check did not come out clean
     */
    public boolean raisesDoubt() {
        return this != INTACT && this != UNSIGNED;
    }
}

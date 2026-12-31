package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Why the check of a domain signature came to its {@link SignatureStatus}, one constant per
 * case.
 *
 * <p>A program that shows the result in another language translates the constant and fills in
 * the arguments; {@link #message(List)} is the English sentence.
 */
@Preview
public enum SignatureReason {

    /** The signature fits. One argument: the domain that signed. */
    FITS(SignatureStatus.INTACT, 1, "%1$s signed exactly these bytes"),

    /** The signature does not verify over the file. No argument. */
    CHANGED(SignatureStatus.BROKEN, 0,
            "the signature does not fit the file: one of the two was changed"),

    /** The comment is not written as version 1 writes it. No argument. */
    MALFORMED(SignatureStatus.BROKEN, 0,
            "the signature comment does not have the form of version 1"),

    /** The prolog holds a second signature comment. No argument. */
    SEVERAL_SIGNATURES(SignatureStatus.BROKEN, 0,
            "the file carries more than one signature comment"),

    /** A signed file is UTF-8, and this one says otherwise. One argument: the encoding. */
    NOT_UTF8(SignatureStatus.BROKEN, 1,
            "the file says that it is written in %1$s, and a signed file is UTF-8"),

    /**
     * What stands in front of the root element is not what a signed file has there: a
     * document type declaration, or something that is not well-formed XML. No argument.
     */
    PROLOG(SignatureStatus.BROKEN, 0,
            "what stands in front of the root element is not allowed in a signed file"),

    /** One argument: the name at which there is no key record. */
    NO_KEY(SignatureStatus.KEY_UNKNOWN, 1, "no key is published at %1$s"),

    /** The key record has an empty key. One argument: its name. */
    KEY_WITHDRAWN(SignatureStatus.KEY_NOT_VALID, 1, "the key at %1$s was withdrawn"),

    /** Three arguments: the name of the record, its {@code from}, the day of signing. */
    KEY_NOT_YET_VALID(SignatureStatus.KEY_NOT_VALID, 3,
            "the key at %1$s counts from %2$s on, and the signature is of %3$s"),

    /** Three arguments: the name of the record, its {@code to}, the day of signing. */
    KEY_EXPIRED(SignatureStatus.KEY_NOT_VALID, 3,
            "the key at %1$s counted until %2$s, and the signature is of %3$s"),

    /** One argument: the name that carries more than one key record. */
    SEVERAL_KEYS(SignatureStatus.KEY_NOT_VALID, 1,
            "more than one key record is published at %1$s, so none of them counts"),

    /** Two arguments: the name of the record, the member that is missing or not readable. */
    KEY_UNUSABLE(SignatureStatus.KEY_NOT_VALID, 2,
            "the key record at %1$s cannot be used: its member %2$s is missing or not"
                    + " readable"),

    /** Three arguments: the domain, the day from which it signs, the day of receipt. */
    ALL_SIGNED(SignatureStatus.MISSING, 3,
            "%1$s says that it signs every invoice from %2$s on, and this one, received on"
                    + " %3$s, is not signed"),

    /**
     * The same, for an invoice dated before that day. Four arguments: those of
     * {@link #ALL_SIGNED}, and the invoice date.
     */
    ALL_SIGNED_DATED_EARLIER(SignatureStatus.MISSING, 4,
            "%1$s says that it signs every invoice from %2$s on, and this one, received on"
                    + " %3$s, is not signed; it is dated %4$s, but a forger can write any"
                    + " date"),

    /**
     * The signature is another domain's. Four arguments: those of {@link #ALL_SIGNED}, and
     * the domain that signed.
     */
    SIGNED_BY_ANOTHER(SignatureStatus.MISSING, 4,
            "%1$s says that it signs every invoice from %2$s on, and this one, received on"
                    + " %3$s, is signed by %4$s instead"),

    /**
     * The file carries a signature that names another domain, and the DNS gave no answer about
     * its key. Four arguments: those of {@link #ALL_SIGNED}, and the domain the signature names.
     */
    NAMES_ANOTHER(SignatureStatus.MISSING, 4,
            "%1$s says that it signs every invoice from %2$s on, and this one, received on"
                    + " %3$s, carries only a signature that names %4$s, about whose key the DNS"
                    + " gave no answer"),

    /** One argument: the domains that were asked. */
    NOTHING_PUBLISHED(SignatureStatus.UNSIGNED, 1,
            "the file is not signed, and nothing published for %1$s says that it should be"),

    /** Three arguments: the domain, the day from which it signs, the day of receipt. */
    BEFORE_ALL(SignatureStatus.UNSIGNED, 3,
            "the file is not signed; %1$s signs every invoice from %2$s on, and this one was"
                    + " received on %3$s"),

    /** The invoice names no e-mail address of the seller. No argument. */
    NO_SELLER_DOMAIN(SignatureStatus.UNSIGNED, 0,
            "the file is not signed, and it names no e-mail address of the seller, so there was"
                    + " no domain to ask"),

    /**
     * What stands where the seller's e-mail address belongs is no bare address, so a reader sees
     * a domain that nobody asked. One argument: the terms, for example {@code BT-43}.
     */
    ADDRESS_UNREADABLE(SignatureStatus.NOT_CHECKED, 1,
            "what the invoice gives as the seller's e-mail address (%1$s) cannot be read as one,"
                    + " so its domain was not asked whether it signs every invoice"),

    /** Two arguments: the name that was asked for, and why there is no answer. */
    NO_ANSWER(SignatureStatus.NOT_CHECKED, 2, "the DNS gave no answer about %1$s: %2$s"),

    /** One argument: the version the signature names. */
    UNKNOWN_VERSION(SignatureStatus.NOT_CHECKED, 1,
            "the signature is of version %1$s, which this program does not know"),

    /** One argument: the algorithm the signature names. */
    UNKNOWN_ALGORITHM(SignatureStatus.NOT_CHECKED, 1,
            "the signature is made with %1$s, which this program does not know"),

    /** One argument: the name that carries more than one record about every invoice. */
    SEVERAL_POLICIES(SignatureStatus.NOT_CHECKED, 1,
            "more than one record is published at %1$s, so none of them counts"),

    /** Two arguments: the name of the record, the member that is not readable. */
    POLICY_UNUSABLE(SignatureStatus.NOT_CHECKED, 2,
            "the record at %1$s cannot be used: its member %2$s is not readable"),

    /** One argument: how many names a check asks for at most for one domain. */
    TOO_MANY_NAMES(SignatureStatus.NOT_CHECKED, 1,
            "a domain of the seller has more parent names than the %1$s a check asks for"),

    /** The time the caller allowed ran out before the DNS had answered. No argument. */
    OUT_OF_TIME(SignatureStatus.NOT_CHECKED, 0,
            "the time given to this run was up before the DNS had answered");

    private final SignatureStatus status;
    private final int arguments;
    private final String pattern;

    SignatureReason(SignatureStatus status, int arguments, String pattern) {
        this.status = status;
        this.arguments = arguments;
        this.pattern = pattern;
    }

    /**
     * Returns the status this reason leads to.
     *
     * @return the status
     */
    public SignatureStatus status() {
        return status;
    }

    /**
     * Returns how many arguments a sentence about this reason needs.
     *
     * @return the number
     */
    public int arguments() {
        return arguments;
    }

    /**
     * Returns the English sentence for this reason, without a full stop.
     *
     * @param values the arguments, as many as {@link #arguments()} says
     * @return the sentence
     * @throws IllegalArgumentException if there are more or fewer
     */
    public String message(List<String> values) {
        Objects.requireNonNull(values, "values");
        if (values.size() != arguments) {
            throw new IllegalArgumentException(name() + " takes " + arguments
                    + " arguments, not " + values.size());
        }
        return String.format(Locale.ROOT, pattern, values.toArray());
    }
}

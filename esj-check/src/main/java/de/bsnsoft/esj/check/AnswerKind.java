package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;

/**
 * The answer a check gives to the person who received an invoice: is there something to do?
 *
 * <p>It is derived from the facts of the check and never changes the verdict or the exit
 * code. It says nothing about tax or law, and it never promises that an invoice is right.
 * {@code docs/answer.md} says how each comes about.
 */
@Preview
public enum AnswerKind {

    /** Nothing was found that needs a person. */
    CLEAR("clear"),

    /** Something was found that a person should look at. */
    REVIEW("review"),

    /** The invoice breaks a rule of the standard: the sender should send a corrected one. */
    CORRECTION("correction"),

    /**
     * The pages of the PDF name an account in another country than the data, or the data one
     * in another country than the pages: a common sign of a forged invoice. Nobody should pay
     * before the supplier confirmed the account on a number already known. It comes before
     * every other answer except {@link #NO_INVOICE}, and no text for the supplier goes with it.
     */
    DO_NOT_PAY("do-not-pay"),

    /** The file holds no e-invoice. */
    NO_INVOICE("no-invoice"),

    /** A part of the check did not run, and nothing was found in the part that ran. */
    PARTIAL("partial");

    private final String token;

    AnswerKind(String token) {
        this.token = token;
    }

    /**
     * Returns the word the JSON output writes.
     *
     * @return the word, for example {@code review}
     */
    public String token() {
        return token;
    }
}

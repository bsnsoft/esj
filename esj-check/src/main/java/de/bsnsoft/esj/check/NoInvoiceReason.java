package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;

/**
 * Why an answer is {@link AnswerKind#NO_INVOICE}. Most of them say that nothing was found or
 * nothing could be read, two that data is there which is no e-invoice under EN 16931 and
 * that ESJ reads out; {@link #dataThere()} tells them apart without a sentence.
 */
@Preview
public enum NoInvoiceReason {

    /** A PDF that carries no e-invoice. */
    NO_INVOICE_IN_PDF("no-invoice-in-pdf", false),

    /** A file of another kind: no PDF, no XML invoice and no ESJ document. */
    OTHER_KIND("other-kind", false),

    /** A file that could not be read at all, such as a damaged PDF. */
    UNREADABLE("unreadable", false),

    /** A file with no bytes, or with nothing but blanks. */
    EMPTY("empty", false),

    /** An XML file that is no invoice in a format EN 16931 knows. */
    OTHER_XML("other-xml", false),

    /**
     * An XML invoice of a format of its own, such as FatturaPA, KSeF FA or Facturae, which
     * ESJ recognizes by its root element and does not read; the sentence names the format.
     */
    OTHER_FORMAT("other-format", false),

    /**
     * A PDF that is protected by a password. Nothing of it was read, so whether it carries an
     * e-invoice is not known; ESJ takes no password.
     */
    PASSWORD("password", false),

    /**
     * A ZUGFeRD or Factur-X file of the profile MINIMUM or BASIC WL: structured data that
     * software can read, which is no e-invoice under EN 16931.
     */
    BOOKING_DATA("booking-data", true),

    /**
     * A ZUGFeRD 1.0 file, or an XML file of ZUGFeRD 1.0: structured data of a format older
     * than EN 16931, whose XML {@code esj extract} hands out of a PDF.
     */
    ZUGFERD_1("zugferd-1", true);

    private final String token;
    private final boolean dataThere;

    NoInvoiceReason(String token, boolean dataThere) {
        this.token = token;
        this.dataThere = dataThere;
    }

    /**
     * Returns the word the JSON output writes.
     *
     * @return the word, for example {@code zugferd-1}
     */
    public String token() {
        return token;
    }

    /**
     * Tells whether the file carries structured data that software can read, though no
     * e-invoice under EN 16931.
     *
     * @return {@code true} for {@link #BOOKING_DATA} and {@link #ZUGFERD_1}
     */
    public boolean dataThere() {
        return dataThere;
    }
}

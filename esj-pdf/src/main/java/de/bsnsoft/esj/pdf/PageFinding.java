package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.validate.Severity;
import java.util.Objects;
import java.util.Optional;

/**
 * What a page check has to say to a person.
 *
 * <p>A finding is a warning at most. The invoice is the XML, and a page that shows
 * something else does not make the XML wrong; it means that somebody has to look before
 * somebody pays. So no finding of this kind takes part in a verdict. A date or a VAT rate
 * that is not on the pages changes neither whom nor how much is paid, and its finding is
 * information.
 *
 * @param code     a stable, machine-readable identifier: {@code PAGE-IBAN-OTHER},
 *                 {@code PAGE-IBAN-MISSING}, {@code PAGE-VALUE-MISSING},
 *                 {@code PAGE-DUE-DATE-DISCOUNT} or {@code PAGE-NOT-COMPARED}
 * @param severity {@link Severity#WARNING}, or {@link Severity#INFO} for what was not
 *                 compared and for a date or a VAT rate that is not on the pages
 * @param path     the value the finding is about, empty where it is about all of them
 * @param message  human-readable English text, with any quoted fragment escaped
 */
@Preview
public record PageFinding(String code,
                          Severity severity,
                          Optional<SemanticPath> path,
                          String message) {

    /** The pages show another account number than the invoice. */
    public static final String IBAN_OTHER = "PAGE-IBAN-OTHER";

    /**
     * The pages show no account number, or none that is valid, or only another one of the
     * invoice.
     */
    public static final String IBAN_MISSING = "PAGE-IBAN-MISSING";

    /** The pages do not show a number, a date, an amount or a rate of the invoice. */
    public static final String VALUE_MISSING = "PAGE-VALUE-MISSING";

    /**
     * The due date of the invoice is the last day of a cash discount, and the pages grant a
     * longer period without it in the same statement about payment.
     */
    public static final String DUE_DATE_DISCOUNT = "PAGE-DUE-DATE-DISCOUNT";

    /** Some or all of the values were not compared. */
    public static final String NOT_COMPARED = "PAGE-NOT-COMPARED";

    /**
     * Checks that no member is {@code null}.
     *
     * @param code     the identifier
     * @param severity how much the finding weighs
     * @param path     the value the finding is about
     * @param message  the text
     * @throws NullPointerException if a member is {@code null}
     */
    public PageFinding {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(message, "message");
    }

    /**
     * Returns the finding as one line, in the form {@code SEVERITY code: message}.
     *
     * @return a one-line description
     */
    @Override
    public String toString() {
        return severity + " " + code + ": " + message;
    }
}

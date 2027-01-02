package de.bsnsoft.esj.internal;

import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.imports.ImportNote;
import java.math.BigDecimal;

/**
 * What both readers say about an amount the source writes with more fraction digits than an
 * amount of the standard carries, where the digits beyond the second are zeros.
 *
 * <p>{@code 319.860} and {@code 319.86} are the same number, and the semantic document holds
 * it in its canonical form; the note records that the sender wrote a third digit, which the
 * document no longer shows. An amount whose further digits are not zeros is a different
 * number and no business of this note: the value keeps its digits and the rules of the
 * standard fault it.
 */
public final class AmountScale {

    /** The fraction digits an amount of EN 16931 carries. */
    private static final int AMOUNT_SCALE = 2;

    private AmountScale() {
    }

    /**
     * Returns the note about the written scale of an amount.
     *
     * @param termId   the term
     * @param written  the number as the source writes it
     * @param built    the value the reader keeps
     * @param location the path of the value
     * @return the note, or {@code null} where there is nothing to say
     */
    public static ImportNote note(String termId, BigDecimal written, SemanticValue built,
                                  String location) {
        int kept = built.asDecimal().scale();
        if (written.scale() <= AMOUNT_SCALE || kept > AMOUNT_SCALE) {
            return null;
        }
        return new ImportNote(ImportNote.Kind.SCALE_REDUCED, ImportNote.Level.WARNING, location,
                "the element of " + termId + " is written with " + written.scale()
                        + " fraction digits, which is more than an amount of this standard"
                        + " carries, and the digits beyond the second are zeros; the value is"
                        + " the same number written with " + kept);
    }
}

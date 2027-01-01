package de.bsnsoft.esj.internal;

import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.imports.ImportNote;
import java.util.Set;

/**
 * How both readers take the identifier of a party from a cross industry invoice.
 *
 * <p>CII writes the identifier of the seller, the buyer, the payee and the place of
 * delivery, BT-29, BT-46, BT-60 and BT-71, in two elements: {@code ram:ID} and
 * {@code ram:GlobalID}. The binding gives the scheme of the identifier to
 * {@code ram:GlobalID} only. A document that writes {@code schemeID} at {@code ram:ID}
 * anyway still states a fact, and the two readers take it the same way:
 *
 * <ul>
 *   <li>A scheme at {@code ram:ID} that is a code of ISO/IEC 6523 is kept. Business rule
 *       BR-CL-10 asks exactly that of the scheme of these identifiers, so keeping it never
 *       turns an invoice that is valid into one that is not, and it is the scheme the
 *       document meant.</li>
 *   <li>Any other scheme at {@code ram:ID} is dropped and the identifier kept, with a
 *       note. The official CII artefacts reject such a document anyway (their BR-CL-11
 *       checks every {@code ram:ID} with a scheme against the same list), so the verdict
 *       does not hang on it, and the document carries no scheme the standard refuses.</li>
 *   <li>A scheme at {@code ram:GlobalID} is kept as it stands; there BR-CL-10 reads it.</li>
 * </ul>
 *
 * <p>Where a term that is not repeated arrives in both elements, the first value is kept,
 * except that a value with a scheme takes the place of an earlier one without: the two
 * elements are two spellings of the identifier and the one with the scheme says more. Two
 * values that differ in their content are reported, the second is skipped.
 */
public final class PartyIdentifiers {

    /** The terms of party identifiers CII writes in {@code ram:ID} and {@code ram:GlobalID}. */
    public static final Set<String> TERMS = Set.of("BT-29", "BT-46", "BT-60", "BT-71");

    private PartyIdentifiers() {
    }

    /**
     * Tells whether a term is the identifier of a party.
     *
     * @param termId the term identifier
     * @return whether it is one of {@link #TERMS}
     */
    public static boolean isPartyIdentifier(String termId) {
        return TERMS.contains(termId);
    }

    /**
     * Returns the scheme a {@code ram:ID} of a party keeps.
     *
     * @param scheme the content of its {@code schemeID}, or {@code null}
     * @return the scheme, stripped, where it is a code of ISO/IEC 6523, else {@code null}
     */
    public static String kept(String scheme) {
        if (scheme == null) {
            return null;
        }
        String stripped = scheme.strip();
        return IcdCodes.contains(stripped) ? stripped : null;
    }

    /**
     * Returns the scheme a {@code ram:ID} of a party drops.
     *
     * @param scheme the content of its {@code schemeID}, or {@code null}
     * @return the scheme, stripped, where it is present and no code of ISO/IEC 6523, else
     *         {@code null}
     */
    public static String dropped(String scheme) {
        if (scheme == null) {
            return null;
        }
        String stripped = scheme.strip();
        return stripped.isEmpty() || IcdCodes.contains(stripped) ? null : stripped;
    }

    /**
     * Returns the note that says a scheme at {@code ram:ID} was dropped.
     *
     * @param termId   the term the identifier stands for
     * @param scheme   the dropped scheme
     * @param location the path of the identifier
     * @return the note, a warning
     */
    public static ImportNote droppedNote(String termId, String scheme, String location) {
        return new ImportNote(ImportNote.Kind.COMPONENT_DROPPED, location,
                "the scheme " + scheme + " the ID element of " + termId + " carries is no code"
                        + " of ISO/IEC 6523, so it was dropped and the identifier kept");
    }

    /**
     * Tells whether a second value of a party identifier takes the place of the first.
     *
     * @param taken the value at the path
     * @param next  the value that arrives for the same path
     * @return whether the first has no scheme and the second has one
     */
    public static boolean replaces(SemanticValue taken, SemanticValue next) {
        return taken.scheme() == null && next.scheme() != null;
    }

    /**
     * Returns the note that says two values of one party identifier differ.
     *
     * @param termId   the term
     * @param kept     the value that is kept
     * @param skipped  the value that is skipped
     * @param location the path
     * @return the note, a warning
     */
    public static ImportNote differingNote(String termId, SemanticValue kept,
                                           SemanticValue skipped, String location) {
        return new ImportNote(ImportNote.Kind.DUPLICATE_PATH, location,
                "two elements of " + termId + " state different identifiers, "
                        + describe(kept) + " and " + describe(skipped) + "; "
                        + describe(kept) + " is kept and the other was skipped");
    }

    private static String describe(SemanticValue value) {
        return value.scheme() == null
                ? "'" + value.canonicalContent() + "'"
                : "'" + value.canonicalContent() + "' (scheme " + value.scheme() + ")";
    }
}

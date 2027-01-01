package de.bsnsoft.esj.internal;

import de.bsnsoft.esj.imports.ImportNote;
import java.util.Map;
import java.util.Set;

/**
 * The schemes a syntax writes at terms the standard gives no scheme, because the syntax
 * tells the term by them, and what both readers say about a scheme at such a term.
 *
 * <p>The tax registrations of the seller, the buyer and the tax representative, BT-31,
 * BT-32, BT-48 and BT-63, carry {@code VA} or {@code FC} in a cross industry invoice and
 * {@code VAT} in UBL; the bank assigned creditor identifier, BT-90, carries {@code SEPA} in
 * UBL. Every well-formed invoice writes them, so dropping one says nothing about the
 * document and neither reader reports it. Any other scheme at these terms is dropped with an
 * informational note, and so is an empty one, by both readers and in the same words.
 */
public final class RegistrationSchemes {

    private static final Set<String> TAX = Set.of("VA", "FC", "VAT");

    private static final Map<String, Set<String>> EXPECTED = Map.of(
            "BT-31", TAX,
            "BT-32", TAX,
            "BT-48", TAX,
            "BT-63", TAX,
            "BT-90", Set.of("SEPA"));

    private RegistrationSchemes() {
    }

    /**
     * Tells whether a term is one whose scheme the syntax uses to tell it apart.
     *
     * @param termId the term identifier
     * @return whether a scheme at it is looked at here
     */
    public static boolean covers(String termId) {
        return EXPECTED.containsKey(termId);
    }

    /**
     * Tells whether a scheme is the one the syntax writes at a term.
     *
     * @param termId the term identifier
     * @param scheme the scheme, stripped
     * @return whether dropping it goes without a note
     */
    public static boolean expected(String termId, String scheme) {
        return EXPECTED.getOrDefault(termId, Set.of()).contains(scheme);
    }

    /**
     * Returns the note about a scheme at a term that has none in the standard.
     *
     * @param termId   the term identifier
     * @param scheme   the scheme as the source writes it, or {@code null}
     * @param location the path of the value
     * @return the note, or {@code null} where the scheme is absent or expected
     */
    public static ImportNote note(String termId, String scheme, String location) {
        if (scheme == null) {
            return null;
        }
        String stripped = scheme.strip();
        if (stripped.isEmpty()) {
            return new ImportNote(ImportNote.Kind.COMPONENT_DROPPED,
                    ImportNote.Level.INFORMATION, location,
                    "the scheme of " + termId + " is empty, so it was dropped");
        }
        if (expected(termId, stripped)) {
            return null;
        }
        return new ImportNote(ImportNote.Kind.COMPONENT_DROPPED, ImportNote.Level.INFORMATION,
                location, "the registry lists no scheme component for " + termId
                        + ", so the one the source syntax carried was dropped");
    }
}

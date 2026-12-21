package de.bsnsoft.esj.internal;

import de.bsnsoft.esj.imports.ImportNote;
import java.util.Set;

/**
 * Which lines of a ZUGFeRD / Factur-X document of the profile EXTENDED are no invoice
 * lines, for the two importers, which have to leave out the same ones and say the same of
 * them.
 *
 * <p>EXTENDED writes a hierarchy of lines into one flat list and gives a line a status
 * (BT-X-8). Only a line of the status {@code DETAIL}, or of none, counts in the totals of
 * the invoice. A {@code GROUP} is a heading whose amount repeats that of the lines below
 * it, and an {@code INFORMATION} is a remark. Read as invoice lines (BG-25), they would
 * make a document whose lines do not add up to the sum it states.
 *
 * <p>The status belongs to that one profile. XRechnung writes the same element with
 * another meaning, so an importer asks {@link #isExtended(String)} first.
 */
public final class ExtendedLines {

    /**
     * The specification identifiers (BT-24) of the profile: the one of Factur-X, which
     * ZUGFeRD writes since 2.1, and the one of ZUGFeRD 2.0, which the code list of the
     * profile still admits.
     */
    private static final Set<String> PROFILES = Set.of(
            "urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended",
            "urn:cen.eu:en16931:2017#conformant#urn:zugferd.de:2p0:extended");

    private static final String GROUP = "GROUP";

    private static final Set<String> NOT_COUNTED = Set.of(GROUP, "INFORMATION");

    /** Where the notes of both importers are located: the business group that is missing. */
    private static final String LOCATION = "BG-25";

    /** The characters of a line identifier a note reproduces. */
    private static final int IDENTIFIER_CHARACTERS = 40;

    private ExtendedLines() {
        throw new AssertionError("no instances");
    }

    /**
     * Tells whether a specification identifier is one of the profile EXTENDED.
     *
     * @param identifier the content of BT-24, or {@code null} where the document states none
     * @return whether the statuses of its lines are those of that profile
     */
    public static boolean isExtended(String identifier) {
        return identifier != null && PROFILES.contains(identifier.strip());
    }

    /**
     * Tells whether a line of this status is no invoice line. A status the profile does not
     * know leaves the line in: the rules of the profile report it, and a line is never left
     * out on a guess.
     *
     * @param status the content of the status element
     * @return whether the line counts in no total of the invoice
     */
    public static boolean isLeftOut(String status) {
        return NOT_COUNTED.contains(status.strip());
    }

    /**
     * Returns what an importer reports of a line it left out.
     *
     * @param identifier the content of the line identifier (BT-126), or {@code null} where
     *                   the line states none
     * @param status     the status of the line, one that {@link #isLeftOut(String)} names
     * @return the note
     */
    public static ImportNote note(String identifier, String status) {
        String line = identifier == null || identifier.isBlank()
                ? "a line without an identifier (BT-126)"
                : "the line \"" + Messages.forMessage(identifier.strip(), IDENTIFIER_CHARACTERS)
                        + "\" (BT-126)";
        String stripped = status.strip();
        return new ImportNote(ImportNote.Kind.LINE_NOT_COUNTED, LOCATION, line
                + " has the status " + stripped + ", which the profile EXTENDED does not count"
                + " as an invoice line, so it was left out; " + (stripped.equals(GROUP)
                        ? "the detail lines it groups carry the amounts"
                        : "it adds to no total of the invoice"));
    }
}

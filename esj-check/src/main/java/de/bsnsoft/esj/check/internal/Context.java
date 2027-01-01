package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.pdf.PageCheckReport;
import java.util.Optional;

/**
 * What a check is run with besides its input: the bounds, the reader, the attachment a
 * caller picked, the environment packs are found through, and where its notes go.
 *
 * <p>The command line hands in its own streams and flags; {@code InvoiceCheck} hands in the
 * options of a library caller and says nothing. The check itself reads neither a flag nor a
 * stream.
 */
public interface Context {

    /**
     * Returns the bounds of this run.
     *
     * @return the bounds
     */
    Bounds bounds();

    /**
     * Tells whether a document that is not written in the encoding it declares is refused
     * rather than recoded, where a command reads rather than validates.
     *
     * @return whether the run is strict
     */
    boolean strict();

    /**
     * Tells whether the run explains what it does.
     *
     * @return whether verbose notes are wanted
     */
    boolean verbose();

    /**
     * Returns the reader an XML invoice is read with.
     *
     * @return the importer
     */
    Importer importer();

    /**
     * Returns the reader behind {@link Importer#XSLT}, which this module does not carry.
     *
     * @return the reader, or an empty optional where none was handed in
     */
    default Optional<XsltReader> xslt() {
        return Optional.empty();
    }

    /**
     * Returns the name of the attachment a caller picked in a PDF.
     *
     * @return the name, or {@code null} where none was picked
     */
    String attachment();

    /**
     * Returns the position of the attachment a caller picked in a PDF.
     *
     * @return the position, or {@code null} where none was picked
     */
    Integer attachmentIndex();

    /**
     * Returns one variable of the environment the run reads its settings from.
     *
     * @param name the name of the variable
     * @return its value, or an empty optional where it is not set
     */
    Optional<String> environment(String name);

    /**
     * Passes on one line of a diagnostic, as it is.
     *
     * @param text the line
     */
    void diagnostic(String text);

    /**
     * Passes on a warning.
     *
     * @param text the warning
     */
    void warning(String text);

    /**
     * Passes on a piece of information.
     *
     * @param text the information
     */
    void information(String text);

    /**
     * Passes on an explanation, where {@link #verbose()} asks for them.
     *
     * @param text the explanation
     */
    void verbose(String text);

    /**
     * Writes the report of the esj checks down where nobody reads it, the way the caller
     * will write it later, so that one it cannot write is replaced while the run can still
     * say so. It writes nothing unless a caller writes reports of its own.
     *
     * @param report  what the comparison came to
     * @param invoice the invoice that was compared
     */
    default void rehearse(PageCheckReport report, SemanticDocument invoice) {
        PageStep.Rehearsal.NONE.rehearse(report, invoice);
    }
}

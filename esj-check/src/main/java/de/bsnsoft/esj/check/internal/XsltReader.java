package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.imports.ImportResult;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.xml.EncodingMode;

/**
 * The second reader of an XML invoice, which the command line offers with
 * {@code --importer xslt} and this module does not carry.
 */
@FunctionalInterface
public interface XsltReader {

    /**
     * Reads an XML invoice into the semantic model.
     *
     * @param input    the input
     * @param syntax   the syntax it was found to be written in
     * @param registry the registry the document is read against
     * @param bounds   the bounds of this run
     * @param mode     what happens to bytes that are not written in the declared encoding
     * @return the document with the report of its import
     * @throws CheckException where the input cannot be read or a bound was reached
     */
    ImportResult read(Input input, InputSyntax syntax, Registry registry, Bounds bounds,
                      EncodingMode mode);
}

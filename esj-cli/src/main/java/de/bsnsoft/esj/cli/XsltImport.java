package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.check.internal.Bounds;
import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.InputSyntax;
import de.bsnsoft.esj.check.internal.LimitRefusal;
import de.bsnsoft.esj.check.internal.XsltReader;
import de.bsnsoft.esj.imports.ImportResult;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.xml.EncodingMode;
import de.bsnsoft.esj.xr.XrException;
import de.bsnsoft.esj.xr.XrImporter;

/**
 * The XSLT path of {@code --importer xslt}: the second reader of an XML invoice, which this
 * tool offers and the library module that checks an invoice does not carry.
 */
final class XsltImport implements XsltReader {

    /** The one reader; it holds nothing. */
    static final XsltImport READER = new XsltImport();

    private XsltImport() {
    }

    /** Reads an XML input with the XSLT path. */
    @Override
    public ImportResult read(Input input, InputSyntax syntax, Registry registry, Bounds bounds,
                             EncodingMode mode) {
        XrImporter importer =
                new XrImporter(registry, bounds.maxInputBytes(), bounds.readerLimits())
                        .withEncodingMode(mode);
        try {
            // The front door of both readers raises an XmlEncodingException, which is no
            // XrException: what it means for the run is decided one level up, and it is not
            // folded into the sentence about the syntax below.
            return LimitRefusal.during(limit -> bounds.refusal(input.name(), limit.getMessage()),
                    () -> syntax == InputSyntax.CII
                            ? importer.readCii(input.bytes())
                            : importer.readUbl(input.bytes()));
        } catch (XrException e) {
            throw CliException.input("cannot read " + input.name() + " as "
                    + syntax.label() + ": " + e.getMessage(), e);
        }
    }
}

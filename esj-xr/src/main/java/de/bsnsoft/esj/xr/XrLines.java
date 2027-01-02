package de.bsnsoft.esj.xr;

import de.bsnsoft.esj.imports.ImportNote;
import de.bsnsoft.esj.internal.ExtendedLines;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import de.bsnsoft.esj.xr.internal.XmlFrontDoor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.sf.saxon.s9api.XdmNode;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.XMLFilterImpl;

/**
 * Takes the lines that are no invoice lines out of a CII document of the profile EXTENDED
 * of ZUGFeRD / Factur-X, before the stylesheets see it.
 *
 * <p>The stylesheets know EN 16931 and turn every line element into an invoice line
 * (BG-25). {@link ExtendedLines} says which lines of that profile are none. They are left
 * out of the source tree rather than out of the result, so that neither the mapper nor
 * {@link XrCoverage} has to know of them, and a second parse is the whole cost, which only
 * a document that has such a line pays.
 */
final class XrLines {

    private static final List<String> SPECIFICATION = List.of("ExchangedDocumentContext",
            "GuidelineSpecifiedDocumentContextParameter", "ID");

    private static final String TRANSACTION = "SupplyChainTradeTransaction";

    private static final String LINE = "IncludedSupplyChainTradeLineItem";

    private static final List<String> STATUS =
            List.of("AssociatedDocumentLineDocument", "LineStatusReasonCode");

    private static final List<String> IDENTIFIER =
            List.of("AssociatedDocumentLineDocument", "LineID");

    private XrLines() {
        throw new AssertionError("no instances");
    }

    /**
     * What is left of a source document.
     *
     * @param document the document node the stylesheets are given
     * @param notes    one note per line that was left out, in document order
     */
    record Counted(XdmNode document, List<ImportNote> notes) { }

    /**
     * Returns the document without the lines that are no invoice lines.
     *
     * <p>The same parse applies what {@link XrPaymentTerms} settled of the due date and the
     * payment terms, so that a document pays for one second parse at most.
     *
     * @param xml      the bytes the document was parsed from
     * @param document the document node
     * @param syntax   the syntax of the document
     * @param terms    what is changed of the due date and the payment terms
     * @return the document itself where every line of it is an invoice line and nothing
     *         of the payment terms is changed
     */
    static Counted counted(byte[] xml, XdmNode document, InvoiceSyntax syntax,
                           XrPaymentTerms.Plan terms) {
        XdmNode root = XrTransformer.rootElement(document);
        List<ImportNote> notes = new ArrayList<>();
        Set<Integer> leftOut = new HashSet<>();
        if (syntax == InvoiceSyntax.CII && ExtendedLines.isExtended(first(root, SPECIFICATION))) {
            leave(root, notes, leftOut);
        }
        if (leftOut.isEmpty() && !terms.edits()) {
            return new Counted(document, List.of());
        }
        XMLReader reader = XmlFrontDoor.newXmlReader();
        if (terms.edits()) {
            reader = terms.filter(reader);
        }
        if (!leftOut.isEmpty()) {
            reader = new WithoutLines(reader, leftOut);
        }
        return new Counted(XmlFrontDoor.parse(xml, reader), notes);
    }

    /** Finds the lines that are no invoice lines, and the note about each of them. */
    private static void leave(XdmNode root, List<ImportNote> notes, Set<Integer> leftOut) {
        int position = 0;
        for (XdmNode line : XrCoverage.along(List.of(root), List.of(TRANSACTION, LINE))) {
            for (XdmNode status : XrCoverage.along(List.of(line), STATUS)) {
                if (ExtendedLines.isLeftOut(status.getStringValue())) {
                    leftOut.add(position);
                    notes.add(ExtendedLines.note(first(line, IDENTIFIER),
                            status.getStringValue()));
                    break;
                }
            }
            position++;
        }
    }

    private static String first(XdmNode from, List<String> path) {
        List<XdmNode> found = XrCoverage.along(List.of(from), path);
        return found.isEmpty() ? null : found.get(0).getStringValue();
    }

    /** Passes a document on without the line elements at the given positions. */
    private static final class WithoutLines extends XMLFilterImpl {

        private final Set<Integer> leftOut;

        /** The prefixes declared on the element that comes next. */
        private final List<String[]> declared = new ArrayList<>();

        private int depth;
        private int position;
        private boolean inTransaction;

        /** The depth of the line that is being passed over, or 0. */
        private int skipping;

        private WithoutLines(XMLReader parent, Set<Integer> leftOut) {
            super(parent);
            this.leftOut = leftOut;
        }

        @Override
        public void startPrefixMapping(String prefix, String uri) {
            declared.add(new String[] {prefix, uri});
        }

        @Override
        public void endPrefixMapping(String prefix) throws SAXException {
            if (skipping == 0) {
                super.endPrefixMapping(prefix);
            }
        }

        @Override
        public void startElement(String uri, String localName, String name,
                                 Attributes attributes) throws SAXException {
            depth++;
            if (depth == 2) {
                inTransaction = localName.equals(TRANSACTION);
            }
            if (skipping == 0 && depth == 3 && inTransaction && localName.equals(LINE)
                    && leftOut.contains(position++)) {
                skipping = depth;
            }
            if (skipping == 0) {
                for (String[] mapping : declared) {
                    super.startPrefixMapping(mapping[0], mapping[1]);
                }
                super.startElement(uri, localName, name, attributes);
            }
            declared.clear();
        }

        @Override
        public void endElement(String uri, String localName, String name) throws SAXException {
            if (skipping == 0) {
                super.endElement(uri, localName, name);
            } else if (skipping == depth) {
                skipping = 0;
            }
            depth--;
        }

        @Override
        public void characters(char[] text, int start, int length) throws SAXException {
            if (skipping == 0) {
                super.characters(text, start, length);
            }
        }

        @Override
        public void ignorableWhitespace(char[] text, int start, int length)
                throws SAXException {
            if (skipping == 0) {
                super.ignorableWhitespace(text, start, length);
            }
        }

        @Override
        public void processingInstruction(String target, String data) throws SAXException {
            if (skipping == 0) {
                super.processingInstruction(target, data);
            }
        }
    }
}

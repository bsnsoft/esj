package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.xr.XrFormatException;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import de.bsnsoft.esj.xr.internal.XmlFrontDoor;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.sf.saxon.s9api.XdmNode;
import org.xml.sax.Attributes;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

/**
 * The first block: is this XML at all, and does it say what it is written in.
 *
 * <p>It runs before the schema and before the rules, and nothing runs after it if it
 * fails. Bytes that are not well-formed XML have no elements to validate, and bytes whose
 * encoding is not the one they declare have no text to read, so a schema finding or a
 * rule finding made on them would describe a document nobody sent.
 *
 * <p>The parser is the one of {@code XmlFrontDoor}: it refuses a document type
 * declaration outright, fetches no external entity, no external subset, no DTD and no
 * schema, and processes no XInclude. A document that carries one of those is refused
 * here, with the parser's own words, and never reaches the schema.
 */
final class XmlCheck {

    /** The code of a finding about the encoding of a document. */
    static final String ENCODING = "XML-ENCODING";

    /** The code of a finding about a document that is not XML this engine reads. */
    static final String NOT_WELL_FORMED = "XML-NOT-WELL-FORMED";

    private XmlCheck() {
        throw new AssertionError("no instances");
    }

    /**
     * The outcome: what was found, and the tree if one could be built.
     *
     * @param findings what was found, empty for a document that is what it says it is
     * @param document the parsed document, empty where it could not be parsed
     */
    record Result(List<SyntaxFinding> findings, Optional<XdmNode> document) {
    }

    /**
     * Checks a document and parses it.
     *
     * @param xml the bytes of the document
     * @return the outcome
     */
    static Result check(byte[] xml) {
        Optional<String> encoding = XmlEncoding.problem(xml);
        if (encoding.isPresent()) {
            return new Result(List.of(finding(ENCODING, encoding.get(), -1, -1)),
                    Optional.empty());
        }
        List<SyntaxFinding> findings = new ArrayList<>();
        XMLReader reader = XmlFrontDoor.newXmlReader();
        reader.setErrorHandler(new Collecting(findings));
        try {
            XdmNode document = XmlFrontDoor.parse(xml, reader);
            return new Result(List.copyOf(findings), Optional.of(document));
        } catch (XrFormatException e) {
            if (findings.isEmpty()) {
                findings.add(finding(NOT_WELL_FORMED, Text.normalize(e.getMessage()), -1, -1));
            }
            return new Result(List.copyOf(findings), Optional.empty());
        }
    }

    /**
     * What a read of a document as a stream found: the findings, and where it is well-formed,
     * the root element and the specification identifier it names.
     *
     * @param findings        what was found, empty for a document that is what it says it is
     * @param root            the namespace and the local name of the root element, empty
     *                        where the document is not well-formed
     * @param customizationId the text of BT-24 where the root is of a syntax the standard
     *                        binds and names one, trimmed, otherwise empty
     */
    record Scan(List<SyntaxFinding> findings, Optional<String[]> root, String customizationId) {
    }

    /**
     * Checks a document as a stream, without building a tree of it.
     *
     * <p>It reads the same bytes with the same parser as {@link #check(byte[])}, and finds the
     * same faults, but keeps nothing of the document except the name of its root element and
     * the text of BT-24, which decide which artefacts apply. A run that leaves the rule sets
     * out needs no more, and the memory a tree of a large document costs is what it is for.
     *
     * @param xml the bytes of the document
     * @return the outcome
     */
    static Scan scan(byte[] xml) {
        Optional<String> encoding = XmlEncoding.problem(xml);
        if (encoding.isPresent()) {
            return new Scan(List.of(finding(ENCODING, encoding.get(), -1, -1)),
                    Optional.empty(), "");
        }
        List<SyntaxFinding> findings = new ArrayList<>();
        XMLReader reader = XmlFrontDoor.newXmlReader();
        reader.setErrorHandler(new Collecting(findings));
        Profile profile = new Profile();
        reader.setContentHandler(profile);
        try {
            reader.parse(new InputSource(new ByteArrayInputStream(xml)));
        } catch (SAXException | IOException e) {
            if (findings.isEmpty()) {
                findings.add(finding(NOT_WELL_FORMED, Text.normalize(String.valueOf(
                        e.getMessage())), -1, -1));
            }
            return new Scan(List.copyOf(findings), Optional.empty(), "");
        }
        boolean fatal = findings.stream().anyMatch(SyntaxFinding::fatal);
        if (fatal || profile.root == null) {
            return new Scan(List.copyOf(findings), Optional.empty(), "");
        }
        return new Scan(List.copyOf(findings), Optional.of(profile.root),
                profile.value == null ? "" : profile.value.toString().strip());
    }

    /**
     * Keeps the root element and the text of BT-24 of a document read as a stream: the
     * element {@code CustomizationID} under the root of a UBL document, and
     * {@code ExchangedDocumentContext/GuidelineSpecifiedDocumentContextParameter/ID} under
     * the root of a CII document, the first of each, by local name as {@link Profiles}
     * reads them from a tree.
     */
    private static final class Profile extends DefaultHandler {

        private static final List<String> UBL = List.of("CustomizationID");

        private static final List<String> CII = List.of("ExchangedDocumentContext",
                "GuidelineSpecifiedDocumentContextParameter", "ID");

        private String[] root;
        private List<String> wanted = List.of();
        private boolean[] taken = new boolean[0];
        private int depth;
        private int chosen;
        private StringBuilder value;
        private boolean reading;

        @Override
        public void startElement(String uri, String localName, String qName,
                                 Attributes attributes) {
            if (root == null) {
                root = new String[] {uri, localName};
                wanted = InvoiceSyntax.of(uri, localName).map(syntax -> switch (syntax) {
                    case UBL_INVOICE, UBL_CREDIT_NOTE -> UBL;
                    case CII -> CII;
                }).orElse(List.of());
                taken = new boolean[wanted.size()];
                return;
            }
            depth++;
            // The first child of each name on the way down is the one a walk over the tree
            // takes, and an element is only looked at below the one that was taken above it.
            if (chosen == depth - 1 && depth <= wanted.size() && !taken[depth - 1]
                    && wanted.get(depth - 1).equals(localName)) {
                taken[depth - 1] = true;
                chosen = depth;
                if (depth == wanted.size()) {
                    value = new StringBuilder();
                    reading = true;
                }
            }
        }

        @Override
        public void characters(char[] characters, int start, int length) {
            if (reading && value.length() < MAX_PROFILE_CHARACTERS) {
                value.append(characters, start, Math.min(length,
                        MAX_PROFILE_CHARACTERS - value.length()));
            }
        }

        @Override
        public void endElement(String uri, String localName, String qName) {
            if (depth == 0) {
                return;
            }
            if (chosen == depth) {
                chosen = depth - 1;
                reading = false;
            }
            depth--;
        }
    }

    /**
     * The longest BT-24 a stream read keeps. An identifier of a specification is a short
     * string, and a document that puts megabytes there is kept from costing them.
     */
    private static final int MAX_PROFILE_CHARACTERS = 4096;

    private static SyntaxFinding finding(String code, String message, int line, int column) {
        return new SyntaxFinding(Engine.PARSER, FindingCategory.XML, Severity.ERROR,
                Severity.ERROR, code, message, "", line, column, "", "", "", "");
    }

    /**
     * Keeps what the parser complains about instead of letting it end the read. A
     * document is read once, and a caller is better served by the three places it is
     * broken than by the first of them.
     */
    private record Collecting(List<SyntaxFinding> findings) implements ErrorHandler {

        @Override
        public void warning(SAXParseException e) {
            findings.add(new SyntaxFinding(Engine.PARSER, FindingCategory.XML,
                    Severity.WARNING, Severity.WARNING, NOT_WELL_FORMED,
                    Text.normalize(e.getMessage()), "", e.getLineNumber(),
                    e.getColumnNumber(), "", "", "", ""));
        }

        @Override
        public void error(SAXParseException e) {
            findings.add(finding(NOT_WELL_FORMED, Text.normalize(e.getMessage()),
                    e.getLineNumber(), e.getColumnNumber()));
        }

        @Override
        public void fatalError(SAXParseException e) throws SAXParseException {
            findings.add(finding(NOT_WELL_FORMED, Text.normalize(e.getMessage()),
                    e.getLineNumber(), e.getColumnNumber()));
            throw e;
        }
    }
}

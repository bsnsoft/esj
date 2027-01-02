package de.bsnsoft.esj.xr;

import de.bsnsoft.esj.imports.ImportNote;
import de.bsnsoft.esj.internal.PaymentTerms;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.sf.saxon.s9api.QName;
import net.sf.saxon.s9api.XdmNode;
import net.sf.saxon.s9api.XdmNodeKind;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.XMLFilterImpl;

/**
 * Settles the payment due date (BT-9) and the text of the payment terms (BT-20) of a source
 * document, before the stylesheets see it, the way {@link PaymentTerms} says both importers
 * do.
 *
 * <p>The stylesheets join every due date of a CII document into one string, which is no
 * date, and write every note of the payment terms of a UBL document as a value of its own.
 * Rather than undo that in the result, the source tree the stylesheets are given holds the
 * one due date that was settled and one text element with every text joined, so that
 * neither the mapper nor {@link XrCoverage} has to know of it. A document with at most one
 * due date and at most one text costs nothing.
 *
 * <p>The element chains are those of {@code model/bindings/}, for BT-9 and BT-20; a test of
 * {@code esj-bindings} holds them to the tables.
 */
final class XrPaymentTerms {

    static final String RAM =
            "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100";
    static final String UDT = "urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100";
    static final String CAC =
            "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    static final String CBC =
            "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";

    private static final QName FORMAT = new QName("format");
    private static final String FORMAT_102 = "102";

    /**
     * Where a syntax writes the due date and the text.
     *
     * @param date       the chain of elements from the root down to a due date
     * @param format102  whether the last of them carries the format qualifier 102
     * @param text       the chain down to a text of the payment terms
     */
    record Spec(List<PaymentTerms.Step> date, boolean format102, List<PaymentTerms.Step> text) {
    }

    /**
     * What is changed in the source.
     *
     * @param syntax    the syntax of the source
     * @param dropDates the numbers of the due dates left out, in document order from 0
     * @param dropTexts the numbers of the texts left out
     * @param replaced  the number of the text whose content is replaced, or -1
     * @param text      the content it is replaced with
     * @param notes     the notes about it, behind those of the mapper
     */
    record Plan(InvoiceSyntax syntax,
                Set<Integer> dropDates,
                Set<Integer> dropTexts,
                int replaced,
                String text,
                List<ImportNote> notes) {

        /** Tells whether the source has to be parsed again. */
        boolean edits() {
            return !dropDates.isEmpty() || !dropTexts.isEmpty() || replaced >= 0;
        }

        /** Returns a reader that passes the source on with the changes. */
        XMLReader filter(XMLReader parent) {
            return new Settling(parent, this, spec(syntax));
        }
    }

    private XrPaymentTerms() {
        throw new AssertionError("no instances");
    }

    /** Returns where a syntax writes the due date and the text. */
    static Spec spec(InvoiceSyntax syntax) {
        PaymentTerms.Step root = new PaymentTerms.Step(syntax.namespace(), syntax.localName());
        List<PaymentTerms.Step> container = PaymentTerms.Layout.of(syntax).container();
        return switch (syntax) {
            case CII -> new Spec(append(container,
                    new PaymentTerms.Step(RAM, "DueDateDateTime"),
                    new PaymentTerms.Step(UDT, "DateTimeString")), true,
                    append(container, new PaymentTerms.Step(RAM, "Description")));
            case UBL_CREDIT_NOTE -> new Spec(append(container,
                    new PaymentTerms.Step(CBC, "PaymentDueDate")), false,
                    List.of(root, new PaymentTerms.Step(CAC, "PaymentTerms"),
                            new PaymentTerms.Step(CBC, "Note")));
            case UBL_INVOICE -> new Spec(List.of(root, new PaymentTerms.Step(CBC, "DueDate")),
                    false, List.of(root, new PaymentTerms.Step(CAC, "PaymentTerms"),
                            new PaymentTerms.Step(CBC, "Note")));
        };
    }

    private static List<PaymentTerms.Step> append(List<PaymentTerms.Step> chain,
                                                  PaymentTerms.Step... more) {
        List<PaymentTerms.Step> all = new ArrayList<>(chain);
        all.addAll(List.of(more));
        return List.copyOf(all);
    }

    /**
     * Reads the due dates and texts of a source document and settles them.
     *
     * @param root   the root element
     * @param syntax the syntax of the document
     * @return what is to be changed
     */
    static Plan plan(XdmNode root, InvoiceSyntax syntax) {
        PaymentTerms.Layout layout = PaymentTerms.Layout.of(syntax);
        Spec spec = spec(syntax);
        PaymentTerms.Reading reading = new PaymentTerms.Reading(layout);
        List<PaymentTerms.Step> path = new ArrayList<>();
        walk(root, path, layout, spec, reading, new int[1]);
        PaymentTerms.Settled settled = reading.settle();
        Set<Integer> dropDates = new HashSet<>();
        if (!settled.keepsEveryDueDate()) {
            for (int i = 0; i < settled.contents().size(); i++) {
                if (!settled.kept().contains(i)) {
                    dropDates.add(i);
                }
            }
        }
        List<ImportNote> notes = new ArrayList<>();
        for (String raw : settled.malformedDueDates()) {
            notes.add(PaymentTerms.malformed(raw, layout.isFormat102()));
        }
        notes.addAll(settled.notes());
        Set<Integer> dropTexts = new HashSet<>();
        int replaced = -1;
        if (settled.joined()) {
            int texts = reading.textCount();
            for (int i = 0; i < texts; i++) {
                dropTexts.add(i);
            }
            if (settled.text() != null) {
                replaced = 0;
                dropTexts.remove(0);
            }
        }
        return new Plan(syntax, Set.copyOf(dropDates), Set.copyOf(dropTexts), replaced,
                settled.text(), List.copyOf(notes));
    }

    /** Visits the elements along the chains of the spec, in document order. */
    private static void walk(XdmNode element,
                             List<PaymentTerms.Step> path,
                             PaymentTerms.Layout layout,
                             Spec spec,
                             PaymentTerms.Reading reading,
                             int[] texts) {
        path.add(new PaymentTerms.Step(namespace(element), element.getNodeName().getLocalName()));
        boolean container = path.equals(layout.container());
        if (container) {
            reading.open();
        }
        if (path.equals(spec.date())
                && (!spec.format102() || FORMAT_102.equals(element.getAttributeValue(FORMAT)))) {
            reading.dueDate(element.getStringValue());
        } else if (path.equals(spec.text())) {
            reading.text(element.getStringValue());
        } else if (isPrefix(path, spec.date()) || isPrefix(path, spec.text())
                || isPrefix(path, layout.container())) {
            for (XdmNode child : element.children()) {
                if (child.getNodeKind() != XdmNodeKind.ELEMENT) {
                    continue;
                }
                if (container) {
                    reading.child(namespace(child), child.getNodeName().getLocalName());
                }
                walk(child, path, layout, spec, reading, texts);
            }
        }
        if (container) {
            reading.close();
        }
        path.remove(path.size() - 1);
    }

    private static String namespace(XdmNode element) {
        String uri = element.getNodeName().getNamespace();
        return uri == null ? "" : uri;
    }

    private static boolean isPrefix(List<PaymentTerms.Step> path, List<PaymentTerms.Step> of) {
        return path.size() < of.size() && of.subList(0, path.size()).equals(path);
    }

    /** Passes a document on with the due dates and texts of a plan. */
    private static final class Settling extends XMLFilterImpl {

        private final Plan plan;
        private final Spec spec;
        private final List<PaymentTerms.Step> path = new ArrayList<>();
        private final List<String[]> declared = new ArrayList<>();

        /** For each open element, how many prefix mappings of its own were held back. */
        private final List<Integer> heldBack = new ArrayList<>();

        /** The ends of prefix mappings still to be held back. */
        private int swallow;
        private int dates;
        private int texts;

        /** The depth of the element that is being passed over, or 0. */
        private int skipping;

        /** The depth of the element whose content is being replaced, or 0. */
        private int replacing;

        private Settling(XMLReader parent, Plan plan, Spec spec) {
            super(parent);
            this.plan = plan;
            this.spec = spec;
        }

        @Override
        public void startPrefixMapping(String prefix, String uri) {
            declared.add(new String[] {prefix, uri});
        }

        @Override
        public void endPrefixMapping(String prefix) throws SAXException {
            if (swallow > 0) {
                swallow--;
            } else if (skipping == 0 && replacing == 0) {
                super.endPrefixMapping(prefix);
            }
        }

        @Override
        public void startElement(String uri, String localName, String name,
                                 Attributes attributes) throws SAXException {
            path.add(new PaymentTerms.Step(uri == null ? "" : uri, localName));
            int depth = path.size();
            boolean replace = false;
            if (skipping == 0 && replacing == 0) {
                if (path.equals(spec.date()) && (!spec.format102()
                        || FORMAT_102.equals(attributes.getValue("", "format")))) {
                    if (plan.dropDates().contains(dates++)) {
                        skipping = depth;
                    }
                } else if (path.equals(spec.text())) {
                    int number = texts++;
                    if (plan.dropTexts().contains(number)) {
                        skipping = depth;
                    } else if (number == plan.replaced()) {
                        replace = true;
                    }
                }
            }
            if (skipping == 0 && replacing == 0) {
                for (String[] mapping : declared) {
                    super.startPrefixMapping(mapping[0], mapping[1]);
                }
                heldBack.add(0);
                super.startElement(uri, localName, name, attributes);
                if (replace) {
                    char[] text = plan.text().toCharArray();
                    super.characters(text, 0, text.length);
                    replacing = depth;
                }
            } else {
                heldBack.add(declared.size());
            }
            declared.clear();
        }

        @Override
        public void endElement(String uri, String localName, String name) throws SAXException {
            int depth = path.size();
            if (skipping == 0 && (replacing == 0 || replacing == depth)) {
                super.endElement(uri, localName, name);
            }
            int held = heldBack.remove(depth - 1);
            if (skipping == depth) {
                skipping = 0;
                swallow += held;
            } else if (skipping == 0 && replacing == 0) {
                swallow += held;
            }
            if (replacing == depth) {
                replacing = 0;
            }
            path.remove(depth - 1);
        }

        @Override
        public void characters(char[] text, int start, int length) throws SAXException {
            if (skipping == 0 && replacing == 0) {
                super.characters(text, start, length);
            }
        }

        @Override
        public void ignorableWhitespace(char[] text, int start, int length)
                throws SAXException {
            if (skipping == 0 && replacing == 0) {
                super.ignorableWhitespace(text, start, length);
            }
        }

        @Override
        public void processingInstruction(String target, String data) throws SAXException {
            if (skipping == 0 && replacing == 0) {
                super.processingInstruction(target, data);
            }
        }
    }
}

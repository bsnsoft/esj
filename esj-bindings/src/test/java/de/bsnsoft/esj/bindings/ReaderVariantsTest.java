package de.bsnsoft.esj.bindings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.imports.ImportResult;
import de.bsnsoft.esj.json.Canonicalizer;
import de.bsnsoft.esj.xr.XrImporter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Both readers over every XML document of {@code conformance/}, and over variants of two
 * instances of the corpus with one optional element removed at a time.
 *
 * <p>A variant is made for each element of the settlement, of the parties and of the
 * first line, and kept where the result is still valid against the XML schema of its
 * syntax — what a sender's software could write. On every document the two readers must
 * build the same values and the same semantic digest, except for the differences in
 * {@link #BY_DESIGN}. That table is the one in {@code conformance/readers.md}, section
 * "Differences that stay"; a difference it does not name fails the test, and an entry no
 * document reaches fails it too, so the table cannot outlive its cause.
 *
 * <p>Every value in the documents is the corpus's own or removed from it; nothing is added.
 */
class ReaderVariantsTest {

    /**
     * A difference that stays: where it arises, the semantic paths it touches, and why.
     *
     * @param id       the name it has in {@code conformance/readers.md}
     * @param document the documents it arises in, by their name
     * @param removed  what was removed from the document, as the end of its element path;
     *                 {@code null} where the difference is one of the unchanged document
     * @param paths    the semantic paths that differ
     */
    private record Stays(String id, Pattern document, Pattern removed, Pattern paths) {

        boolean explains(String name, String removedPath, SemanticPath path) {
            boolean where = removed == null || (removedPath != null
                    && removed.matcher(removedPath).find());
            return where && document.matcher(name).find()
                    && paths.matcher(path.toString()).matches();
        }
    }

    private static final Pattern ANY = Pattern.compile("");

    private static final List<Stays> BY_DESIGN = List.of(
            // UBL writes BT-18 as a document reference of type 130; the stylesheet reads it
            // as a supporting document as well. ReaderCorpusTest pins the corpus cases.
            new Stays("object-identifier-as-supporting-document",
                    Pattern.compile("_ubl\\.xml"), null,
                    Pattern.compile("/BG-24/\\d+/BT-12[2-5]")),
            // A tax category without its tax type: the binding selects the category code by
            // VAT, the stylesheet does not look. The streaming reader reports it.
            new Stays("tax-category-without-type", ANY, Pattern.compile(
                    "(ApplicableTradeTax|CategoryTradeTax)/TypeCode$|TaxCategory/TaxScheme(/ID)?$"),
                    Pattern.compile("(/BG-2[0-5]/\\d+)?(/BG-30)?/BT-(95|102|118|151)")),
            // A payment means without its type code: the stylesheet groups by the code and
            // leaves such a means out, the streaming reader keeps it. Both report it.
            new Stays("payment-means-without-code", ANY, Pattern.compile(
                    "SpecifiedTradeSettlementPaymentMeans/TypeCode$|PaymentMeans/PaymentMeansCode$"),
                    Pattern.compile("/BG-16/.*")),
            // A UBL tax registration without its tax scheme: the binding selects BT-32 by a
            // scheme that is not VAT, which a missing scheme meets for the streaming reader
            // and not for the stylesheet. Both report it.
            new Stays("tax-registration-without-scheme", ANY, Pattern.compile(
                    "PartyTaxScheme/TaxScheme(/ID)?$"),
                    Pattern.compile("/BG-(4|7|11)/BT-(31|32|48|63)")),
            // The stylesheet of the UBL credit note reads a sub line with the values of the
            // line above it and leaves out the sub lines below the first level; the binding
            // table reads each at its own element.
            new Stays("sub-credit-note-line", Pattern.compile("CREDITNOTE"), null,
                    Pattern.compile("/BG-25/\\d+/BG-DEX-01/.*")));

    private static final List<String> CII_PARTS = List.of(
            "ApplicableHeaderTradeSettlement", "SellerTradeParty", "BuyerTradeParty",
            "SellerTaxRepresentativeTradeParty", "ApplicableHeaderTradeDelivery",
            "IncludedSupplyChainTradeLineItem");

    private static final List<String> UBL_PARTS = List.of(
            "AccountingSupplierParty", "AccountingCustomerParty", "PayeeParty",
            "TaxRepresentativeParty", "Delivery", "PaymentMeans", "PaymentTerms",
            "AllowanceCharge", "TaxTotal", "LegalMonetaryTotal", "InvoiceLine");

    private static final List<String> BASES = List.of(
            "technical-cases/cius/01.02_comprehensive_test_uncefact.xml",
            "technical-cases/cius/01.02_comprehensive_test_ubl.xml");

    private static final String XSD =
            "/de/bsnsoft/esj/syntax/packs/xrechnung/3.0.2/2026-08-31/xsd/";

    private final StreamingReader streaming = new StreamingReader();

    private final XrImporter stylesheets = new XrImporter();

    private final Map<String, Integer> reached = new TreeMap<>();

    @Test
    void everyDocumentOfTheConformanceTreeReadsAlike() throws IOException {
        List<Path> documents;
        try (Stream<Path> walk = Files.walk(resource("/conformance"))) {
            documents = walk.filter(path -> path.toString().endsWith(".xml")).sorted().toList();
        }
        int compared = 0;
        for (Path document : documents) {
            if (compare(Files.readAllBytes(document), document.toString(), null)) {
                compared++;
            }
        }
        assertTrue(compared >= 100, "the tree holds the corpus: " + compared);
        for (Stays stays : BY_DESIGN) {
            if (stays.removed() == null) {
                assertTrue(reached.getOrDefault(stays.id(), 0) > 0,
                        stays.id() + " is reached by no document; take it out of the table");
            }
        }
    }

    @Test
    void everyVariantWithoutOneOptionalElementReadsAlike() {
        int variants = 0;
        for (String base : BASES) {
            Document original = parse(Corpus.instance(base));
            boolean cii = original.getDocumentElement().getLocalName()
                    .equals("CrossIndustryInvoice");
            Schema schema = schema(cii);
            List<Element> elements = new ArrayList<>();
            collect(original.getDocumentElement(), cii ? CII_PARTS : UBL_PARTS, false, elements);
            for (int at = 0; at < elements.size(); at++) {
                Document copy = (Document) original.cloneNode(true);
                List<Element> mirrored = new ArrayList<>();
                collect(copy.getDocumentElement(), cii ? CII_PARTS : UBL_PARTS, false, mirrored);
                Element gone = mirrored.get(at);
                String where = path(gone);
                gone.getParentNode().removeChild(gone);
                if (!valid(schema, copy)) {
                    continue;
                }
                compare(bytes(copy), base + " without " + where, where);
                variants++;
            }
        }
        assertTrue(variants > 300, "variants compared: " + variants);
        for (Stays stays : BY_DESIGN) {
            if (stays.removed() == null) {
                continue;
            }
            assertTrue(reached.getOrDefault(stays.id(), 0) > 0,
                    stays.id() + " is reached by no document; take it out of the table");
        }
    }

    /**
     * Reads one document both ways and fails on a difference the table does not explain.
     * Returns whether both readers read it; a document one of them refuses is compared by
     * the tests of that refusal.
     */
    private boolean compare(byte[] xml, String name, String removed) {
        ImportResult one;
        ImportResult two;
        try {
            one = streaming.read(xml);
        } catch (RuntimeException refused) {
            return false;
        }
        try {
            two = stylesheets.read(xml);
        } catch (RuntimeException refused) {
            fail(name + ": the XSLT path refuses what the streaming reader reads: " + refused);
            return false;
        }
        SemanticDocument streamed = one.document();
        SemanticDocument transformed = two.document();
        Map<SemanticPath, SemanticValue> a = streamed.values();
        Map<SemanticPath, SemanticValue> b = transformed.values();
        if (a.equals(b)) {
            assertEquals(Canonicalizer.semanticDigest(streamed),
                    Canonicalizer.semanticDigest(transformed), name);
            return true;
        }
        TreeSet<SemanticPath> paths = new TreeSet<>(a.keySet());
        paths.addAll(b.keySet());
        for (SemanticPath path : paths) {
            if (Objects.equals(a.get(path), b.get(path))) {
                continue;
            }
            Stays stays = BY_DESIGN.stream()
                    .filter(entry -> entry.explains(name, removed, path))
                    .findFirst()
                    .orElse(null);
            if (stays == null) {
                fail(name + ": " + path + " is " + a.get(path) + " for the streaming reader"
                        + " and " + b.get(path) + " for the XSLT path");
            }
            reached.merge(stays.id(), 1, Integer::sum);
        }
        return true;
    }

    private static void collect(Element element, List<String> parts, boolean inside,
                                List<Element> out) {
        boolean firstLine = true;
        for (Node child = element.getFirstChild(); child != null;
             child = child.getNextSibling()) {
            if (!(child instanceof Element next)) {
                continue;
            }
            boolean part = parts.contains(next.getLocalName());
            boolean line = next.getLocalName().equals("IncludedSupplyChainTradeLineItem")
                    || next.getLocalName().equals("InvoiceLine");
            if (line && !firstLine) {
                continue;
            }
            if (line) {
                firstLine = false;
            }
            if (inside || part) {
                out.add(next);
            }
            collect(next, parts, inside || part, out);
        }
    }

    private static String path(Element element) {
        StringBuilder path = new StringBuilder();
        for (Node node = element; node instanceof Element; node = node.getParentNode()) {
            path.insert(0, "/" + node.getLocalName());
        }
        return path.toString();
    }

    private static Document parse(byte[] xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] bytes(Document document) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            TransformerFactory.newInstance().newTransformer()
                    .transform(new DOMSource(document), new StreamResult(out));
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Schema schema(boolean cii) {
        String main = cii ? "cii-d16b/CrossIndustryInvoice_100pD16B.xsd"
                : "ubl-2.1/maindoc/UBL-Invoice-2.1.xsd";
        URL url = ReaderVariantsTest.class.getResource(XSD + main);
        try {
            return SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema(url);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean valid(Schema schema, Document document) {
        try {
            schema.newValidator().validate(new DOMSource(document));
            return true;
        } catch (Exception invalid) {
            return false;
        }
    }

    private static Path resource(String name) {
        try {
            return Path.of(Objects.requireNonNull(ReaderVariantsTest.class.getResource(name),
                    name).toURI());
        } catch (URISyntaxException e) {
            throw new UncheckedIOException(new IOException(e));
        }
    }
}

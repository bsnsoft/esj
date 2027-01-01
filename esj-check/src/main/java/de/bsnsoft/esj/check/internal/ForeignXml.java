package de.bsnsoft.esj.check.internal;

import java.util.List;
import java.util.Optional;

/**
 * The XML formats of invoices that this tool recognizes by their root element and does not
 * read: ZUGFeRD 1.0, which is older than EN 16931, and the national formats
 * {@code docs/formats.md} names. The root element and its namespace tell them apart; nothing
 * else of the document is read.
 */
final class ForeignXml {

    /** The name of ZUGFeRD 1.0, as a sentence writes it. */
    static final String ZUGFERD_1 = "ZUGFeRD 1.0";

    /**
     * A format: its name, the local name of its root element, and the beginning every
     * namespace of that root element has.
     */
    private record Format(String name, String localName, String namespace) {
        boolean is(InputDetector.Root root) {
            return root.localName().equals(localName)
                    && root.namespace().startsWith(namespace);
        }
    }

    private static final List<Format> FORMATS = List.of(
            new Format(ZUGFERD_1, "CrossIndustryDocument", "urn:ferd:CrossIndustryDocument:"),
            new Format("FatturaPA", "FatturaElettronica",
                    "http://ivaservizi.agenziaentrate.gov.it/docs/xsd/fatture/"),
            new Format("KSeF FA", "Faktura", "http://crd.gov.pl/wzor/"),
            new Format("Facturae", "Facturae", "http://www.facturae."));

    private ForeignXml() {
    }

    /**
     * Returns the name of the format of a root element, where it is one of these.
     *
     * @param root the root element
     * @return the name, such as {@code FatturaPA}
     */
    static Optional<String> format(InputDetector.Root root) {
        return FORMATS.stream().filter(format -> format.is(root)).map(Format::name)
                .findFirst();
    }

    /**
     * Returns the refusal of an input the detector did not recognize: an empty one, an
     * invoice of a format named here, or XML of another kind, each with a refusal of its
     * own; every other input as bytes of an unknown kind.
     *
     * @param input   the input
     * @param message the sentence of the refusal of an unknown kind
     * @return the refusal
     */
    static CheckException refusal(Input input, String message) {
        if (InputDetector.isBlank(input.bytes())) {
            return CheckException.refused(CheckException.Refusal.EMPTY,
                    input.name() + " holds nothing but blanks", null);
        }
        Optional<InputDetector.Root> root = InputDetector.root(input.bytes());
        if (root.isEmpty()) {
            return CheckException.refused(CheckException.Refusal.UNKNOWN_KIND, message, null);
        }
        Optional<String> format = format(root.orElseThrow());
        if (format.isEmpty()) {
            return CheckException.refused(CheckException.Refusal.OTHER_XML, message, null);
        }
        String said = input.name() + " is an invoice of " + format.orElseThrow()
                + ", which is no binding of EN 16931 and is not read by this project";
        return ZUGFERD_1.equals(format.orElseThrow())
                ? CheckException.refused(CheckException.Refusal.ZUGFERD_1, said, null)
                : CheckException.otherFormat(format.orElseThrow(), said);
    }
}

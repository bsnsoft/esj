package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.util.Optional;
import net.sf.saxon.s9api.XdmNode;
import net.sf.saxon.s9api.XdmNodeKind;

/**
 * Reads the profile a document names, which is BT-24, the Specification identifier.
 *
 * <p>The profile decides which rule sets apply, so it is read from the document rather
 * than asked of the caller: a document that says it follows a core invoice usage
 * specification is checked against that specification's rules whether or not anybody
 * remembered to say so on a command line.
 *
 * <p>The element is found by walking the tree by local name rather than by an XPath
 * expression, because that is two steps in UBL and three in CII and because it needs no
 * namespace context, no compilation and no second copy of the syntax binding. The rest
 * of the binding is nobody's business here: this is the one term that decides which
 * artefacts run.
 */
final class Profiles {

    /** What an identifier of EN 16931 begins with, whatever its edition. */
    private static final String STANDARD = "urn:cen.eu:en16931:";

    /** The same with the edition the documents of this module are read as. */
    private static final String EDITION = STANDARD + "2017";

    private Profiles() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the customization identifier of a document.
     *
     * @param root   the root element of the document
     * @param syntax the syntax of the document
     * @return the identifier, trimmed, or the empty string where the document carries none
     */
    static String customizationId(XdmNode root, InvoiceSyntax syntax) {
        Optional<XdmNode> element = switch (syntax) {
            case UBL_INVOICE, UBL_CREDIT_NOTE -> child(root, "CustomizationID");
            case CII -> child(root, "ExchangedDocumentContext")
                    .flatMap(context -> child(context,
                            "GuidelineSpecifiedDocumentContextParameter"))
                    .flatMap(parameter -> child(parameter, "ID"));
        };
        return element.map(node -> node.getStringValue().strip()).orElse("");
    }

    /**
     * Tells whether a customization identifier names an extension of EN 16931.
     *
     * <p>EN 16931-1, clause 4.3 writes a specification that adds to the core model as a
     * {@code #conformant#} segment of the identifier, and one that only restricts it as a
     * {@code #compliant#} segment. The difference decides what a finding against the core
     * model means: a restriction may not allow what the core model forbids, so such a
     * finding is a defect of the invoice, while an extension may, so the same finding says
     * nothing about whether the invoice is right under the specification it names. An
     * identifier that carries both segments names an extension.
     *
     * @param customizationId the identifier the document names in BT-24
     * @return whether it names EN 16931 and an extension of it
     */
    static boolean namesExtension(String customizationId) {
        return customizationId.startsWith(STANDARD)
                && customizationId.contains("#conformant#");
    }

    /**
     * Tells whether a customization identifier names another edition of EN 16931 than that of
     * 2017, alone or with a specification after it.
     *
     * <p>The editions differ in their terms, their rules and the releases of the syntaxes
     * they bind. What the schema and the rules of one edition find in an invoice of another
     * says nothing about that invoice.
     *
     * @param customizationId the identifier the document names in BT-24
     * @return whether it names EN 16931 in another edition
     */
    static boolean namesAnotherEdition(String customizationId) {
        return customizationId.startsWith(STANDARD) && !customizationId.startsWith(EDITION);
    }

    private static Optional<XdmNode> child(XdmNode parent, String localName) {
        for (XdmNode child : parent.children()) {
            if (child.getNodeKind() == XdmNodeKind.ELEMENT
                    && localName.equals(child.getNodeName().getLocalName())) {
                return Optional.of(child);
            }
        }
        return Optional.empty();
    }
}

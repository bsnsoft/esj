package de.bsnsoft.esj.xr;

import de.bsnsoft.esj.internal.PartyIdentifiers;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.sf.saxon.s9api.QName;
import net.sf.saxon.s9api.XdmNode;
import net.sf.saxon.s9api.XdmNodeKind;

/**
 * The identifiers of the parties of a cross industry invoice, taken from the source document
 * rather than from the XR representation.
 *
 * <p>The stylesheet takes BT-29, BT-46, BT-60 and BT-71 from {@code ram:ID} only where no
 * {@code ram:GlobalID} with a scheme follows it, and from {@code ram:GlobalID} only where
 * that carries a scheme. So an identifier the document writes in {@code ram:ID} beside a
 * global one was lost, and so was a global identifier without a scheme. The binding gives
 * the term to both elements, and the streaming reader reads both. The XSLT path therefore
 * passes over these terms in the representation and places the elements of the source in
 * the order of the document, with the scheme {@link PartyIdentifiers} decides.
 */
final class XrPartyIdentifiers {

    private static final QName SCHEME_ID = new QName("schemeID");

    private static final List<String> TRANSACTION = List.of("SupplyChainTradeTransaction");

    private static final List<Party> PARTIES = List.of(
            new Party("BT-29", List.of("ApplicableHeaderTradeAgreement", "SellerTradeParty")),
            new Party("BT-46", List.of("ApplicableHeaderTradeAgreement", "BuyerTradeParty")),
            new Party("BT-60", List.of("ApplicableHeaderTradeSettlement", "PayeeTradeParty")),
            new Party("BT-71", List.of("ApplicableHeaderTradeDelivery", "ShipToTradeParty")));

    private record Party(String term, List<String> steps) {
    }

    private XrPartyIdentifiers() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the terms whose elements in the representation the mapper passes over.
     *
     * @param syntax the syntax of the document
     * @return the party identifiers for a cross industry invoice, else nothing
     */
    static Set<String> fromSource(InvoiceSyntax syntax) {
        return syntax == InvoiceSyntax.CII ? PartyIdentifiers.TERMS : Set.of();
    }

    /**
     * Returns the identifier elements of the parties, in the order of the document.
     *
     * @param root   the root element of the source document
     * @param syntax the syntax of the document
     * @return the elements to place; empty for a document of another syntax
     */
    static List<XrMapper.Outside> outside(XdmNode root, InvoiceSyntax syntax) {
        if (syntax != InvoiceSyntax.CII) {
            return List.of();
        }
        List<XrMapper.Outside> outside = new ArrayList<>();
        List<XdmNode> transaction = XrCoverage.along(List.of(root), TRANSACTION);
        for (Party party : PARTIES) {
            for (XdmNode element : XrCoverage.along(transaction, party.steps())) {
                for (XdmNode child : element.children()) {
                    if (child.getNodeKind() != XdmNodeKind.ELEMENT) {
                        continue;
                    }
                    String name = child.getNodeName().getLocalName();
                    String scheme = child.getAttributeValue(SCHEME_ID);
                    if (name.equals("ID")) {
                        outside.add(new XrMapper.Outside(party.term(), child, true,
                                PartyIdentifiers.kept(scheme), PartyIdentifiers.dropped(scheme)));
                    } else if (name.equals("GlobalID")) {
                        outside.add(new XrMapper.Outside(party.term(), child, true, scheme,
                                null));
                    }
                }
            }
        }
        return outside;
    }
}

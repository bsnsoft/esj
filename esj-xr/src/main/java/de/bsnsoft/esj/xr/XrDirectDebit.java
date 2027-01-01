package de.bsnsoft.esj.xr;

import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.util.ArrayList;
import java.util.List;
import net.sf.saxon.s9api.QName;
import net.sf.saxon.s9api.XdmNode;

/**
 * The terms of the payment instructions (BG-16) that a document writes outside the element
 * the stylesheet builds the group for, and that the stylesheet therefore does not carry.
 *
 * <p>A cross industry invoice writes the remittance information (BT-83) and the bank
 * assigned creditor identifier (BT-90) into the settlement and the mandate reference (BT-89)
 * into the payment terms, beside the payment means and not inside them. The stylesheet
 * builds the payment instructions once for each type code of the payment means and reads
 * those three terms only from inside that group, so an invoice that states them and no
 * payment means with a type code lost them on this path without a word. The other terms of
 * BG-16 to BG-19 stand inside the payment means in CII. A UBL document writes every term of
 * BG-16 to BG-19 inside {@code cac:PaymentMeans} except BT-90, which is a party
 * identification with the scheme {@code SEPA}; the stylesheet builds the direct debit only
 * for a payment mandate, so a creditor identifier without a mandate was lost the same way.
 * The streaming reader, which follows the binding tables, read all of them. This class hands
 * the elements to the mapper instead, which places them where the binding puts them.
 *
 * <p>Where the document states what the stylesheet builds the group for, the stylesheet
 * carries the terms itself, and nothing is handed over.
 */
final class XrDirectDebit {

    private static final List<String> SETTLEMENT =
            List.of("SupplyChainTradeTransaction", "ApplicableHeaderTradeSettlement");

    /**
     * The two places of a UBL creditor identifier, in the order of the document, which is the
     * order the streaming reader meets them in.
     */
    private static final List<List<String>> UBL_CREDITOR = List.of(
            List.of("AccountingSupplierParty", "Party", "PartyIdentification", "ID"),
            List.of("PayeeParty", "PartyIdentification", "ID"));

    private static final QName SCHEME_ID = new QName("schemeID");

    private static final String SEPA = "SEPA";

    private static final String REMITTANCE = "BT-83";

    private static final String MANDATE = "BT-89";

    private static final String CREDITOR = "BT-90";

    private XrDirectDebit() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the elements of BT-83, BT-89 and BT-90 the stylesheet leaves behind in a
     * document.
     *
     * @param root   the root element of the source document
     * @param syntax the syntax the document was read as
     * @return the elements to place, in the order of the document;
     *         empty unless the document states the terms and not what the stylesheet
     *         builds the direct debit for
     */
    static List<XrMapper.Outside> outside(XdmNode root, InvoiceSyntax syntax) {
        return syntax == InvoiceSyntax.CII ? cii(root) : ubl(root);
    }

    private static List<XrMapper.Outside> cii(XdmNode root) {
        List<XdmNode> settlement = XrCoverage.along(List.of(root), SETTLEMENT);
        if (settlement.isEmpty() || hasTypedPaymentMeans(settlement)) {
            return List.of();
        }
        List<XrMapper.Outside> outside = new ArrayList<>();
        for (XdmNode creditor : XrCoverage.along(settlement, List.of("CreditorReferenceID"))) {
            outside.add(new XrMapper.Outside(CREDITOR, creditor));
        }
        for (XdmNode reference : XrCoverage.along(settlement, List.of("PaymentReference"))) {
            outside.add(new XrMapper.Outside(REMITTANCE, reference));
        }
        for (XdmNode mandate : XrCoverage.along(settlement,
                List.of("SpecifiedTradePaymentTerms", "DirectDebitMandateID"))) {
            outside.add(new XrMapper.Outside(MANDATE, mandate));
        }
        return outside;
    }

    /**
     * Tells whether the stylesheet builds the payment instructions at all: it groups the
     * payment means by their type code, and a payment means without one is in no group.
     */
    private static boolean hasTypedPaymentMeans(List<XdmNode> settlement) {
        for (XdmNode code : XrCoverage.along(settlement,
                List.of("SpecifiedTradeSettlementPaymentMeans", "TypeCode"))) {
            if (!code.getStringValue().strip().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static List<XrMapper.Outside> ubl(XdmNode root) {
        if (!XrCoverage.along(List.of(root), List.of("PaymentMeans", "PaymentMandate"))
                .isEmpty()) {
            return List.of();
        }
        List<XrMapper.Outside> outside = new ArrayList<>();
        for (List<String> party : UBL_CREDITOR) {
            for (XdmNode id : XrCoverage.along(List.of(root), party)) {
                String scheme = id.getAttributeValue(SCHEME_ID);
                if (SEPA.equals(scheme)) {
                    outside.add(new XrMapper.Outside(CREDITOR, id));
                }
            }
        }
        return outside;
    }
}

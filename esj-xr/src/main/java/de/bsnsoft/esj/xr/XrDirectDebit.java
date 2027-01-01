package de.bsnsoft.esj.xr;

import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.util.ArrayList;
import java.util.List;
import net.sf.saxon.s9api.QName;
import net.sf.saxon.s9api.XdmNode;

/**
 * The parts of the direct debit (BG-19) the stylesheet does not carry, because it builds the
 * group only where the document states something it does not belong to.
 *
 * <p>A cross industry invoice writes the mandate reference (BT-89) into the payment terms
 * and the bank assigned creditor identifier (BT-90) into the settlement, beside the payment
 * means and not inside them. The stylesheet builds the direct debit only inside the payment
 * instructions (BG-16), which it builds for each payment means it finds, so an invoice with
 * a mandate and no payment means lost both terms on this path without a word. A UBL
 * document writes BT-90 as a party identification with the scheme {@code SEPA}, and the
 * stylesheet builds the direct debit only for a payment mandate, so a creditor identifier
 * without a mandate was lost the same way. The streaming reader, which follows the binding
 * tables, read both. This class hands the elements to the mapper instead, which places them
 * where the binding puts them.
 *
 * <p>Where the document states what the stylesheet builds the group for, the stylesheet
 * carries the terms itself, and nothing is handed over. A payment means without a type code
 * is selected by nothing and {@link XrCoverage} reports the payment instructions below it as
 * lost, including the direct debit; that stays as it is.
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

    private static final String MANDATE = "BT-89";

    private static final String CREDITOR = "BT-90";

    private XrDirectDebit() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the elements of BT-89 and BT-90 the stylesheet leaves behind in a document.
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
        if (settlement.isEmpty()
                || !XrCoverage.along(settlement, List.of("SpecifiedTradeSettlementPaymentMeans"))
                        .isEmpty()) {
            return List.of();
        }
        List<XrMapper.Outside> outside = new ArrayList<>();
        for (XdmNode mandate : XrCoverage.along(settlement,
                List.of("SpecifiedTradePaymentTerms", "DirectDebitMandateID"))) {
            outside.add(new XrMapper.Outside(MANDATE, mandate));
        }
        for (XdmNode creditor : XrCoverage.along(settlement, List.of("CreditorReferenceID"))) {
            outside.add(new XrMapper.Outside(CREDITOR, creditor));
        }
        return outside;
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

package de.bsnsoft.esj.xr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.sf.saxon.s9api.XdmNode;
import org.junit.jupiter.api.Test;

/**
 * Taking the headings and remarks of the profile EXTENDED out of the source tree: what is
 * left is the document the sender wrote, element for element, without them.
 */
class XrLinesTest {

    private static final String RAM = "urn:un:unece:uncefact:data:standard:"
            + "ReusableAggregateBusinessInformationEntity:100";

    private static final String DOCUMENT = """
            <rsm:CrossIndustryInvoice
                xmlns:rsm="urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100"
                xmlns:ram="%s"><!-- head -->
              <rsm:ExchangedDocumentContext>
                <ram:GuidelineSpecifiedDocumentContextParameter>
                  <ram:ID>PROFILE</ram:ID>
                </ram:GuidelineSpecifiedDocumentContextParameter>
              </rsm:ExchangedDocumentContext>
              <rsm:SupplyChainTradeTransaction>%s</rsm:SupplyChainTradeTransaction>
            </rsm:CrossIndustryInvoice>
            """;

    private static final String EXTENDED =
            "urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended";

    @Test
    void takesOutTheLinesAndNothingBesideThem() {
        XrLines.Counted counted = counted(document(EXTENDED,
                line("1", "GROUP"), line("2", "DETAIL"),
                "<x:IncludedSupplyChainTradeLineItem xmlns:x=\"" + RAM + "\" xmlns:ram=\"urn:x\">"
                        + "<x:AssociatedDocumentLineDocument><x:LineID>3</x:LineID>"
                        + "<x:LineStatusReasonCode>INFORMATION</x:LineStatusReasonCode>"
                        + "</x:AssociatedDocumentLineDocument>text<?pi?>"
                        + "</x:IncludedSupplyChainTradeLineItem>",
                line("4", null), "<ram:ApplicableHeaderTradeAgreement/>"));

        assertEquals(2, counted.notes().size(), counted.notes().toString());
        assertEquals(XrTransformer.parse(document(EXTENDED, line("2", "DETAIL"),
                        line("4", null), "<ram:ApplicableHeaderTradeAgreement/>")
                                .getBytes(StandardCharsets.UTF_8)).toString(),
                counted.document().toString());
    }

    @Test
    void handsOnTheTreeItWasGivenWhereEveryLineIsAnInvoiceLine() {
        String xml = document(EXTENDED, line("1", "DETAIL"), line("2", null));
        XdmNode parsed = XrTransformer.parse(xml.getBytes(StandardCharsets.UTF_8));

        assertSame(parsed, XrLines.counted(xml.getBytes(StandardCharsets.UTF_8), parsed,
                InvoiceSyntax.CII, terms(parsed)).document(), "a document without such a line is parsed once");
    }

    @Test
    void asksForTheProfileFirst() {
        for (String profile : List.of("", "urn:cen.eu:en16931:2017",
                "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0")) {
            XrLines.Counted counted = counted(document(profile, line("1", "GROUP")));

            assertEquals(List.of(), counted.notes());
            assertTrue(counted.document().toString().contains("GROUP"));
        }
        assertFalse(counted(document(" " + EXTENDED + "\n", line("1", "GROUP")))
                .document().toString().contains("GROUP"), "blanks around it are not part of it");
        assertFalse(counted(document("urn:cen.eu:en16931:2017#conformant#urn:zugferd.de:2p0:extended",
                line("1", "GROUP"))).document().toString().contains("GROUP"),
                "ZUGFeRD 2.0 named the same profile so");
    }

    private static XrLines.Counted counted(String xml) {
        byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        XdmNode parsed = XrTransformer.parse(bytes);
        return XrLines.counted(bytes, parsed, InvoiceSyntax.CII, terms(parsed));
    }

    private static XrPaymentTerms.Plan terms(XdmNode parsed) {
        return XrPaymentTerms.plan(XrTransformer.rootElement(parsed), InvoiceSyntax.CII);
    }

    private static String document(String profile, String... content) {
        return DOCUMENT.formatted(RAM, String.join("", content)).replace("PROFILE", profile);
    }

    private static String line(String id, String status) {
        return "<ram:IncludedSupplyChainTradeLineItem><ram:AssociatedDocumentLineDocument>"
                + "<ram:LineID>" + id + "</ram:LineID>"
                + (status == null ? "" : "<ram:LineStatusReasonCode>" + status
                        + "</ram:LineStatusReasonCode>")
                + "</ram:AssociatedDocumentLineDocument></ram:IncludedSupplyChainTradeLineItem>";
    }
}

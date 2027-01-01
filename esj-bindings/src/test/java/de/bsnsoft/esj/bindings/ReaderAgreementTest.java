package de.bsnsoft.esj.bindings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.imports.ImportNote;
import de.bsnsoft.esj.imports.ImportResult;
import de.bsnsoft.esj.json.Canonicalizer;
import de.bsnsoft.esj.xr.XrImporter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Terms on which the two readers once built different documents from the same invoice,
 * and now build the same one: the value added tax point date code (BT-8), the direct debit
 * (BG-19) and the remittance information (BT-83) of an invoice without payment means, the
 * scheme of an object identifier (BT-18, BT-128), the identifiers of the parties, the
 * schemes that tell a tax registration, and a repeated payment means.
 *
 * <p>The documents are instances of the corpus with one thing changed; every value added
 * to them is made up.
 */
class ReaderAgreementTest {

    private static final SemanticPath TAX_POINT_DATE_CODE = SemanticPath.of("/BT-8");

    private static final SemanticPath MANDATE = SemanticPath.of("/BG-16/BG-19/BT-89");

    private static final SemanticPath CREDITOR = SemanticPath.of("/BG-16/BG-19/BT-90");

    private static final String DIRECT_DEBIT_INSTANCE =
            "business-cases/standard/03.01a-INVOICE_uncefact.xml";

    private static final String PARTY_INSTANCE =
            "business-cases/standard/01.01a-INVOICE_uncefact.xml";

    private static final String UBL_INSTANCE = "business-cases/standard/01.01a-INVOICE_ubl.xml";

    private static final String TAX_POINT_INSTANCE =
            "technical-cases/cius/01.02_comprehensive_test_uncefact.xml";

    private static byte[] taxPoint(String code) {
        return Documents.ciiSettlement("<ram:ApplicableTradeTax>"
                + "<ram:DueDateTypeCode>" + code + "</ram:DueDateTypeCode>"
                + "</ram:ApplicableTradeTax>");
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"5, 3", "29, 35", "72, 432", "3, 3", "99, 99"})
    void bothReadersGiveTheTaxPointDateCodeOfTheStandard(String stated, String expected) {
        byte[] xml = taxPoint(stated);
        SemanticDocument streamed = new StreamingReader().read(xml).document();
        SemanticDocument transformed = new XrImporter().read(xml).document();
        assertEquals(expected, streamed.value(TAX_POINT_DATE_CODE).orElseThrow()
                .canonicalContent());
        assertEquals(streamed.values(), transformed.values());
        assertEquals(Canonicalizer.semanticDigest(streamed),
                Canonicalizer.semanticDigest(transformed));
    }

    @Test
    void theCorpusInstanceWithATaxPointDateCodeReadsAlike() {
        byte[] xml = Corpus.instance(TAX_POINT_INSTANCE);
        SemanticDocument streamed = new StreamingReader().read(xml).document();
        SemanticDocument transformed = new XrImporter().read(xml).document();
        assertEquals("3", streamed.value(TAX_POINT_DATE_CODE).orElseThrow().canonicalContent());
        assertEquals(streamed.value(TAX_POINT_DATE_CODE), transformed.value(TAX_POINT_DATE_CODE));
    }

    @Test
    void aUblDocumentStatesTheCodeOfTheStandardAndIsNotTranslated() {
        byte[] ubl = Documents.ubl("<cac:InvoicePeriod><cbc:DescriptionCode>5"
                + "</cbc:DescriptionCode></cac:InvoicePeriod>");
        SemanticDocument streamed = new StreamingReader().read(ubl).document();
        SemanticDocument transformed = new XrImporter().read(ubl).document();
        assertEquals("5", streamed.value(TAX_POINT_DATE_CODE).orElseThrow().canonicalContent());
        assertEquals(streamed.values(), transformed.values());
    }

    @Test
    void theDirectDebitOfAnInvoiceWithoutPaymentMeansReachesBothDocuments() {
        String text = new String(Corpus.instance(DIRECT_DEBIT_INSTANCE), StandardCharsets.UTF_8);
        String without = text.replaceAll(
                "(?s)<ram:SpecifiedTradeSettlementPaymentMeans>.*?"
                        + "</ram:SpecifiedTradeSettlementPaymentMeans>\\s*", "");
        assertTrue(!without.equals(text), "the payment means were removed");
        byte[] xml = without.getBytes(StandardCharsets.UTF_8);
        SemanticDocument streamed = new StreamingReader().read(xml).document();
        SemanticDocument transformed = new XrImporter().read(xml).document();
        assertTrue(transformed.value(MANDATE).isPresent());
        assertTrue(transformed.value(CREDITOR).isPresent());
        assertEquals(streamed.values(), transformed.values());
    }

    @Test
    void aMandateRepeatedInEveryPaymentTermIsOneValueOnBothPaths() {
        byte[] xml = Documents.ciiSettlement(""
                + "<ram:CreditorReferenceID>DE98ZZZ09999999999</ram:CreditorReferenceID>"
                + "<ram:SpecifiedTradePaymentTerms><ram:Description>a</ram:Description>"
                + "<ram:DirectDebitMandateID>MANDAT-0815</ram:DirectDebitMandateID>"
                + "</ram:SpecifiedTradePaymentTerms>"
                + "<ram:SpecifiedTradePaymentTerms><ram:Description>b</ram:Description>"
                + "<ram:DirectDebitMandateID>MANDAT-0815</ram:DirectDebitMandateID>"
                + "</ram:SpecifiedTradePaymentTerms>");
        ImportResult streamed = new StreamingReader().read(xml);
        ImportResult transformed = new XrImporter().read(xml);
        assertEquals("MANDAT-0815",
                transformed.document().value(MANDATE).orElseThrow().canonicalContent());
        assertEquals(streamed.document().values(), transformed.document().values());
        assertEquals(kindsAt(streamed, MANDATE), kindsAt(transformed, MANDATE));
    }

    @Test
    void twoDifferentMandatesKeepTheFirstAndSaySoOnBothPaths() {
        byte[] xml = Documents.ciiSettlement(""
                + "<ram:SpecifiedTradePaymentTerms>"
                + "<ram:DirectDebitMandateID>MANDAT-1</ram:DirectDebitMandateID>"
                + "</ram:SpecifiedTradePaymentTerms>"
                + "<ram:SpecifiedTradePaymentTerms>"
                + "<ram:DirectDebitMandateID>MANDAT-2</ram:DirectDebitMandateID>"
                + "</ram:SpecifiedTradePaymentTerms>");
        ImportResult streamed = new StreamingReader().read(xml);
        ImportResult transformed = new XrImporter().read(xml);
        assertEquals(streamed.document().values(), transformed.document().values());
        assertEquals(kindsAt(streamed, MANDATE), kindsAt(transformed, MANDATE));
        assertTrue(kindsAt(transformed, MANDATE).contains(ImportNote.Kind.DUPLICATE_PATH));
    }

    @Test
    void aSecondSpellingWithAnotherValueIsReportedAndOneWithTheSameIsNot() {
        SemanticPath buyer = SemanticPath.of("/BG-7/BT-46");
        byte[] differing = buyer("<ram:ID>K-1</ram:ID>"
                + "<ram:GlobalID schemeID=\"0088\">4000001000005</ram:GlobalID>");
        ImportResult streamed = new StreamingReader().read(differing);
        ImportResult transformed = new XrImporter().read(differing);
        SemanticValue kept = streamed.document().value(buyer).orElseThrow();
        assertEquals("4000001000005", kept.canonicalContent(), "the one with a scheme");
        assertEquals("0088", kept.scheme());
        assertEquals(streamed.document().values(), transformed.document().values());
        assertEquals(List.of(ImportNote.Kind.DUPLICATE_PATH), kindsAt(streamed, buyer));
        assertEquals(kindsAt(streamed, buyer), kindsAt(transformed, buyer));

        byte[] same = buyer("<ram:ID>4000001000005</ram:ID>"
                + "<ram:GlobalID schemeID=\"0088\">4000001000005</ram:GlobalID>");
        streamed = new StreamingReader().read(same);
        transformed = new XrImporter().read(same);
        assertEquals("0088", streamed.document().value(buyer).orElseThrow().scheme());
        assertEquals(streamed.document().values(), transformed.document().values());
        assertEquals(List.of(), kindsAt(streamed, buyer));
        assertEquals(List.of(), kindsAt(transformed, buyer));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "0088, 0088, ''",
        "0204, 0204, ''",
        "ZZ, , COMPONENT_DROPPED",
        "SEPA, , COMPONENT_DROPPED",
    })
    void aSchemeAtTheIdOfAPartyIsKeptWhereItIsAnIcdCode(String scheme, String kept,
                                                        String note) {
        SemanticPath seller = SemanticPath.of("/BG-4/BT-29/0");
        byte[] xml = seller("<ram:ID schemeID=\"" + scheme + "\">L-42</ram:ID>");
        ImportResult streamed = new StreamingReader().read(xml);
        ImportResult transformed = new XrImporter().read(xml);
        SemanticValue value = streamed.document().value(seller).orElseThrow();
        assertEquals("L-42", value.canonicalContent());
        assertEquals(kept, value.scheme());
        assertEquals(streamed.document().values(), transformed.document().values());
        List<ImportNote.Kind> expected = note.isEmpty() ? List.of()
                : List.of(ImportNote.Kind.valueOf(note));
        assertEquals(expected, kindsAt(streamed, seller));
        assertEquals(expected, kindsAt(transformed, seller));
    }

    @Test
    void theSellerKeepsBothItsIdAndItsGlobalIdInTheirOrder() {
        byte[] xml = seller("<ram:ID>L-42</ram:ID>"
                + "<ram:GlobalID schemeID=\"0088\">4000001000005</ram:GlobalID>"
                + "<ram:GlobalID>G-7</ram:GlobalID>");
        SemanticDocument streamed = new StreamingReader().read(xml).document();
        SemanticDocument transformed = new XrImporter().read(xml).document();
        assertEquals("L-42", streamed.value(SemanticPath.of("/BG-4/BT-29/0")).orElseThrow()
                .canonicalContent());
        assertEquals("0088", streamed.value(SemanticPath.of("/BG-4/BT-29/1")).orElseThrow()
                .scheme());
        assertEquals("G-7", streamed.value(SemanticPath.of("/BG-4/BT-29/2")).orElseThrow()
                .canonicalContent(), "a global identifier without a scheme is read too");
        assertEquals(streamed.values(), transformed.values());
    }

    @Test
    void theRemittanceInformationOfAnInvoiceWithoutPaymentMeansReachesBothDocuments() {
        SemanticPath remittance = SemanticPath.of("/BG-16/BT-83");
        String text = new String(Corpus.instance(PARTY_INSTANCE), StandardCharsets.UTF_8);
        String without = text.replaceAll(
                "(?s)<ram:SpecifiedTradeSettlementPaymentMeans>.*?"
                        + "</ram:SpecifiedTradeSettlementPaymentMeans>\\s*", "")
                .replace("<ram:InvoiceCurrencyCode>", "<ram:PaymentReference>RF18 5390 0754 7034"
                        + "</ram:PaymentReference><ram:InvoiceCurrencyCode>");
        byte[] xml = without.getBytes(StandardCharsets.UTF_8);
        SemanticDocument streamed = new StreamingReader().read(xml).document();
        SemanticDocument transformed = new XrImporter().read(xml).document();
        assertEquals("RF18 5390 0754 7034",
                transformed.value(remittance).orElseThrow().canonicalContent());
        assertEquals(streamed.values(), transformed.values());
    }

    @Test
    void aPaymentMeansWithoutACodeLeavesTheSettlementTermsToBothDocuments() {
        String text = new String(Corpus.instance(PARTY_INSTANCE), StandardCharsets.UTF_8);
        String without = text.replaceFirst("<ram:TypeCode>58</ram:TypeCode>", "")
                .replace("<ram:InvoiceCurrencyCode>", "<ram:PaymentReference>R-1"
                        + "</ram:PaymentReference><ram:InvoiceCurrencyCode>");
        byte[] xml = without.getBytes(StandardCharsets.UTF_8);
        SemanticDocument transformed = new XrImporter().read(xml).document();
        assertEquals("R-1", transformed.value(SemanticPath.of("/BG-16/BT-83")).orElseThrow()
                .canonicalContent(), "the stylesheet builds no payment instructions here");
    }

    @Test
    void theSchemeOfALineObjectIdentifierReachesBothDocuments() {
        byte[] xml = Corpus.instance(TAX_POINT_INSTANCE);
        SemanticDocument streamed = new StreamingReader().read(xml).document();
        SemanticDocument transformed = new XrImporter().read(xml).document();
        SemanticValue object = transformed.values().entrySet().stream()
                .filter(entry -> entry.getKey().toString().endsWith("/BT-128"))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow();
        assertEquals("ABZ", object.scheme());
        assertEquals(streamed.values(), transformed.values());
    }

    @Test
    void theInvoicedObjectIdentifierKeepsItsSchemeOnBothPaths() {
        String text = new String(Corpus.instance(PARTY_INSTANCE), StandardCharsets.UTF_8);
        byte[] xml = text.replace("<ram:SellerTradeParty>",
                "<ram:AdditionalReferencedDocument><ram:IssuerAssignedID>OBJ-7"
                        + "</ram:IssuerAssignedID><ram:TypeCode>130</ram:TypeCode>"
                        + "<ram:ReferenceTypeCode>AWR</ram:ReferenceTypeCode>"
                        + "</ram:AdditionalReferencedDocument><ram:SellerTradeParty>")
                .getBytes(StandardCharsets.UTF_8);
        SemanticDocument streamed = new StreamingReader().read(xml).document();
        SemanticDocument transformed = new XrImporter().read(xml).document();
        assertEquals("AWR", transformed.value(SemanticPath.of("/BT-18")).orElseThrow().scheme());
        assertEquals(streamed.values(), transformed.values());
    }

    @Test
    void theSchemeThatTellsATaxRegistrationIsDroppedWithoutANoteOnBothPaths() {
        for (String instance : List.of(PARTY_INSTANCE, UBL_INSTANCE)) {
            ImportResult streamed = new StreamingReader().read(Corpus.instance(instance));
            ImportResult transformed = new XrImporter().read(Corpus.instance(instance));
            assertEquals(List.of(), streamed.report().notes(), instance);
            assertEquals(List.of(), transformed.report().notes(), instance);
        }
    }

    @Test
    void anotherSchemeAtATaxRegistrationIsReportedOnBothPaths() {
        SemanticPath vat = SemanticPath.of("/BG-4/BT-31");
        String text = new String(Corpus.instance(UBL_INSTANCE), StandardCharsets.UTF_8);
        byte[] xml = text.replace("<cbc:CompanyID>DE 123456789</cbc:CompanyID>",
                "<cbc:CompanyID schemeID=\"ZZ\">DE 123456789</cbc:CompanyID>")
                .getBytes(StandardCharsets.UTF_8);
        ImportResult streamed = new StreamingReader().read(xml);
        ImportResult transformed = new XrImporter().read(xml);
        assertEquals(List.of(ImportNote.Kind.COMPONENT_DROPPED), kindsAt(streamed, vat));
        assertEquals(kindsAt(streamed, vat), kindsAt(transformed, vat));
        assertEquals(streamed.document().values(), transformed.document().values());
    }

    @Test
    void aRepeatedPaymentMeansIsOneValueAndADifferentOneIsReportedOnBothPaths() {
        SemanticPath code = SemanticPath.of("/BG-16/BT-81");
        String text = new String(Corpus.instance(PARTY_INSTANCE), StandardCharsets.UTF_8);
        String means = text.substring(
                text.indexOf("<ram:SpecifiedTradeSettlementPaymentMeans>"),
                text.indexOf("</ram:SpecifiedTradeSettlementPaymentMeans>")
                        + "</ram:SpecifiedTradeSettlementPaymentMeans>".length());
        for (String second : List.of(means, means.replace(">58<", ">30<"))) {
            byte[] xml = text.replace(means, means + second).getBytes(StandardCharsets.UTF_8);
            ImportResult streamed = new StreamingReader().read(xml);
            ImportResult transformed = new XrImporter().read(xml);
            assertEquals("58", streamed.document().value(code).orElseThrow().canonicalContent());
            assertEquals(streamed.document().values(), transformed.document().values());
            assertEquals(kindsAt(streamed, code), kindsAt(transformed, code));
            assertEquals(second.equals(means) ? List.of()
                            : List.of(ImportNote.Kind.DUPLICATE_PATH), kindsAt(streamed, code));
        }
    }

    private static byte[] seller(String identifiers) {
        String text = new String(Corpus.instance(PARTY_INSTANCE), StandardCharsets.UTF_8);
        return text.replace("<ram:SellerTradeParty>", "<ram:SellerTradeParty>" + identifiers)
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] buyer(String identifiers) {
        String text = new String(Corpus.instance(PARTY_INSTANCE), StandardCharsets.UTF_8);
        return text.replace("<ram:ID>[Buyer identifier]</ram:ID>", identifiers)
                .getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void aUblCreditorIdentifierWithoutAMandateReachesBothDocuments() {
        byte[] xml = Documents.ubl("<cac:AccountingSupplierParty><cac:Party>"
                + "<cac:PartyIdentification><cbc:ID schemeID=\"SEPA\">DE98ZZZ09999999999</cbc:ID>"
                + "</cac:PartyIdentification></cac:Party></cac:AccountingSupplierParty>");
        SemanticDocument streamed = new StreamingReader().read(xml).document();
        SemanticDocument transformed = new XrImporter().read(xml).document();
        assertEquals("DE98ZZZ09999999999",
                transformed.value(CREDITOR).orElseThrow().canonicalContent());
        assertEquals(streamed.values(), transformed.values());
    }

    private static List<ImportNote.Kind> kindsAt(ImportResult result, SemanticPath path) {
        return result.report().notes().stream()
                .filter(note -> note.location().equals(path.toString()))
                .map(ImportNote::kind)
                .toList();
    }
}

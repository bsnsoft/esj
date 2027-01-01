package de.bsnsoft.esj.bindings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.imports.ImportNote;
import de.bsnsoft.esj.imports.ImportResult;
import de.bsnsoft.esj.json.Canonicalizer;
import de.bsnsoft.esj.xr.XrImporter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Terms on which the two readers once built different documents from the same cross
 * industry invoice, and now build the same one: the value added tax point date code (BT-8),
 * and the direct debit (BG-19) of an invoice without payment means.
 *
 * <p>Every value in the documents is made up.
 */
class ReaderAgreementTest {

    private static final SemanticPath TAX_POINT_DATE_CODE = SemanticPath.of("/BT-8");

    private static final SemanticPath MANDATE = SemanticPath.of("/BG-16/BG-19/BT-89");

    private static final SemanticPath CREDITOR = SemanticPath.of("/BG-16/BG-19/BT-90");

    private static final String DIRECT_DEBIT_INSTANCE =
            "business-cases/standard/03.01a-INVOICE_uncefact.xml";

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
        byte[] differing = Documents.ciiAgreement("<ram:BuyerTradeParty>"
                + "<ram:ID>K-1</ram:ID>"
                + "<ram:GlobalID schemeID=\"0088\">4000001000005</ram:GlobalID>"
                + "</ram:BuyerTradeParty>");
        ImportResult streamed = new StreamingReader().read(differing);
        assertEquals("K-1", streamed.document().value(buyer).orElseThrow().canonicalContent());
        assertEquals(List.of(ImportNote.Kind.DUPLICATE_PATH), kindsAt(streamed, buyer));

        byte[] same = Documents.ciiAgreement("<ram:BuyerTradeParty>"
                + "<ram:ID>4000001000005</ram:ID>"
                + "<ram:GlobalID schemeID=\"0088\">4000001000005</ram:GlobalID>"
                + "</ram:BuyerTradeParty>");
        assertEquals(List.of(), kindsAt(new StreamingReader().read(same), buyer));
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

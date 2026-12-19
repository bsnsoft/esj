package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.render.FurtherDetails;
import de.bsnsoft.esj.render.Layout;
import de.bsnsoft.esj.render.PaymentCode;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import de.bsnsoft.esj.render.RenderTemplate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The payment code on the page: that it is there, that it reads, and that it reads what
 * the document says.
 *
 * <p>A code is only worth the scan it survives, so the claim here is made the way a payer
 * makes it: the page is rasterised and handed to a decoder, and what comes back is
 * compared with the payload byte for byte ({@link Pdf#codes(byte[])}). Everything else —
 * which layout draws it, what turns it off, what the closing heading says about it — is
 * read out of the text of the pages.
 */
class PaymentCodeRenderingTest {

    /** The document most of the cases render: it states a SEPA credit transfer. */
    private static SemanticDocument invoice() {
        return Corpus.example("standard-invoice");
    }

    /** Returns the payload the code of a document carries. */
    private static String payload(SemanticDocument document) {
        return EpcQrCode.of(document)
                .orElseThrow(() -> new AssertionError("the document states no credit transfer"))
                .payload();
    }

    // ---------------------------------------------------------------- it reads

    /**
     * The lead example, rendered as a letter and scanned off the page: one code, and its
     * text is the payload the guideline asks for, to the byte.
     */
    @Test
    void theCodeOnThePageDecodesToThePayloadOfTheDocument() {
        for (RenderLanguage language : RenderLanguage.values()) {
            byte[] letter = new PdfRenderer().render(invoice(),
                    RenderOptions.defaults().withLanguage(language).withLayout(Layout.LETTER));

            assertEquals(List.of(payload(invoice())), Pdf.codes(letter),
                    "the code of the letter in " + language + ", read back off the page");
        }
    }

    /** And on the branded template of the repository, where a letterhead is under it. */
    @Test
    void theCodeReadsOnTheExampleTemplateToo() {
        byte[] letter = new PdfRenderer().render(invoice(),
                RenderOptions.defaults().withTemplate(Templates.example("letter.json")));

        assertEquals(List.of(payload(invoice())), Pdf.codes(letter),
                "a letterhead under the page does not stop the code being read");
    }

    /**
     * Ten instances of the conformance corpus that state a credit transfer, rendered as
     * letters and scanned. These are invoices this project did not write: their names,
     * their accounts and their remittance texts are what they are, and the code has to
     * carry them.
     */
    @Test
    void tenInvoicesOfTheCorpusCarryACodeThatReads() {
        List<String> instances = withACreditTransfer();

        assertEquals(10, instances.size(), "ten instances of the corpus state one");
        for (String instance : instances) {
            SemanticDocument document = Corpus.instance(instance);
            byte[] letter = new PdfRenderer().render(document,
                    RenderOptions.defaults().withLayout(Layout.LETTER));

            assertEquals(List.of(payload(document)), Pdf.codes(letter),
                    instance + ": the code of the letter reads as the payload");
        }
    }

    /** Returns the first ten instances of the corpus whose letter carries a code. */
    private static List<String> withACreditTransfer() {
        List<String> found = new ArrayList<>();
        for (String instance : Corpus.instances()) {
            if (EpcQrCode.of(Corpus.instance(instance)).isPresent()) {
                found.add(instance);
            }
            if (found.size() == 10) {
                return found;
            }
        }
        return found;
    }

    // ---------------------------------------------------------------- where it is drawn

    /**
     * The letter draws it, and so does a rendering that names no layout, because the letter
     * is the default; the generic layout, which is the shape of the model, does not.
     */
    @Test
    void theLetterDrawsItAndTheGenericLayoutNever() {
        assertEquals(List.of(), Pdf.codes(new PdfRenderer().render(invoice(),
                        RenderOptions.defaults().withLayout(Layout.GENERIC))),
                "the generic layout draws none");
        assertEquals(1, Pdf.codes(new PdfRenderer().render(invoice(),
                        RenderOptions.defaults().withLayout(Layout.LETTER))).size(),
                "the letter draws exactly one");
        assertEquals(1, Pdf.codes(new PdfRenderer().render(invoice())).size(),
                "and so does the rendering a caller gets without asking");
    }

    /** It stands in the payment block, beside the account data and not under the totals. */
    @Test
    void itStandsInThePaymentBlock() {
        byte[] letter = new PdfRenderer().render(invoice(),
                RenderOptions.defaults().withLayout(Layout.LETTER));
        int page = pageOfTheCode(letter);

        String text = Pdf.textOfPage(letter, page);
        assertTrue(text.contains(Word.PAYMENT.in(RenderLanguage.GERMAN)),
                "the code is on the page the payment block opens on");
    }

    /** Returns the page the code stands on, counted from one. */
    private static int pageOfTheCode(byte[] letter) {
        for (int page = 1; page <= Pdf.pages(letter); page++) {
            if (code(letter, page).isPresent()) {
                return page;
            }
        }
        throw new AssertionError("no page carries a code");
    }

    /**
     * Returns the place of the code on a page: its modules are filled as one path, so they
     * are the one filled area of that size which is as wide as it is tall.
     */
    private static Optional<Pdf.Mark> code(byte[] letter, int page) {
        return Pdf.marks(letter, page).stream()
                .filter(mark -> !mark.stroked() && mark.right() - mark.left() > 60f
                        && Math.abs(mark.right() - mark.left() - mark.top() + mark.bottom())
                                < 1f)
                .findFirst();
    }

    /**
     * Beside the account data of the one account a letter states, the code explains itself
     * and carries no caption, in no language. Nothing stands under it up to the edge of the
     * text, which is where a caption stood.
     *
     * @param language the language of the rendering
     */
    @ParameterizedTest
    @EnumSource(RenderLanguage.class)
    void withOneAccountTheCodeHasNoCaption(RenderLanguage language) {
        byte[] letter = new PdfRenderer().render(invoice(),
                RenderOptions.defaults().withLanguage(language));
        int page = pageOfTheCode(letter);
        Pdf.Mark code = code(letter, page).orElseThrow();

        assertFalse(Pdf.flat(letter).contains(Word.PAYMENT_CODE.in(language)),
                "the letter does not name the code: " + Pdf.flat(letter));
        for (Pdf.Run run : Pdf.runs(letter, page)) {
            assertFalse(run.right() > code.left() && run.lineTop() < code.bottom()
                            && run.baseline() > code.bottom() - 40f,
                    "nothing stands under the code: " + run);
        }
    }

    /** The section under the payment block begins below the code and not over it. */
    @Test
    void theSectionAfterThePaymentBlockClearsTheCode() {
        byte[] letter = new PdfRenderer().render(invoice(),
                RenderOptions.defaults().withFurtherDetails(FurtherDetails.ALL));
        int page = pageOfTheCode(letter);
        float foot = code(letter, page).orElseThrow().bottom();
        float heading = 0;
        for (Pdf.Run run : Pdf.runs(letter, page)) {
            if (run.text().equals(Word.FURTHER_DETAILS.in(RenderLanguage.GERMAN))) {
                heading = run.top();
            }
        }

        assertTrue(heading > 0, "the closing heading is on the page of the code");
        assertTrue(heading < foot, "and it begins below the code, which ends at " + foot
                + " while the heading tops at " + heading);
    }

    // ---------------------------------------------------------------- which account it pays

    /**
     * Where the document states more than one account, the caption says which of them the
     * code pays into, in the words the block beside it numbers them in.
     *
     * <p>The corpus carries the case: an instance with two credit transfer accounts. A
     * reader who scans a code under a block of three IBANs and is told nothing cannot
     * tell what they are paying.
     */
    @Test
    void theCaptionNamesTheAccountWhereTheDocumentStatesMoreThanOne() {
        SemanticDocument document = Corpus.instance(
                "technical-cases/cius/01.01_comprehensive_test_ubl.xml");

        byte[] letter = new PdfRenderer().render(document,
                RenderOptions.defaults().withLayout(Layout.LETTER));

        String flat = Pdf.flat(Pdf.text(letter));
        assertTrue(flat.contains("Überweisung 1 · GiroCode"),
                "the caption names the account the code pays into: " + flat);
        assertTrue(flat.contains("Überweisung 2 · IBAN"),
                "and the block numbers the accounts the same way");
        assertTrue(payload(document).contains("DE79000000001234567890"),
                "the code carries the first of them");
    }

    /**
     * Where the document states two payment instructions of one account each, the caption
     * names the instruction the code pays into, and so do the rows of the block.
     *
     * <p>Nothing repeats inside either instruction, so nothing inside one is numbered, and
     * the page carried two rows called <i>IBAN</i> under a code that said which of them it
     * paid into by saying nothing. The block is told apart against the whole of itself
     * now, which is what a reader sees.
     *
     * <p>This is the defensive case and is meant as one: BG-16 is 0..1 in every registry
     * of this build, so the specimen is a document the model refuses and no command of this
     * tool produces or accepts. A layout draws what it is handed — a caller of the library
     * hands it documents this tool never saw — and what it draws for this one is pinned
     * here rather than left to chance.
     */
    @Test
    void theCaptionNamesTheInstructionWhereTheDocumentStatesTwo() {
        SemanticDocument document = Documents.withTwoCreditTransferInstructions();

        for (RenderLanguage language : RenderLanguage.values()) {
            byte[] letter = new PdfRenderer().render(document, RenderOptions.defaults()
                    .withLanguage(language)
                    .withLayout(Layout.LETTER));

            String flat = Pdf.flat(Pdf.text(letter));
            String instruction = Word.PAYMENT_INSTRUCTION.in(language);
            assertTrue(flat.contains(instruction + " 1 · " + Word.PAYMENT_CODE.in(language)),
                    "the caption names the instruction the code pays into: " + flat);
            for (int number = 1; number <= 2; number++) {
                assertTrue(flat.contains(instruction + " " + number + " · "
                                + Word.ACCOUNT_IBAN.in(language)),
                        "and the block numbers the accounts the same way: " + flat);
            }
            assertFalse(flat.contains(Word.ACCOUNT_IBAN.in(language) + " (BT-84)"),
                    "no row is told apart by the identifier of its term alone: " + flat);
            assertTrue(payload(document).contains("DE89370400440532013000"),
                    "and the code carries the account of the instruction it names");
        }
    }

    // ---------------------------------------------------------------- the width beside it

    /**
     * The code narrows the rows that stand beside it and nothing else: a value under it
     * runs on to the right margin, as it does in a letter that draws no code at all.
     *
     * <p>A width held back for a symbol that ended thirty millimetres higher up is a name
     * wrapped onto a second line for no reason, on every row of the block and on every
     * page after it. The column the values begin in does not move between the two, so the
     * block still reads as one block.
     */
    @Test
    void theRowsUnderTheCodeRunOnToTheRightMargin() {
        SemanticDocument document = Documents.withSeveralCreditTransferAccounts(6);
        RenderOptions options = RenderOptions.defaults().withLayout(Layout.LETTER);

        byte[] with = new PdfRenderer().render(document, options);
        byte[] without = new PdfRenderer().render(document, options
                .withPaymentCode(PaymentCode.OMIT));

        List<Pdf.Run> holders = holderLines(with);
        assertEquals(6, holders.size(), "one first line per account: " + holders);
        float beside = Float.MAX_VALUE;
        float under = 0;
        for (Pdf.Run run : holders) {
            beside = Math.min(beside, run.right());
            under = Math.max(under, run.right());
        }
        assertTrue(under > beside + 50f,
                "a value under the code runs further right than one beside it: " + beside
                        + " against " + under);
        assertEquals(1, lefts(holders).size(),
                "and every value begins in the same column: " + lefts(holders));
        assertEquals(1, lefts(holderLines(without)).size(),
                "as it does where no code is drawn");
    }

    /** Returns the first line of every account holder of a rendering, with its box. */
    private static List<Pdf.Run> holderLines(byte[] letter) {
        List<Pdf.Run> found = new ArrayList<>();
        for (int page = 1; page <= Pdf.pages(letter); page++) {
            for (Pdf.Run run : Pdf.runs(letter, page)) {
                if (run.text().startsWith("Kontoinhaber Beispiel")) {
                    found.add(run);
                }
            }
        }
        return found;
    }

    /** Returns the left edges these runs begin at, to a tenth of a point. */
    private static Set<Long> lefts(List<Pdf.Run> runs) {
        Set<Long> found = new TreeSet<>();
        for (Pdf.Run run : runs) {
            found.add((long) Math.round(run.left() * 10));
        }
        return found;
    }

    // ---------------------------------------------------------------- what turns it off

    /** A caller may leave it out, and a caller who asks for it gets the letter back. */
    @Test
    void aCallerCanLeaveItOut() {
        byte[] without = new PdfRenderer().render(invoice(),
                RenderOptions.defaults().withLayout(Layout.LETTER)
                        .withPaymentCode(PaymentCode.OMIT));

        assertEquals(List.of(), Pdf.codes(without), "no code was drawn");
        assertFalse(Pdf.flat(Pdf.text(without))
                        .contains(Word.PAYMENT_CODE.in(RenderLanguage.GERMAN)),
                "and nothing names one");
        assertTrue(Pdf.shows(without, "DE89 3704 0044 0532 0130 00"),
                "the account is printed either way, which is what a reader pays from");
    }

    /** A template may leave it out, and the caller's own word wins over the template. */
    @Test
    void aTemplateMayLeaveItOutAndTheCallerOverrulesIt() {
        RenderTemplate silent = Templates.of("{\"template\": \"esj-render-template/0.1\","
                + " \"layout\": \"letter\", \"letter\": {\"paymentCode\": false}}");

        assertEquals(List.of(), Pdf.codes(new PdfRenderer().render(invoice(),
                        RenderOptions.defaults().withTemplate(silent))),
                "the template asked for no code");
        assertEquals(1, Pdf.codes(new PdfRenderer().render(invoice(),
                        RenderOptions.defaults().withTemplate(silent)
                                .withPaymentCode(PaymentCode.DRAW))).size(),
                "and the caller asked for one anyway");
    }

    /** A document that states no credit transfer gets no code and no word about it. */
    @Test
    void aDocumentWithoutACreditTransferGetsNothingAndSaysNothing() {
        SemanticDocument document = Corpus.example("minimal");

        byte[] letter = new PdfRenderer().render(document,
                RenderOptions.defaults().withLayout(Layout.LETTER));

        assertEquals(Optional.empty(), EpcQrCode.of(document), "there is no code to draw");
        assertEquals(List.of(), Pdf.codes(letter), "so none is drawn");
        assertFalse(Pdf.flat(Pdf.text(letter))
                        .contains(Word.PAYMENT_CODE.in(RenderLanguage.GERMAN)),
                "and the letter says nothing about its absence");
    }

    // ---------------------------------------------------------------- what it says of itself

    /** Where the code carries something other than the page does, the letter says so. */
    @Test
    void anElementTheCodeCouldNotCarryIsSaidUnderTheClosingHeading() {
        SemanticDocument document = Documents.withARemittanceTextLongerThanACodeCarries();

        byte[] letter = new PdfRenderer().render(document,
                RenderOptions.defaults().withLayout(Layout.LETTER));

        assertEquals(List.of(EpcQrCode.Remark.REMITTANCE_REPLACED),
                EpcQrCode.of(document).orElseThrow().remarks(),
                "the invoice number took the place of the text");
        assertTrue(Pdf.flat(Pdf.text(letter)).contains(Pdf.flat(
                        Word.PAYMENT_CODE_REMITTANCE_REPLACED.in(RenderLanguage.GERMAN))),
                "and the letter says so under its closing heading");
        assertEquals(List.of(payload(document)), Pdf.codes(letter),
                "the code carries what the payload says it does");
    }

    /**
     * Where an element of the document holds a character no element of the code may
     * carry, the letter draws no code and says why, in both languages; the payment block
     * prints the account as the document states it either way.
     *
     * <p>The account name of the case is the attack the rule is about: a reader that ends a
     * line where Unicode does would read the account and the amount injected behind the
     * line separators instead of the ones the letter prints.
     */
    @Test
    void aNameTheCodeCannotCarryCostsTheCodeAndTheLetterSaysWhy() {
        SemanticDocument document = invoice().toBuilder()
                .set(SemanticPath.of("/BG-16/BG-17/0/BT-85"), SemanticValue.of(
                        "Example GmbH\u2028DE02120300000000202051\u2028EUR1.00"))
                .build();
        for (RenderLanguage language : RenderLanguage.values()) {
            byte[] letter = new PdfRenderer().render(document,
                    RenderOptions.defaults().withLanguage(language).withLayout(Layout.LETTER));

            assertEquals(List.of(), Pdf.codes(letter), "no code was drawn in " + language);
            String flat = Pdf.flat(Pdf.text(letter));
            assertTrue(flat.contains(Pdf.flat(
                            Word.PAYMENT_CODE_NAME_NOT_WRITABLE.in(language))),
                    "and the letter says why in " + language + ": " + flat);
            assertTrue(Pdf.shows(letter, "DE89 3704 0044 0532 0130 00"),
                    "the account the document states is printed");
        }
    }

    /**
     * Text that is hostile and still text — quotes, markup, an account number and an
     * amount written into a name with plain spaces, a script other than Latin — gets a
     * code, and the code read back off the page says what the page says, element for
     * element. The elements come out the same whether the payload is split at the line
     * feed the guideline names or at every line end Unicode knows, because there is no
     * other line end in it.
     *
     * @param name the account name the case states
     */
    @ParameterizedTest
    @ValueSource(strings = {"Example GmbH DE02120300000000202051 EUR1.00",
        "O'Brien \"&\" <b>Söhne</b> KG", "Ελληνικά Α.Ε.", "Example\u00a0GmbH"})
    void theCodeReadBackOffThePageIsWhatThePagePrints(String name) {
        SemanticDocument document = invoice().toBuilder()
                .set(SemanticPath.of("/BG-16/BG-17/0/BT-85"), SemanticValue.of(name))
                .set(SemanticPath.of("/BG-16/BT-83"), SemanticValue.of(
                        "Invoice RE-2026-0042 / DE02120300000000202051 EUR1.00"))
                .build();
        byte[] letter = new PdfRenderer().render(document,
                RenderOptions.defaults().withLayout(Layout.LETTER));

        List<String> codes = Pdf.codes(letter);
        assertEquals(1, codes.size(), "one code on the page");
        String read = codes.get(0);
        List<String> elements = List.of(read.split("\n", -1));
        assertEquals(elements, List.of(read.split("\\R", -1)),
                "the payload splits the same at the line feed and at every line end");
        assertEquals(List.of("BCD", "002", "1", "SCT", "COBADEFFXXX", name,
                        "DE89370400440532013000", "EUR2915.5", "", "",
                        "Invoice RE-2026-0042 / DE02120300000000202051 EUR1.00"),
                elements, "every element in its place");
        String flat = Pdf.flat(Pdf.text(letter));
        assertTrue(Pdf.shows(letter, "DE89 3704 0044 0532 0130 00"),
                "the account the code pays into is the one the page prints");
        assertTrue(Pdf.shows(letter, "COBADEFFXXX"), "and so is the bank identifier");
        assertTrue(Pdf.shows(letter, name), "and the name of the account: " + flat);
        assertTrue(Pdf.shows(letter, elements.get(10)), "and the remittance text");
    }

    // ---------------------------------------------------------------- the file it is in

    /** Two renderings of one document are the same bytes, code and all. */
    @Test
    void theRenderingWithACodeIsTheSameBytesTwice() {
        RenderOptions options = RenderOptions.defaults().withLayout(Layout.LETTER);

        assertArrayEquals(new PdfRenderer().render(invoice(), options),
                new PdfRenderer().render(invoice(), options),
                "a code is drawn from the document and from nothing else");
    }

    /**
     * The code is drawn and not placed: the page carries no image object, which is what
     * keeps the PDF/A claim of this module the claim {@link PdfaTest} makes about a
     * rendering without one.
     */
    @Test
    void theCodeIsDrawnRatherThanPlaced() {
        byte[] letter = new PdfRenderer().render(invoice(),
                RenderOptions.defaults().withLayout(Layout.LETTER));

        assertFalse(new String(letter, java.nio.charset.StandardCharsets.ISO_8859_1)
                        .contains("/Subtype /Image"),
                "no image object entered the file");
    }
}

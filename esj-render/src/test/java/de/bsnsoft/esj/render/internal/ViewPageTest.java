package de.bsnsoft.esj.render.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.internal.report.PageComparison;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.validate.Severity;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/**
 * The page of {@code esj view} as this module writes it: inert whatever the names it is
 * given, every reference to a file of its directory and nothing else, the report's style
 * sheet first and unchanged, the views as tabs, and the words a reader reads. What a run
 * puts on it, state by state, is held by the goldens of {@code esj-cli}.
 */
class ViewPageTest {

    private static final String HOSTILE = "<script>alert(1)</script>‮.pdf";

    @Test
    void aNameOfAStrangerIsTextAndNeverMarkup() {
        String page = ViewPage.html(new ViewPage.Content(RenderLanguage.ENGLISH, HOSTILE,
                "/tmp/view", "esj 0.0.0")
                .received(HOSTILE)
                .deadEnd(ViewPage.DeadEnd.several(List.of(new ViewPage.Candidate(1, HOSTILE,
                        ViewPage.Candidate.Kind.OTHER, "<b>bold</b>",
                        OptionalLong.of(12), Optional.of("<i>"),
                        "esj view --report --attachment-index 1 x.pdf")))));

        assertFalse(page.contains("<script"), page);
        assertFalse(page.contains("<b>bold</b>"), page);
        assertFalse(page.contains("<i>"), page);
        assertFalse(page.contains("‮"), "the reading order is not the stranger's");
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"), page);
        assertTrue(page.contains("href=\"received/%3Cscript%3Ealert%281%29%3C/script%3E%E2%80%AE.pdf\""
                + " download target=\"_blank\" rel=\"noopener noreferrer\">"), page);
    }

    @Test
    void theStyleSheetOfTheReportComesFirstAndUnchanged() {
        String page = ViewPage.html(content().received("x.pdf"));
        assertTrue(page.contains("<style>\n" + ReportHtml.STYLE), page);
        assertTrue(page.contains(":root { color-scheme: light; }"), page);
    }

    @Test
    void everyReferenceIsAFileOfTheDirectory() {
        String page = ViewPage.html(content().received("a b.pdf").copy("a b.copy.pdf", false)
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("a b.letter.pdf"))
                .kosit("a b.kosit.html", List.of("one", "two", "three", "four")));
        java.util.regex.Matcher references =
                java.util.regex.Pattern.compile("(?:src|href)=\"([^\"]*)\"").matcher(page);
        int found = 0;
        while (references.find()) {
            String reference = references.group(1);
            found++;
            assertTrue(!reference.contains(":") && !reference.startsWith("/")
                    && !reference.contains(".."), reference);
        }
        assertEquals(4, found, "three frames, and the link to the received file: " + page);
        assertTrue(page.contains("<p class=\"caption\">This view does not show every detail"
                + " of the invoice.</p>"), "what did not reach it is said once: " + page);
    }

    /** Every view is a tab, in one order; a tab is there only where its content is. */
    @Test
    void theViewsAreTabsAndTheFirstOneIsSelected() {
        String page = ViewPage.html(content().received("x.pdf")
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .kosit("x.kosit.html", List.of()));
        int pdf = page.indexOf("<input type=\"radio\" name=\"tab\" id=\"tab-pdf\" checked>"
                + "<label for=\"tab-pdf\">PDF</label>");
        int invoice = page.indexOf("<input type=\"radio\" name=\"tab\" id=\"tab-invoice\">"
                + "<label for=\"tab-invoice\">Invoice</label>");
        int kosit = page.indexOf("<label for=\"tab-kosit\">KoSIT</label>");
        assertTrue(pdf > 0 && invoice > pdf && kosit > invoice, page);
        assertFalse(page.contains("id=\"tab-report\""), "no report, no tab for it: " + page);
        assertTrue(page.contains("<iframe sandbox=\"allow-scripts\" src=\"x.kosit.html\""),
                "the KoSIT view runs its script in a frame of its own: " + page);
        assertTrue(page.contains("<iframe src=\"x.letter.pdf\""), page);

        String xml = ViewPage.html(content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf")));
        assertTrue(xml.contains("id=\"tab-invoice\" checked>"),
                "without a PDF the invoice is the first tab, and selected: " + xml);
        assertFalse(xml.contains("id=\"tab-pdf\""), xml);
    }

    /**
     * With the pages compared, the PDF tab shows the marked copy, the list of the values
     * beside it and one link, to the file as it came. The header leaves what is missing to
     * the points of the answer. What a stranger wrote into a value stays text.
     */
    @Test
    void theValuesStandBesideTheMarkedPdf() {
        PageComparison pages = new PageComparison(PageComparison.State.MISMATCH,
                Optional.empty(), "EUR", List.of(
                value(PageComparison.Kind.INVOICE_NUMBER, HOSTILE, PageComparison.State.MATCH,
                        1),
                value(PageComparison.Kind.GROSS_TOTAL, "1190.00",
                        PageComparison.State.MISMATCH)), List.of());
        String page = ViewPage.html(content().received("x.pdf").copy("x.copy.pdf", false)
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .pages(pages, "x.marked.pdf"));

        assertFalse(page.contains("<script"), page);
        assertFalse(page.contains("‮"), "the reading order is not the stranger's");
        assertFalse(page.contains("class=\"mismatch\""), page);
        assertTrue(page.contains("<div class=\"missing\"><dt>Total with VAT</dt><dd>1,190.00 EUR"
                + "</dd><dd class=\"on\">not on the page</dd></div>"), page);
        assertTrue(page.contains("<dd class=\"on\">Page 1</dd>"), page);
        assertTrue(page.contains("<iframe src=\"x.marked.pdf\""), page);
        assertTrue(page.contains("<a href=\"x.copy.pdf\" target=\"_blank\" rel=\"noopener\">"
                + "Without marks</a>"), page);
        assertTrue(page.contains("<a href=\"received/x.pdf\" download target=\"_blank\" rel=\"noopener noreferrer\">Received file,"
                + " unchanged</a>"), page);

        String unmarked = ViewPage.html(content().received("x.pdf").copy("x.copy.pdf", false)
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .pages(new PageComparison(PageComparison.State.NOT_COMPARED,
                        Optional.of(PageComparison.Reason.NO_TEXT), "EUR", List.of(),
                        List.of()), null));
        assertTrue(unmarked.contains("<iframe src=\"x.copy.pdf\""), unmarked);
        assertFalse(unmarked.contains("Without marks"), "no marks, no link to the copy without"
                + " them: " + unmarked);
        assertFalse(unmarked.contains("class=\"mismatch\""), unmarked);
        assertFalse(unmarked.contains("could not be marked"), unmarked);
    }

    /** Where the copy could not be made the page shows the clean copy and says why. */
    @Test
    void aPdfThatCouldNotBeMarkedIsShownAsACleanCopy() {
        PageComparison pages = new PageComparison(PageComparison.State.MATCH, Optional.empty(),
                "EUR", List.of(new PageComparison.Value(PageComparison.Kind.IBAN,
                        "DE79000000001234567890", PageComparison.State.MATCH, Optional.empty(),
                        List.of(1), List.of("DE89370400440532013000"))), List.of());
        String page = ViewPage.html(content().received("x.pdf").copy("x.copy.pdf", false)
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .pages(pages, null).notMarked());
        assertTrue(page.contains("<iframe src=\"x.copy.pdf\""), page);
        assertTrue(page.contains("<p class=\"note\">The places could not be marked in this"
                + " PDF.</p>"), page);
        assertTrue(page.contains("<dd class=\"on\">Page 1</dd><dd class=\"also\">also on the page:"
                + " DE89 3704 0044 0532 0130 00</dd></div>"), page);
    }

    /**
     * The frame of the PDF never shows the received file, which may run a script or carry a
     * link over its page: it shows a copy, and without one it shows no PDF at all.
     */
    @Test
    void theReceivedFileIsADownloadAndNeverAFrame() {
        String none = ViewPage.html(content().received("x.pdf"));
        assertFalse(none.contains("<iframe"), none);
        assertTrue(none.contains("<p>The pages of this PDF cannot be shown here.</p>\n"
                + "<p><a href=\"received/x.pdf\" download target=\"_blank\" rel=\"noopener noreferrer\">Received file, unchanged"
                + "</a></p>"),
                none);

        String left = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.pdf",
                "/tmp/view", "esj 0.0.0").received("x.pdf").copy("x.copy.pdf", true));
        assertTrue(left.contains("<p class=\"note\">Formularfelder, deren Wert erst ein"
                + " PDF-Programm zeichnen würde, sind hier leer.</p>\n<p><a href=\"received/x.pdf\""
                + " download target=\"_blank\" rel=\"noopener noreferrer\">Erhaltene Datei, unverändert</a></p>\n"
                + "<iframe src=\"x.copy.pdf\""),
                left);

        String marked = ViewPage.html(content().received("x.pdf").copy("x.copy.pdf", true)
                .pages(new PageComparison(PageComparison.State.MATCH, Optional.empty(), "EUR",
                        List.of(), List.of()), "x.marked.pdf"));
        assertTrue(marked.contains("<iframe src=\"x.marked.pdf\""), marked);
        assertFalse(marked.contains("Form fields"), "the marked copy leaves nothing out: "
                + marked);
        for (String page : List.of(none, left, marked)) {
            assertFalse(page.contains("<iframe src=\"received/"), page);
            assertTrue(page.contains("content=\"" + ViewPage.POLICY + "\""), page);
        }
    }

    /** What the page names in place of a value stands beside it, as a letter writes it. */
    @Test
    void whatThePageNamesStandsBesideTheValue() {
        PageComparison pages = new PageComparison(PageComparison.State.MISMATCH,
                Optional.empty(), "EUR", List.of(new PageComparison.Value(
                        PageComparison.Kind.DELIVERY_DATE, "2026-05-14",
                        PageComparison.State.MISMATCH, Optional.empty(), List.of(), List.of(),
                        List.of("2026-05-15")), new PageComparison.Value(
                        PageComparison.Kind.INVOICE_NUMBER, "4711008",
                        PageComparison.State.MISMATCH, Optional.empty(), List.of(), List.of(),
                        List.of("4711008/2"))), List.of());
        for (RenderLanguage language : RenderLanguage.values()) {
            String page = ViewPage.html(new ViewPage.Content(language, "x.xml", "/tmp/view",
                    "esj 0.0.0").received("x.pdf")
                    .document(Corpus.example("standard-invoice"), Registry.en16931())
                    .letter(ViewPage.Letter.written("x.letter.pdf"))
                    .pages(pages, null));
            boolean german = language == RenderLanguage.GERMAN;
            assertTrue(page.contains("<dd class=\"also\">" + (german
                    ? "Auf der Seite: 15.05.2026" : "On the page: 2026-05-15") + "</dd>"), page);
            assertTrue(page.contains("<dd class=\"also\">" + (german ? "Auf der Seite: "
                    : "On the page: ") + "4711008/2</dd>"), page);
        }
    }

    /** A warning of the pages is a warning, and the line that counts them counts it. */
    @Test
    void theCountOfTheFindingsIncludesThoseOfThePages() {
        ValidationOutcome valid = Outcomes.valid();
        PageComparison pages = new PageComparison(PageComparison.State.MISMATCH,
                Optional.empty(), "EUR", List.of(value(PageComparison.Kind.GROSS_TOTAL,
                        "1190.00", PageComparison.State.MISMATCH)),
                List.of(new ValidationOutcome.Finding("page", "PAGE-VALUE-MISSING",
                        Severity.WARNING, "esj checks", Optional.empty(), List.of(), "m")));
        ValidationOutcome outcome = new ValidationOutcome(valid.identity(), valid.blocks(),
                valid.verdict(), valid.detail(), valid.subjects(), valid.provenance(),
                Optional.of(pages));
        String page = ViewPage.html(content().received("x.pdf")
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .report(outcome, null).pages(pages, "x.marked.pdf"));
        assertTrue(page.contains("<p class=\"counts\">1 warning</p>"), page);
    }

    /** In a narrow window the list stands above the PDF: a line for a value, the missing first. */
    @Test
    void theListIsShortInANarrowWindow() {
        String page = ViewPage.html(content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.refused()));
        String narrow = page.substring(page.indexOf("@media (max-width: 64rem)"),
                page.indexOf("@media (max-width: 40rem)"));
        assertTrue(narrow.contains(".values dl { display: flex; flex-direction: column;"),
                narrow);
        assertTrue(narrow.contains(".values dl .missing { order: -1; }"), narrow);
    }

    private static PageComparison.Value value(PageComparison.Kind kind, String value,
                                              PageComparison.State state, Integer... pages) {
        return new PageComparison.Value(kind, value, state, Optional.empty(), List.of(pages),
                List.of());
    }

    @Test
    void theFactsAreWrittenAsTheLetterWritesThem() {
        String page = ViewPage.html(content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.refused()));
        assertTrue(page.contains("<p class=\"parties\">Example GmbH → Muster AG</p>"), page);
        assertTrue(page.contains("<div><dt>Invoice number</dt><dd>RE-2026-0042</dd></div>"),
                page);
        assertTrue(page.contains("<div><dt>Invoice date</dt><dd>2026-02-03</dd></div>"), page);
        assertTrue(page.contains("<div class=\"due\"><dt>Amount due</dt><dd>2,915.50 EUR</dd>"),
                page);
        assertFalse(page.contains("class=\"kind\""), "an invoice is not called one: " + page);
        assertTrue(page.contains("<p>This invoice cannot be shown here.</p>"), page);
    }

    @Test
    void aCreditNoteNamesItsTypeAndItsAmountCredited() {
        String page = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.xml",
                "/tmp/view", "esj 0.0.0")
                .document(Corpus.example("credit-note"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf")));
        assertTrue(page.contains("<p class=\"kind\">Gutschrift</p>"), page);
        assertTrue(page.contains("<dt>Gutschriftsnummer</dt>"), page);
        assertTrue(page.contains("<dt>Gutschriftsbetrag</dt><dd>355,81 EUR</dd>"), page);
        assertTrue(page.contains("<label for=\"tab-invoice\">Rechnung</label>"),
                "a credit note is an invoice too: " + page);
    }

    @Test
    void withoutAReportTheVerdictIsNotChecked() {
        String page = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.xml",
                "/tmp/view", "esj 0.0.0")
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf")));
        assertTrue(page.contains("<p class=\"verdict verdict-NONE\"><b>NICHT GEPRÜFT</b></p>"),
                page);
        assertFalse(page.contains("class=\"counts\""), page);
        assertTrue(page.contains("<footer>\n<p>Ablage: <span>/tmp/view</span> · esj 0.0.0</p>"),
                page);
    }

    /** The page writes the verdict in the reader's language; any other word as it stands. */
    @Test
    void theVerdictIsWrittenInTheWordsOfTheReader() {
        assertEquals("GÜLTIG", ViewPage.word("VALID", RenderLanguage.GERMAN));
        assertEquals("UNGÜLTIG", ViewPage.word("INVALID", RenderLanguage.GERMAN));
        assertEquals("NICHT ENTSCHIEDEN", ViewPage.word("INDETERMINATE", RenderLanguage.GERMAN));
        assertEquals("NICHT GEPRÜFT", ViewPage.word("NOT CHECKED", RenderLanguage.GERMAN));
        assertEquals("UNDECIDED", ViewPage.word("INDETERMINATE", RenderLanguage.ENGLISH));
        assertEquals("VALID", ViewPage.word("VALID", RenderLanguage.ENGLISH));
        assertEquals("OK", ViewPage.word("OK", RenderLanguage.GERMAN));
    }

    /**
     * Every case of a signature opens with what it is, and a case that raises a doubt or stays
     * open says whom to ask, in both languages and with every domain in its place.
     */
    @Test
    void aSignatureSaysWhoSignedAndWhatToDo() {
        for (RenderLanguage language : RenderLanguage.values()) {
            for (ViewPage.Signature.Kind kind : ViewPage.Signature.Kind.values()) {
                List<String> said = ViewPage.sentences(new ViewPage.Signature(kind,
                        Optional.of("signer.example"), Optional.of("seller.example"), false),
                        language);
                assertFalse(said.toString().contains("%"), said.toString());
                assertEquals(kind.asks(), said.contains(
                        ViewWord.SIGNATURE_DOUBT_ASK.in(language)), said.toString());
            }
        }
        assertEquals(List.of("Signiert von signer.example, unverändert",
                        "Vergleichen Sie die Domain mit der, die Sie von diesem Absender kennen.",
                        "Die Signatur schützt die Rechnungsdaten, nicht die Seiten des PDF."
                                + " Zahlen Sie nach den Rechnungsdaten."),
                ViewPage.sentences(new ViewPage.Signature(ViewPage.Signature.Kind.SIGNED,
                        Optional.of("signer.example"), Optional.empty(), true),
                        RenderLanguage.GERMAN));
        assertEquals("Signiert von signer.example, nicht von seller.example.",
                ViewPage.sentences(new ViewPage.Signature(ViewPage.Signature.Kind.BY_ANOTHER,
                        Optional.of("signer.example"), Optional.of("seller.example"), true),
                        RenderLanguage.GERMAN).get(0));
        // A forger names an address of his own, so the domain that was asked is told.
        assertEquals(List.of("Nicht signiert",
                        "Die E-Mail-Adresse des Verkäufers in der Rechnung gehört zu"
                                + " seller.example.",
                        "Vergleichen Sie die Domain mit der, die Sie von diesem Absender kennen."),
                ViewPage.sentences(new ViewPage.Signature(ViewPage.Signature.Kind.UNSIGNED,
                        Optional.empty(), Optional.of("seller.example"), true),
                        RenderLanguage.GERMAN));
        assertEquals(List.of("Not signed", "The invoice names no e-mail address of the seller."),
                ViewPage.sentences(new ViewPage.Signature(ViewPage.Signature.Kind.UNSIGNED,
                        Optional.empty(), Optional.empty(), false), RenderLanguage.ENGLISH));
        assertThrows(IllegalArgumentException.class, () -> new ViewPage.Signature(
                ViewPage.Signature.Kind.SIGNED, Optional.empty(), Optional.empty(), false));
    }

    @Test
    void aSignatureStandsInTheResultCardAndOnlyWhereItWasChecked() {
        ViewPage.Content shown = content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"));
        assertFalse(ViewPage.html(shown).contains("signature"), "a page without the check is"
                + " the page it was before there was one");
        String page = ViewPage.html(shown.signature(new ViewPage.Signature(
                ViewPage.Signature.Kind.MISSING, Optional.empty(),
                Optional.of("<b>\u202Ex</b>"), false)));
        int card = page.indexOf("<section class=\"card result\"");
        assertTrue(page.substring(card, page.indexOf("</section>", card)).contains(
                "<p class=\"signature signature-doubt\">Not signed, although"
                        + " <code>&lt;b&gt; x&lt;/b&gt;</code> signs every invoice.</p>\n"
                        + "<p class=\"advice\">Ask the sender before you pay"), page);
    }

    /** A dead end says what the file is and what to ask for, and a limit names its option. */
    @Test
    void aDeadEndSaysWhatToAskTheSenderFor() {
        assertEquals("Dieses PDF enthält keine E-Rechnung. Bitten Sie den Absender um die"
                        + " E-Rechnung.",
                ViewPage.state(ViewPage.DeadEnd.of(ViewPage.DeadEnd.Kind.NO_INVOICE),
                        RenderLanguage.GERMAN, false));
        ViewPage.DeadEnd limit = ViewPage.DeadEnd.limit(new ViewPage.Limit(
                ViewPage.Limit.Kind.SIZE, "--max-input-bytes"));
        assertEquals("Die Datei ist größer, als diese Prüfung zulässt.",
                ViewPage.state(limit, RenderLanguage.GERMAN, true));
        String page = ViewPage.html(content().deadEnd(limit));
        assertTrue(page.contains("<p class=\"state-head\">The file is larger than this view"
                + " allows.</p>\n<p><code>--max-input-bytes</code></p>"), page);
        assertFalse(page.contains("<main"), "nothing to show, no tabs: " + page);
    }

    @Test
    void aPageWithAnInvoiceShowsItsLetterOrSaysWhyNot() {
        assertThrows(IllegalStateException.class, () -> ViewPage.html(content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())));
    }

    @Test
    void aReferenceIsPercentEncodedByteForByte() {
        assertEquals("received/Rechnung%20%234711%20100%25%20%C3%BC.pdf",
                ViewPage.href("received/Rechnung #4711 100% ü.pdf"));
        assertEquals("a-b_c.d~e/f", ViewPage.href("a-b_c.d~e/f"));
    }

    /**
     * The card at the top right holds the headline and the technical verdict; the points
     * stand in the left column under the facts, and of more than five the first three are
     * open and the rest folded.
     */
    @Test
    void thePointsStandUnderTheFactsAndManyAreFolded() {
        List<ValidationOutcome.AnswerPoint> points = new java.util.ArrayList<>();
        for (int n = 1; n <= 7; n++) {
            points.add(new ValidationOutcome.AnswerPoint(
                    new ValidationOutcome.Said("Punkt " + n, "Point " + n),
                    new ValidationOutcome.Said("Text " + n + ".", "Text " + n + ".")));
        }
        ValidationOutcome outcome = Outcomes.valid().withAnswer(new ValidationOutcome.Answer(
                "review", new ValidationOutcome.Said("Bitte ansehen: 7 Punkte",
                        "Please review: 7 points"), points));
        String page = ViewPage.html(content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .report(outcome, null));
        int card = page.indexOf("<section class=\"card result answer answer-review\"");
        int facts = page.indexOf("<div class=\"facts\">");
        int list = page.indexOf("<div class=\"points\">");
        assertTrue(card > 0 && card < facts && facts < list, page);
        String cardPart = page.substring(card, page.indexOf("</section>", card));
        assertFalse(cardPart.contains("<ol"), "the card holds no points: " + cardPart);
        assertTrue(page.contains("<li><b>Point 3</b> Text 3.</li>\n</ol>\n<details>\n<summary>"
                + "4 more points</summary>\n<ol start=\"4\">\n<li><b>Point 4</b>"), page);
    }

    /** A file without an e-invoice opens with the headline and the icon of its badge. */
    @Test
    void aDeadEndWithAnAnswerSaysWhatTheBadgeSays() {
        String page = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.pdf",
                "/tmp/view", "esj 0.0.0")
                .deadEnd(ViewPage.DeadEnd.of(ViewPage.DeadEnd.Kind.NO_INVOICE))
                .deadEndAnswer(new ViewPage.DeadEndAnswer("no-invoice",
                        new ValidationOutcome.Said("Keine E-Rechnung gefunden",
                                "No e-invoice found"),
                        List.of(new ValidationOutcome.Said("Das PDF enthält keine E-Rechnung.",
                                "The PDF holds no e-invoice.")))));
        assertTrue(page.contains("<title>x.pdf · Keine E-Rechnung gefunden · esj</title>"), page);
        assertTrue(page.contains("<section class=\"card state answer answer-no-invoice\">\n"
                + "<p class=\"answer-head\"><svg"), page);
        assertTrue(page.contains("<span>Keine E-Rechnung gefunden</span></p>\n"
                + "<p>Das PDF enthält keine E-Rechnung.</p>"), page);
    }

    private static ViewPage.Content content() {
        return new ViewPage.Content(RenderLanguage.ENGLISH, "x.xml", "/tmp/view", "esj 0.0.0");
    }
}

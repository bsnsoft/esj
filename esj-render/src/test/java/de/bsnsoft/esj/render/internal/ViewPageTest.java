package de.bsnsoft.esj.render.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.internal.report.PageComparison;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.RenderLanguage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

/**
 * The page of {@code esj view} as this module writes it: inert whatever the names it is
 * given, every reference to a file of its directory and nothing else, the card of the answer
 * with only what its headline does not say, the views behind one control, the details, and
 * no text twice. What a run puts on it, state by state, is held by the goldens of
 * {@code esj-cli}.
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
    void theStyleSheetsComeInTheirOrder() {
        String page = ViewPage.html(content().received("x.pdf"));
        int report = page.indexOf("<style>\n" + ReportHtml.STYLE);
        int card = page.indexOf(AnswerCard.STYLE);
        assertTrue(report > 0 && card > report, page);
        assertTrue(page.contains(":root { color-scheme: light; }"), page);
        assertTrue(page.contains("content=\"" + ViewPage.POLICY + "\""), page);
        assertFalse(page.contains("<script"), page);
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
        assertEquals(1, count(page, "This view does not show every detail of the invoice."),
                "what did not reach it is said once: " + page);
    }

    /** Every view has a label in one control, in one order, Details last; the first is chosen. */
    @Test
    void theViewsStandBehindOneControlAndTheFirstIsChosen() {
        String page = ViewPage.html(content().received("x.pdf").copy("x.copy.pdf", false)
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .kosit("x.kosit.html", List.of()));
        assertTrue(page.contains("<input class=\"r\" type=\"radio\" name=\"view\" id=\"tab-pdf\""
                + " aria-label=\"PDF\" checked>"), page);
        assertTrue(page.contains("<div class=\"p\"><label for=\"tab-pdf\">PDF</label>"
                + "<label for=\"tab-invoice\">Invoice</label><label for=\"tab-kosit\">KoSIT"
                + "</label></div><label class=\"d\" for=\"tab-details\">Details</label></nav>"),
                page);
        assertTrue(page.contains("<div class=\"w\"><iframe sandbox=\"allow-scripts\""
                + " src=\"x.kosit.html\""), "the KoSIT view runs its script in a frame of its"
                + " own: " + page);
        assertTrue(page.contains("<div class=\"w pdf\"><iframe src=\"x.letter.pdf#toolbar=0"
                + "&amp;navpanes=0&amp;view=FitH\""), page);
        assertTrue(page.contains("<div class=\"w pdf\"><iframe src=\"x.copy.pdf#toolbar=0"), page);

        String xml = ViewPage.html(content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf")));
        assertTrue(xml.contains("id=\"tab-invoice\" aria-label=\"Invoice\" checked>"),
                "without a PDF the invoice is the first view, and chosen: " + xml);
        assertFalse(xml.contains("id=\"tab-pdf\""), xml);
        assertFalse(xml.contains("id=\"tab-kosit\""), "no content, no view: " + xml);
    }

    /**
     * With the pages compared, the PDF view shows the marked copy, and the details the values
     * found in the PDF: a plain table of what, value and page, a missing value said in words.
     * What a stranger wrote into a value stays text.
     */
    @Test
    void theValuesFoundInThePdfStandInTheDetails() {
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
        assertTrue(page.contains("<h2>Found in the PDF</h2>\n<table class=\"f\">\n<tr><th>What"
                + "</th><th>Value</th><th>Page</th></tr>"), page);
        assertTrue(page.contains("<tr class=\"m\"><td>Total with VAT</td><td>1,190.00 EUR"
                + "</td><td>Not in the PDF</td></tr>"), page);
        assertTrue(page.contains("</td><td>Page 1</td></tr>"), page);
        assertTrue(page.contains("<iframe src=\"x.marked.pdf#"), page);
        assertTrue(page.contains("<a href=\"x.copy.pdf\" target=\"_blank\""
                + " rel=\"noopener noreferrer\">Copy of the PDF without marks</a>"), page);
        assertTrue(page.contains("<a href=\"received/x.pdf\" download target=\"_blank\""
                + " rel=\"noopener noreferrer\">Received file, unchanged</a>"), page);

        String unmarked = ViewPage.html(content().received("x.pdf").copy("x.copy.pdf", false)
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .pages(new PageComparison(PageComparison.State.NOT_COMPARED,
                        Optional.of(PageComparison.Reason.NO_TEXT), "EUR", List.of(),
                        List.of()), null));
        assertTrue(unmarked.contains("<iframe src=\"x.copy.pdf#"), unmarked);
        assertFalse(unmarked.contains("without marks"), "no marks, no link to the copy without"
                + " them: " + unmarked);
    }

    /** In a narrow window a value of the table takes two lines: what and page, then the value. */
    @Test
    void theTableTakesTwoLinesPerValueInANarrowWindow() {
        String page = ViewPage.html(content().received("x.pdf"));
        String narrow = page.substring(page.indexOf("@media (max-width: 600px) {\n  nav"));
        assertTrue(narrow.contains(".x table.f tr { display: grid;"), narrow);
        assertTrue(narrow.contains(".x table.f td:nth-child(2) { grid-column: 1 / 3; grid-row: 2;"),
                narrow);
    }

    /** Where the copy could not be marked the page shows the clean copy and says why. */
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
        assertTrue(page.contains("<iframe src=\"x.copy.pdf#"), page);
        assertTrue(page.contains("<li>The places could not be marked in this PDF.</li>"), page);
        assertTrue(page.contains("<br><small>also in the PDF: DE89 3704 0044 0532 0130 00"
                + "</small></td><td>Page 1</td>"), page);
    }

    /**
     * The frame of the PDF never shows the received file, which may run a script or carry a
     * link over its page: it shows a copy, and without one there is no PDF view.
     */
    @Test
    void theReceivedFileIsADownloadAndNeverAFrame() {
        String none = ViewPage.html(content().received("x.pdf"));
        assertFalse(none.contains("<iframe"), none);
        assertFalse(none.contains("id=\"tab-pdf\""), none);
        assertTrue(none.contains("<li>The pages of this PDF cannot be shown here.</li>"), none);
        assertTrue(none.contains("<a href=\"received/x.pdf\" download"), none);

        String left = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.pdf",
                "/tmp/view", "esj 0.0.0").received("x.pdf").copy("x.copy.pdf", true));
        assertTrue(left.contains("<li>Formularfelder, deren Wert erst ein PDF-Programm zeichnen"
                + " würde, sind hier leer.</li>"), left);
        assertTrue(left.contains("<iframe src=\"x.copy.pdf#"), left);

        String marked = ViewPage.html(content().received("x.pdf").copy("x.copy.pdf", true)
                .pages(new PageComparison(PageComparison.State.MATCH, Optional.empty(), "EUR",
                        List.of(), List.of()), "x.marked.pdf"));
        assertTrue(marked.contains("<iframe src=\"x.marked.pdf#"), marked);
        assertFalse(marked.contains("Form fields"), "the marked copy leaves nothing out: "
                + marked);
        for (String page : List.of(none, left, marked)) {
            assertFalse(page.contains("<iframe src=\"received/"), page);
        }
    }

    /** What the PDF names in place of a value stands under it, as a letter writes it. */
    @Test
    void whatThePdfNamesStandsUnderTheValue() {
        PageComparison pages = new PageComparison(PageComparison.State.MISMATCH,
                Optional.empty(), "EUR", List.of(new PageComparison.Value(
                        PageComparison.Kind.DELIVERY_DATE, "2026-05-14",
                        PageComparison.State.MISMATCH, Optional.empty(), List.of(), List.of(),
                        List.of("2026-05-15"))), List.of());
        for (RenderLanguage language : RenderLanguage.values()) {
            String page = ViewPage.html(new ViewPage.Content(language, "x.xml", "/tmp/view",
                    "esj 0.0.0").received("x.pdf")
                    .document(Corpus.example("standard-invoice"), Registry.en16931())
                    .letter(ViewPage.Letter.written("x.letter.pdf"))
                    .pages(pages, null));
            boolean german = language == RenderLanguage.GERMAN;
            assertTrue(page.contains("<br><small>" + (german
                    ? "Im PDF: 15.05.2026" : "In the PDF: 2026-05-15") + "</small>"), page);
        }
    }

    @Test
    void theFactsOfTheInvoiceStandInTheDetails() {
        String page = ViewPage.html(content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.refused()));
        assertTrue(page.contains("<h2>Invoice</h2>\n<dl>\n<dt>Seller</dt><dd>Example GmbH</dd>\n"
                + "<dt>Buyer</dt><dd>Muster AG</dd>\n<dt>Invoice number</dt><dd>RE-2026-0042</dd>"
                + "\n<dt>Invoice date</dt><dd>2026-02-03</dd>\n<dt>Amount due</dt>"
                + "<dd>2,915.50 EUR</dd>\n</dl>"), page);
        assertFalse(page.contains("<dt>Type</dt>"), "an invoice is not called one: " + page);
        assertTrue(page.contains("<li>This invoice cannot be shown here.</li>"), page);
        assertFalse(page.contains("id=\"tab-invoice\""), "no letter, no view: " + page);
        int card = page.indexOf("<section class=\"a ");
        String cardPart = page.substring(card, page.indexOf("</section>", card));
        assertFalse(cardPart.contains("Example GmbH") || cardPart.contains("x.xml")
                || cardPart.contains("2,915.50"), "the card holds nothing of the invoice: "
                + cardPart);
    }

    @Test
    void aCreditNoteNamesItsTypeAndItsAmountCredited() {
        String page = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.xml",
                "/tmp/view", "esj 0.0.0")
                .document(Corpus.example("credit-note"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf")));
        assertTrue(page.contains("<dt>Art</dt><dd>Gutschrift</dd>"), page);
        assertTrue(page.contains("<dt>Gutschriftsnummer</dt>"), page);
        assertTrue(page.contains("<dt>Gutschriftsbetrag</dt><dd>355,81 EUR</dd>"), page);
        assertTrue(page.contains("<label for=\"tab-invoice\">Rechnung</label>"),
                "a credit note is an invoice too: " + page);
    }

    @Test
    void theTitleIsTheHeadlineThenTheFile() {
        String page = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.xml",
                "/tmp/view", "esj 0.0.0")
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .report(answered("clear", "Gültige E-Rechnung", "Valid e-invoice", List.of()),
                        null));
        assertTrue(page.contains("<title>Gültige E-Rechnung – x.xml</title>"), page);
        assertTrue(page.contains("<footer>esj 0.0.0 · /tmp/view</footer>"), page);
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

    /** The signature stands among the notes of the details, and only where it was checked. */
    @Test
    void aSignatureStandsInTheNotesAndOnlyWhereItWasChecked() {
        ViewPage.Content shown = content()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"));
        assertFalse(ViewPage.html(shown).contains("signed"), "a page without the check says"
                + " nothing about it");
        String page = ViewPage.html(shown.signature(new ViewPage.Signature(
                ViewPage.Signature.Kind.MISSING, Optional.empty(),
                Optional.of("<b>‮x</b>"), false)));
        assertTrue(page.contains("<p class=\"t\">Not signed, although &lt;b&gt; x&lt;/b&gt;"
                + " signs every invoice.</p>\n<p class=\"t\">Ask the sender before you pay"),
                "a doubt about the signature stands in the card: " + page);
        assertFalse(page.contains("<li>Not signed,"), "and is not said twice: " + page);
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
        assertTrue(page.contains("<h1 id=\"answer\">No result</h1>\n<p class=\"s\">The file is"
                + " larger than this view allows.</p>"), page);
        assertTrue(page.contains("<li><code>--max-input-bytes</code></li>"), page);
        assertFalse(page.contains("<div class=\"p\">"), "nothing to show, no sheets: " + page);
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

    /** A clear answer has nothing under its headline; its small differences are details. */
    @Test
    void aClearCardHoldsItsHeadlineAlone() {
        String page = page(answered("clear", "Gültige E-Rechnung", "Valid e-invoice",
                List.of(), List.of(point("Anderes Lieferdatum",
                        "PDF: 31.01.2026. Daten: 30.01.2026."))));
        String card = card(page);
        assertTrue(card.contains("<section class=\"a cok one\""), card);
        assertTrue(card.contains("<h1 id=\"answer\">Gültige E-Rechnung</h1>\n</div>"), card);
        assertTrue(page.contains("<li>Anderes Lieferdatum. PDF: 31.01.2026. Daten: 30.01.2026."
                + "</li>"), page);
    }

    /** One point: its title as a line, and its text under it, unless the text is the title. */
    @Test
    void onePointStandsAsItsTitleAndItsText() {
        String card = card(page(answered("correction", "Berichtigung nötig",
                "Correction needed", List.of(point("Umsatzsteuer falsch berechnet",
                        "19 % auf 1.000,00 EUR sind 190,00 EUR, in der Rechnung"
                                + " stehen 200,00 EUR.")))));
        assertTrue(card.contains("<section class=\"a cbad\""), card);
        assertTrue(card.contains("<p class=\"s pt\">Umsatzsteuer falsch berechnet</p>\n"
                + "<p class=\"t\">19 % auf 1.000,00 EUR sind 190,00 EUR, in der"
                + " Rechnung stehen 200,00 EUR.</p>"), card);

        String plain = page(answered("correction", "Berichtigung nötig", "Correction needed",
                List.of(point("Rechnungsdatum fehlt", "Rechnungsdatum fehlt."))));
        assertTrue(card(plain).contains("<p class=\"s pt\">Rechnungsdatum fehlt</p>\n</div>"),
                plain);
        assertEquals(1, count(plain, "Rechnungsdatum fehlt"), "said once: " + plain);
    }

    /** A possible fraud says its text alone, which says what to do. */
    @Test
    void aPossibleFraudSaysItsTextAlone() {
        String card = card(page(answered("do-not-pay", "Betrug möglich", "Possible fraud",
                List.of(point("Konto in anderem Land", "Konto im PDF: Litauen. Konto in den"
                        + " Daten: Deutschland. Rufen Sie den Lieferanten an, bevor Sie"
                        + " zahlen.")))));
        assertTrue(card.contains("<h1 id=\"answer\">Betrug möglich</h1>\n<p class=\"s\">Konto im"
                + " PDF: Litauen."), card);
        assertFalse(card.contains("Konto in anderem Land"), card);
    }

    /**
     * Several points: each title opens to its text; a title with nothing more opens to
     * nothing; of more than three, three stand and the rest under one line that counts them.
     */
    @Test
    void severalPointsOpenToTheirTextsAndManyAreFolded() {
        List<ValidationOutcome.AnswerPoint> points = new ArrayList<>();
        points.add(point("Leitweg-ID fehlt", "Leitweg-ID fehlt."));
        for (int n = 2; n <= 7; n++) {
            points.add(point("Punkt " + n, "Text " + n + "."));
        }
        String page = page(answered("review", "7 Punkte prüfen", "Check 7 points", points));
        String card = card(page);
        assertTrue(card.contains("<ul class=\"l\">\n<li>Leitweg-ID fehlt</li>\n<li><details>"
                + "<summary>Punkt 2</summary><p>Text 2.</p></details></li>"), card);
        assertTrue(card.contains("<li><details><summary class=\"m\">4 weitere</summary>\n<ul class=\"l\">\n"
                + "<li><details><summary>Punkt 4</summary>"), card);
        assertFalse(page.substring(page.indexOf("</section>")).contains("Text 2."),
                "a point is not said again in the details: " + page);
    }

    /** An answer without points says its one sentence, and the details do not repeat it. */
    @Test
    void anAnswerWithoutPointsSaysItsOneSentence() {
        ValidationOutcome outcome = Outcomes.valid().withAnswer(new ValidationOutcome.Answer(
                "partial", new ValidationOutcome.Said("Teilweise geprüft", "Partly checked"),
                List.of(), List.of(), List.of(new ValidationOutcome.Said(
                        "ESJ hat keine Regeln dafür.", "ESJ has no rules for it.")),
                new ValidationOutcome.Said("", ""), new ValidationOutcome.Said("", "")));
        String page = page(outcome);
        assertTrue(card(page).contains("<h1 id=\"answer\">Teilweise geprüft</h1>\n"
                + "<p class=\"s\">ESJ hat keine Regeln dafür.</p>"), page);
        assertEquals(1, count(page, "ESJ hat keine Regeln dafür."), page);
    }

    /** What was checked and what was not stand in the details, each under its heading. */
    @Test
    void whatWasCheckedStandsInTheDetails() {
        ValidationOutcome outcome = Outcomes.valid().withAnswer(new ValidationOutcome.Answer(
                "clear", new ValidationOutcome.Said("Gültige E-Rechnung", "Valid e-invoice"),
                List.of(), List.of(), List.of(),
                new ValidationOutcome.Said("Geprüft: Aufbau, EN 16931.", "Checked: structure."),
                new ValidationOutcome.Said("Nicht geprüft: Bestellung, Lieferung.",
                        "Not checked: order.")));
        String page = page(outcome);
        assertTrue(page.contains("<h2>Geprüft</h2>\n<p>Aufbau, EN 16931.</p>\n<h2>Nicht geprüft"
                + "</h2>\n<p>Bestellung, Lieferung.</p>"), page);
        assertFalse(page.contains("Technischer Prüfbericht"), "without --report, no technical"
                + " report: " + page);
        String asked = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.xml",
                "/tmp/view", "esj 0.0.0").reportAsked()
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf")).report(outcome, "x.report.pdf"));
        assertTrue(asked.contains("<details class=\"tech\">\n<summary>Technischer Prüfbericht"
                + "</summary>\n<section class=\"card\">"), asked);
        assertTrue(asked.contains("<a href=\"x.report.pdf\" download"), asked);
    }

    /** A file without an e-invoice opens with the headline and the icon of its badge. */
    @Test
    void aDeadEndWithAnAnswerSaysWhatTheBadgeSays() {
        String page = ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.pdf",
                "/tmp/view", "esj 0.0.0")
                .deadEnd(ViewPage.DeadEnd.of(ViewPage.DeadEnd.Kind.NO_INVOICE))
                .deadEndAnswer(new ViewPage.DeadEndAnswer("no-invoice",
                        new ValidationOutcome.Said("Keine E-Rechnung", "No e-invoice"),
                        List.of(new ValidationOutcome.Said("Das PDF enthält nur Seiten, keine"
                                + " Rechnungsdaten.", "The PDF holds only pages.")))));
        assertTrue(page.contains("<title>Keine E-Rechnung – x.pdf</title>"), page);
        assertTrue(page.contains("<section class=\"a cnone\" aria-labelledby=\"answer\">\n"
                + "<span class=\"i\"><svg"), page);
        assertTrue(page.contains("<h1 id=\"answer\">Keine E-Rechnung</h1>\n<p class=\"s\">Das"
                + " PDF enthält nur Seiten, keine Rechnungsdaten.</p>"), page);
        assertEquals(1, count(page, "Das PDF enthält nur Seiten"), page);
    }

    private static ValidationOutcome answered(String kind, String de, String en,
                                              List<ValidationOutcome.AnswerPoint> points) {
        return answered(kind, de, en, points, List.of());
    }

    private static ValidationOutcome answered(String kind, String de, String en,
                                              List<ValidationOutcome.AnswerPoint> points,
                                              List<ValidationOutcome.AnswerPoint> remarks) {
        return Outcomes.valid().withAnswer(new ValidationOutcome.Answer(kind,
                new ValidationOutcome.Said(de, en), points, remarks,
                new ValidationOutcome.Said("", "")));
    }

    private static ValidationOutcome.AnswerPoint point(String title, String text) {
        return new ValidationOutcome.AnswerPoint(new ValidationOutcome.Said(title, title),
                new ValidationOutcome.Said(text, text));
    }

    private static String page(ValidationOutcome outcome) {
        return ViewPage.html(new ViewPage.Content(RenderLanguage.GERMAN, "x.xml",
                "/tmp/view", "esj 0.0.0")
                .document(Corpus.example("standard-invoice"), Registry.en16931())
                .letter(ViewPage.Letter.written("x.letter.pdf"))
                .report(outcome, null));
    }

    private static String card(String page) {
        int card = page.indexOf("<section class=\"a ");
        return page.substring(card, page.indexOf("</section>", card));
    }

    private static int count(String page, String text) {
        int found = 0;
        for (int at = page.indexOf(text); at >= 0; at = page.indexOf(text, at + 1)) {
            found++;
        }
        return found;
    }

    private static PageComparison.Value value(PageComparison.Kind kind, String value,
                                              PageComparison.State state, Integer... pages) {
        return new PageComparison.Value(kind, value, state, Optional.empty(), List.of(pages),
                List.of());
    }

    private static ViewPage.Content content() {
        return new ViewPage.Content(RenderLanguage.ENGLISH, "x.xml", "/tmp/view", "esj 0.0.0");
    }
}

package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticType;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.internal.report.AnswerIcon;
import de.bsnsoft.esj.internal.report.PageComparison;
import de.bsnsoft.esj.internal.report.Phrase;
import de.bsnsoft.esj.internal.report.Text;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.model.Term;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.validate.Severity;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.UnaryOperator;

/**
 * The page {@code esj view} writes: one HTML file that shows an invoice to the person who
 * received it.
 *
 * <p>At the top the header says what the invoice is — seller and buyer, number, date, the
 * amount due — and, at the right, the short verdict: one word and the findings counted by
 * severity, and where the run checked the domain signature, who signed. Under it, one row
 * of tabs, each a view of its own: a clean copy of the pages of the PDF, or the copy that
 * marks the values of the invoice with the list of them beside it, the invoice rendered
 * from its data, the KoSIT visualization, and the validation report. A tab is there only where its content
 * is. A file that leads nowhere — a PDF without an invoice, one with several candidates, a
 * file that is not one — replaces the verdict with what it is and one sentence that says
 * what to ask the sender for.
 *
 * <h2>Inert</h2>
 *
 * <p>The page fetches nothing and runs nothing. The tabs are radio buttons and labels, shown
 * and hidden by the style sheet; the head carries a content security policy that allows
 * nothing but the style sheet and the frames of its own files: no script, no base and no
 * form. A frame never shows the received PDF itself, which could run a script in the viewer
 * of the browser, or replace the page with another on the first click: it shows a copy of
 * the pages that carries no action, link or script, and the received file is a download.
 * Every reference is relative and names a file of the page's own directory,
 * percent-encoded. The KoSIT visualization runs its own script for its own
 * tabs, in a frame of its own, sandboxed without the origin of the page: the policy of the
 * page does not reach into a document a frame loads, and the frame cannot reach the page.
 * Every text of the run and of the document goes through {@link ReportContent#plain(String)},
 * which takes out the characters that direct the reading order, and through
 * {@link ReportHtml#escape(String)}. The same content gives the same string.
 *
 * <h2>One style sheet</h2>
 *
 * <p>{@link ReportHtml#STYLE} comes first and unchanged — the colours, the type, the card,
 * the table and the finding of the report — and the rules of the page after it, which add
 * the header, the tabs, the frames and the printout. The page adds no colour of its own.
 */
public final class ViewPage {

    /**
     * The content security policy of the page: nothing but its own style sheet and the frames
     * of the files beside it. A page opened from the disk has a {@code file:} address, which
     * {@code 'self'} does not reach in every browser.
     */
    static final String POLICY = "default-src 'none'; style-src 'unsafe-inline';"
            + " frame-src 'self' file:; base-uri 'none'; form-action 'none'";

    /** The heading level of the sections of the report in its tab. */
    private static final int REPORT_LEVEL = 2;

    /** The rules of the page, after the report's. */
    private static final String STYLE = """
            :root { color-scheme: light; }
            body { padding: 0; }
            main { max-width: none; margin: 0; }
            a { color: var(--ink); }
            a:focus-visible { outline: 2px solid var(--ink); outline-offset: 2px; }
            .view { max-width: 110rem; margin: 0 auto; padding: 1.5rem; }
            h1 { margin: 0 0 1rem; overflow-wrap: anywhere; }
            .summary { display: grid; grid-template-columns: minmax(0, 1fr) minmax(14rem, 20rem);
                       gap: .8rem 1.5rem; align-items: start; }
            .summary > .result { grid-column: 2; grid-row: 1 / span 2; }
            .summary > .facts { grid-column: 1; grid-row: 1; }
            .summary > .points { grid-column: 1; grid-row: 2; max-width: 46rem; }
            .facts p { margin: 0 0 .4rem; overflow-wrap: anywhere; }
            .facts .kind { font-weight: 600; }
            .facts .parties { font-size: 1.05rem; }
            .facts .meta { color: var(--soft); }
            .facts dl { grid-template-columns: repeat(auto-fill, minmax(11rem, 1fr));
                        gap: .6rem 1.2rem; margin: .6rem 0 0; }
            .facts dl div { min-width: 0; }
            .facts dt { font-size: .8rem; }
            .facts .due dd { font-weight: 700; font-size: 1.25rem;
                             font-variant-numeric: tabular-nums; }
            .result p { margin: 0; }
            .result .counts { margin-top: .3rem; color: var(--soft); }
            .result .open { margin-top: .5rem; color: var(--soft); }
            .card.state { max-width: 60rem; border-left: 3px solid var(--warn); }
            .card.state.limit { border-left-color: var(--none); }
            .card.state p { margin: .5rem 0 0; }
            .card.state .state-head { margin: 0; font-size: 1.15rem; font-weight: 600; }
            .card.state.answer { margin-top: 0; border-left-color: var(--none); }
            .card.state.answer-correction, .card.state.answer-do-not-pay {
              border-left-color: var(--bad); }
            .card.state.answer-review { border-left-color: var(--warn); }
            .card.state .answer-head { margin: 0; }
            code { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
                   font-size: .85em; }
            code.command { user-select: all; }
            table.candidates { margin: .8rem 0 .2rem; }
            table.candidates td { overflow-wrap: anywhere; }
            table.candidates .size { text-align: right; font-variant-numeric: tabular-nums; }
            .tabs { display: flex; flex-wrap: wrap; margin-top: 1rem; }
            .tabs > input { position: absolute; opacity: 0; width: 1px; height: 1px; margin: 0;
                            pointer-events: none; }
            .tabs > label { padding: .45rem 1.1rem; cursor: pointer; color: var(--soft);
                            border-bottom: 2px solid transparent; }
            .tabs > input:checked + label { color: var(--ink); font-weight: 600;
                                            border-bottom-color: var(--ink); }
            .tabs > input:focus-visible + label { outline: 2px solid var(--ink);
                                                  outline-offset: -2px; }
            .pane { display: none; order: 1; flex: 0 0 100%; min-width: 0; padding-top: 1rem;
                    border-top: 1px solid var(--rule); }
            #tab-pdf:checked ~ #pane-pdf, #tab-invoice:checked ~ #pane-invoice,
            #tab-kosit:checked ~ #pane-kosit, #tab-report:checked ~ #pane-report {
              display: block; }
            .pane iframe { height: calc(100vh - 4rem); min-height: 30rem; }
            .pane > p { margin: 0 0 .6rem; }
            .pane .caption { color: var(--soft); font-size: .85rem; }
            .pages { display: grid; grid-template-columns: minmax(0, 1fr) 17rem;
                     gap: 1.2rem; align-items: start; }
            .pages .values { grid-column: 2; grid-row: 1; }
            .pages .sheet { grid-column: 1; grid-row: 1; min-width: 0; }
            .values h2 { margin: 0 0 .4rem; }
            .values p { margin: 0 0 .8rem; }
            .values dl { display: block; margin: 0 0 .8rem; }
            .values dl div { padding: .3rem 0 .3rem .6rem; margin: 0 0 .35rem;
                             border-left: 3px solid var(--ok); }
            .values dl .found { display: grid; grid-template-columns: 1fr auto; }
            .values .found dd { grid-row: 2; grid-column: 1 / 3; }
            .values .found dd.on { grid-row: 1; grid-column: 2; }
            .values dl .missing { border-left-color: var(--warn); }
            .values dl .open, .values dl .minor { border-left-color: var(--rule); }
            .values dt { font-size: .8rem; }
            .values dd.on { color: var(--soft); font-size: .85rem; }
            .values .missing dd.on { color: var(--ink); font-weight: 600; }
            .values .minor dd.on { color: var(--soft); font-weight: 400; }
            .values dd.also { color: var(--soft); font-size: .8rem; }
            .values .found dd.also { grid-row: 3; }
            .report { max-width: 60rem; max-height: calc(100vh - 4rem); overflow: auto; }
            .report .save { margin: 0 0 1rem; }
            footer { margin-top: 2rem; padding-top: .8rem; border-top: 1px solid var(--rule);
                     color: var(--soft); font-size: .85rem; overflow-wrap: anywhere; }
            footer p { margin: 0; }
            footer span { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; }
            @media (max-width: 64rem) {
              .summary, .pages { grid-template-columns: minmax(0, 1fr); }
              .summary > .result, .summary > .facts, .summary > .points {
                grid-column: 1; grid-row: auto; }
              .pages .values, .pages .sheet { grid-column: 1; grid-row: auto; }
              .values dl { display: flex; flex-direction: column; max-width: 36rem;
                           font-size: .85rem; }
              .values dl .missing { order: -1; }
              .values dl div, .values dl .found { display: flex; flex-wrap: wrap;
                                                  align-items: baseline;
                                                  gap: 0 .6rem; margin: 0; }
              .values dl div { padding: .1rem 0 .1rem .6rem; }
              .values dl dd.on { margin-left: auto; font-size: inherit; }
              .values dl dd.also { flex-basis: 100%; }
            }
            @media (max-width: 40rem) {
              .view { padding: 1rem; }
            }
            @media print {
              @page { margin: 15mm; }
              body { font-size: 10.5pt; }
              .view { padding: 0; max-width: none; }
              .tabs > label { display: none; }
              .pane { border-top: 0; padding-top: 0; }
              .report { max-height: none; overflow: visible; }
              .pane iframe { height: 24cm; }
              .card, .finding, tr, .facts { break-inside: avoid; }
              .pages { display: block; }
            }
            """;

    /** The rules of the answer in the result card, on a page that carries one. */
    private static final String ANSWER_STYLE = """
            .result.answer { margin-top: 0; padding: .7rem .9rem; }
            .result .answer-head { font-size: 1.1rem; }
            .points ol { margin: 0; }
            .points li { margin: 0 0 .5rem; }
            .result .technical { margin-top: .4rem; color: var(--soft); font-size: .85rem; }
            .result .technical b { font-size: inherit; letter-spacing: .03em; }
            """;

    /** The rules of the signature in the result card, on a page that carries one. */
    private static final String SIGNATURE_STYLE = """
            .result .signature { margin-top: .8rem; padding-top: .8rem; font-weight: 600;
                                 border-top: 1px solid var(--rule); overflow-wrap: anywhere; }
            .result .signature-doubt { color: var(--bad); }
            .result .signature-open { color: var(--warn); }
            .result .advice { margin-top: .3rem; color: var(--soft); font-size: .9rem;
                              overflow-wrap: anywhere; }
            .result code { font-size: .95em; }
            """;

    private final Content content;
    private final RenderLanguage language;
    private final StringBuilder out = new StringBuilder();

    private ViewPage(Content content) {
        this.content = content;
        this.language = content.language;
    }

    /**
     * Writes the page.
     *
     * @param content what the run came to and which files it wrote beside the page
     * @return the page, a whole HTML document
     */
    public static String html(Content content) {
        Objects.requireNonNull(content, "content");
        content.check();
        ViewPage page = new ViewPage(content);
        page.write();
        return page.out.toString();
    }

    /**
     * Returns what a dead end says in one line: what the file is, and what to ask the
     * sender for — or, for a limit, the bound that was met in the words of a reader. It is
     * the line the page writes at its head, for a terminal that has no page.
     *
     * @param end      the dead end
     * @param language the language
     * @param check    whether the run was asked to check the invoice
     * @return the line
     */
    public static String state(DeadEnd end, RenderLanguage language, boolean check) {
        Objects.requireNonNull(end, "end");
        String head = head(end, language, check);
        Optional<ViewWord> ask = ask(end.kind());
        return ask.isEmpty() ? head : head + " " + ask.get().in(language);
    }

    /**
     * Returns the title of the marked copy of a PDF, which says that it is not the invoice.
     *
     * @param language the language
     * @return the title
     */
    public static String markedTitle(RenderLanguage language) {
        return ViewWord.MARKED_TITLE.in(language);
    }

    /**
     * Returns the title of the copy of a PDF without marks, which says that it is not the
     * invoice.
     *
     * @param language the language of the page
     * @return the title
     */
    public static String copyTitle(RenderLanguage language) {
        return ViewWord.COPY_TITLE.in(language);
    }

    /**
     * Returns the sentence that says an invoice cannot be shown, for a terminal that has no
     * page to say it on.
     *
     * @param language the language
     * @return the sentence
     */
    public static String notRendered(RenderLanguage language) {
        return ViewWord.NOT_RENDERED.in(language);
    }

    /**
     * Returns what is said about the signature of an invoice: first what it is, then what the
     * reader should do or know. The page writes them into the result card, and a terminal
     * prints them line by line.
     *
     * @param signature what the check of the signature came to
     * @param language  the language
     * @return the sentences, at least one
     */
    public static List<String> sentences(Signature signature, RenderLanguage language) {
        return sentences(signature, language, UnaryOperator.identity());
    }

    /** Returns these sentences with every domain in them written as {@code domains} says. */
    private static List<String> sentences(Signature signature, RenderLanguage language,
                                          UnaryOperator<String> domains) {
        Objects.requireNonNull(signature, "signature");
        List<String> said = new ArrayList<>();
        List<String> signer = signature.signer().map(ViewPage::text).map(domains).stream()
                .toList();
        List<String> seller = signature.seller().map(ViewPage::text).map(domains).stream()
                .toList();
        switch (signature.kind()) {
            case SIGNED -> {
                said.add(ViewWord.SIGNATURE_SIGNED.in(language, signer));
                said.add(ViewWord.SIGNATURE_SIGNED_ASK.in(language));
                if (!seller.isEmpty()) {
                    said.add(ViewWord.SIGNATURE_SELLER.in(language, seller));
                }
                if (signature.pdf()) {
                    said.add(ViewWord.SIGNATURE_PAGES.in(language));
                }
            }
            case BROKEN -> said.add(ViewWord.SIGNATURE_BROKEN.in(language));
            case KEY_UNKNOWN -> said.add(ViewWord.SIGNATURE_KEY_UNKNOWN.in(language, signer));
            case KEY_NOT_VALID ->
                    said.add(ViewWord.SIGNATURE_KEY_NOT_VALID.in(language, signer));
            case MISSING -> said.add(ViewWord.SIGNATURE_MISSING.in(language, seller));
            case BY_ANOTHER -> said.add(ViewWord.SIGNATURE_BY_ANOTHER.in(language,
                    List.of(signer.get(0), seller.get(0))));
            case UNSIGNED -> {
                said.add(ViewWord.SIGNATURE_UNSIGNED.in(language));
                if (seller.isEmpty()) {
                    said.add(ViewWord.SIGNATURE_SELLER_NONE.in(language));
                } else {
                    said.add(ViewWord.SIGNATURE_SELLER.in(language, seller));
                    said.add(ViewWord.SIGNATURE_SIGNED_ASK.in(language));
                }
            }
            case NO_ANSWER -> {
                said.add(ViewWord.SIGNATURE_NO_ANSWER.in(language));
                said.add(ViewWord.SIGNATURE_NO_ANSWER_ASK.in(language));
            }
            case ADDRESS_UNREADABLE -> said.add(ViewWord.SIGNATURE_ADDRESS.in(language));
            case NOT_CHECKED -> said.add(ViewWord.SIGNATURE_NOT_CHECKED.in(language));
        }
        if (signature.kind().asks()) {
            said.add(ViewWord.SIGNATURE_DOUBT_ASK.in(language));
        }
        return List.copyOf(said);
    }

    /**
     * Returns a verdict word as the page writes it: the words of the reader's language for
     * the three states of a verdict, for a subject that was not checked and for one a limit
     * stopped, and any other word — {@code OK} — as it stands.
     *
     * @param token    the word, in the spelling every form of a run uses for it
     * @param language the language of the page
     * @return the word on the page
     */
    static String word(String token, RenderLanguage language) {
        return switch (token) {
            case "VALID" -> ViewWord.VALID.in(language);
            case "INVALID" -> ViewWord.INVALID.in(language);
            case "INDETERMINATE" -> ViewWord.UNDECIDED.in(language);
            case ValidationOutcome.NOT_CHECKED -> ViewWord.NOT_CHECKED.in(language);
            case ValidationOutcome.NO_VERDICT -> ViewWord.NO_VERDICT.in(language);
            default -> token;
        };
    }

    // ------------------------------------------------------------------- the page

    private void write() {
        out.append("<!DOCTYPE html>\n<html lang=\"").append(language.code())
                .append("\">\n<head>\n<meta charset=\"UTF-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width,")
                .append(" initial-scale=1\">\n")
                .append("<meta http-equiv=\"Content-Security-Policy\" content=\"")
                .append(POLICY).append("\">\n")
                .append("<title>").append(escape(title())).append("</title>\n<style>\n")
                .append(ReportHtml.STYLE).append(STYLE)
                .append(content.signature == null ? "" : SIGNATURE_STYLE)
                .append(answer().isPresent() || content.deadEndAnswer != null
                        ? ReportHtml.ANSWER_STYLE + ANSWER_STYLE : "")
                .append("</style>\n</head>\n")
                .append("<body>\n<div class=\"view\">\n");
        header();
        tabs();
        footer();
        out.append("</div>\n</body>\n</html>\n");
    }

    /** Returns the title: the file, then what became of it, then the tool. */
    private String title() {
        String state;
        if (content.deadEndAnswer != null) {
            state = content.deadEndAnswer.headline().in(language == RenderLanguage.GERMAN);
        } else if (content.deadEnd != null) {
            String head = head(content.deadEnd, language, content.reportAsked);
            state = head.endsWith(".") ? head.substring(0, head.length() - 1) : head;
        } else {
            state = verdictWord();
        }
        return text(content.fileName) + " · " + state + " · esj";
    }

    /** Returns the verdict as the page writes it, or "not checked" without a report. */
    private String verdictWord() {
        return content.outcome == null ? ViewWord.NOT_CHECKED.in(language)
                : word(ReportContent.verdict(content.outcome), language);
    }

    // ------------------------------------------------------------------- the header

    private void header() {
        out.append("<header>\n<h1>").append(escape(text(content.fileName))).append("</h1>\n");
        if (content.deadEnd != null) {
            deadEnd();
        } else {
            // The card comes first: on a narrow screen the page is one column, and what to do
            // is read before what the invoice says.
            out.append("<div class=\"summary\">\n");
            result();
            facts();
            answer().ifPresent(found -> {
                if (!found.points().isEmpty() || !found.remarks().isEmpty()) {
                    out.append("<div class=\"points\">\n");
                    ReportHtml.points(out, found.points(), language);
                    ReportHtml.remarks(out, found, language);
                    out.append("</div>\n");
                }
            });
            out.append("</div>\n");
        }
        out.append("</header>\n");
    }

    /** Writes what the invoice says: who to whom, its type, number, date and amount due. */
    private void facts() {
        out.append("<div class=\"facts\">\n");
        if (content.document != null) {
            Facts facts = new Facts(content.document, content.registry, language);
            facts.kind().ifPresent(kind -> out.append("<p class=\"kind\">")
                    .append(escape(kind)).append("</p>\n"));
            out.append("<p class=\"parties\">").append(escape(facts.parties()))
                    .append("</p>\n<dl>\n");
            boolean credit = facts.creditNote();
            fact(credit ? Word.CREDIT_NOTE_NUMBER.in(language) : ViewWord.NUMBER.in(language),
                    facts.number(), false);
            fact(credit ? Word.CREDIT_NOTE_DATE.in(language) : ViewWord.DATE.in(language),
                    facts.date(), false);
            fact(credit ? Word.AMOUNT_CREDITED.in(language) : ViewWord.DUE.in(language),
                    facts.due(), true);
            out.append("</dl>\n");
        }
        if (content.notEn16931 != null) {
            out.append("<p class=\"meta\">").append(escape(ReportWord.DETAIL_NOT_EN16931.in(
                    language, List.of(text(content.notEn16931))))).append("</p>\n");
        }
        out.append("</div>\n");
    }

    private void fact(String label, String value, boolean due) {
        if (value.isEmpty()) {
            return;
        }
        out.append(due ? "<div class=\"due\">" : "<div>").append("<dt>").append(escape(label))
                .append("</dt><dd>").append(escape(value)).append("</dd></div>\n");
    }

    /**
     * Writes the short verdict: one word, the findings counted by severity, and where the run
     * checked the signature, what that came to.
     */
    private void result() {
        String kind = content.outcome == null ? "NONE"
                : content.outcome.verdict().map(Enum::name).orElse("NONE");
        Optional<ValidationOutcome.Answer> answer = answer();
        if (answer.isPresent()) {
            answer(answer.get(), kind);
        } else {
            out.append("<section class=\"card result\" aria-label=\"")
                    .append(escape(ReportWord.VERDICT.in(language))).append("\">\n")
                    .append("<p class=\"verdict verdict-").append(kind).append("\"><b>")
                    .append(escape(verdictWord())).append("</b></p>\n");
            if (content.outcome != null) {
                out.append("<p class=\"counts\">").append(escape(counts(content.outcome)))
                        .append("</p>\n");
            }
        }
        if (content.outcome != null) {
            extensionOpen(content.outcome);
        }
        // The signature speaks for the data alone. Where the pages name another account, that
        // is a point of the answer, which comes first.
        open();
        if (content.signature != null) {
            signature(content.signature);
        }
        out.append("</section>\n");
    }

    /** Returns the answer for the person who received the invoice, where the page has one. */
    private Optional<ValidationOutcome.Answer> answer() {
        return content.outcome == null ? Optional.empty() : content.outcome.answer();
    }

    /**
     * Opens the small result card with the answer for the person who received the invoice:
     * its icon and headline, and the technical verdict in a small line under them, where a
     * reader who needs the word still finds it. The points stand under the facts.
     */
    private void answer(ValidationOutcome.Answer answer, String kind) {
        boolean german = language == RenderLanguage.GERMAN;
        String headline = answer.headline().in(german);
        out.append("<section class=\"card result answer answer-").append(answer.kind())
                .append("\" aria-label=\"").append(escape(headline)).append("\">\n")
                .append("<p class=\"answer-head\">").append(AnswerIcon.inline(answer.kind(), 20))
                .append("<span>").append(escape(headline)).append("</span></p>\n");
        out.append("<p class=\"technical verdict-").append(kind).append("\">")
                .append(escape(ReportWord.VERDICT.in(language))).append(": <b>")
                .append(escape(verdictWord())).append("</b> · ")
                .append(escape(counts(content.outcome))).append("</p>\n");
    }

    /**
     * Writes why the verdict is open although findings are counted above it, where the
     * invoice names an extension or an edition this build has no rules for: without it, a
     * reader sees errors of the core model and a verdict that is not a rejection.
     */
    private void extensionOpen(ValidationOutcome outcome) {
        outcome.detail()
                .filter(Text.Phrased.class::isInstance)
                .map(Text.Phrased.class::cast)
                .filter(detail -> detail.phrase() == Phrase.DETAIL_EXTENSION_OPEN
                        || detail.phrase() == Phrase.DETAIL_EDITION_OPEN)
                .ifPresent(detail -> out.append("<p class=\"open\">").append(escape(
                        (detail.phrase() == Phrase.DETAIL_EDITION_OPEN
                                ? ViewWord.EDITION_OPEN : ViewWord.EXTENSION_OPEN).in(language,
                                List.of(detail.arguments().get(1)))))
                        .append("</p>\n"));
    }

    /**
     * Writes what the check of the signature came to. The domains stand in the type of code:
     * the reader compares them letter by letter, and in the type of the page an i and an l
     * are the same.
     */
    private void signature(Signature signature) {
        String look = signature.kind().doubt() ? " signature-doubt"
                : signature.kind().open() ? " signature-open" : "";
        // Neither a domain nor a sentence has a brace, so the pair marks a domain until the
        // text is escaped.
        List<String> said = sentences(signature, language, domain -> "{" + domain + "}")
                .stream().map(sentence -> escape(sentence).replace("{", "<code>")
                        .replace("}", "</code>")).toList();
        out.append("<p class=\"signature").append(look).append("\">").append(said.get(0))
                .append("</p>\n");
        for (String sentence : said.subList(1, said.size())) {
            out.append("<p class=\"advice\">").append(sentence).append("</p>\n");
        }
    }

    /** Returns the findings counted by severity, the severities with none left out. */
    private String counts(ValidationOutcome outcome) {
        int errors = 0;
        int warnings = 0;
        int notes = 0;
        for (ValidationOutcome.Finding finding : ReportContent.findings(outcome)) {
            if (finding.severity() == Severity.ERROR) {
                errors++;
            } else if (finding.severity() == Severity.WARNING) {
                warnings++;
            } else {
                notes++;
            }
        }
        List<String> parts = new ArrayList<>();
        count(parts, errors, ViewWord.ERROR, ViewWord.ERRORS);
        count(parts, warnings, ViewWord.WARNING, ViewWord.WARNINGS);
        count(parts, notes, ViewWord.NOTE, ViewWord.NOTES);
        return parts.isEmpty() ? ViewWord.NO_FINDINGS.in(language) : String.join(" · ", parts);
    }

    private void count(List<String> parts, int count, ViewWord one, ViewWord several) {
        if (count > 0) {
            parts.add((count == 1 ? one : several).in(language,
                    List.of(Integer.toString(count))));
        }
    }

    // ------------------------------------------------------------------- dead ends

    /** Returns the line a dead end opens with: what the file is, or the bound that was met. */
    private static String head(DeadEnd end, RenderLanguage language, boolean check) {
        return switch (end.kind()) {
            case NO_INVOICE -> ViewWord.NO_INVOICE.in(language);
            case NOT_ESTABLISHED -> ViewWord.NOT_ESTABLISHED.in(language);
            case SEVERAL -> ViewWord.SEVERAL.in(language);
            case UNSUPPORTED -> ViewWord.UNSUPPORTED.in(language);
            case ENCRYPTED -> ViewWord.ENCRYPTED.in(language);
            case NOT_READ -> ViewWord.NOT_READ.in(language);
            case LIMIT -> limit(end.limit(), language, check);
        };
    }

    /** Returns the one sentence that says what to do about a dead end, where there is one. */
    private static Optional<ViewWord> ask(DeadEnd.Kind kind) {
        return Optional.ofNullable(switch (kind) {
            case NO_INVOICE -> ViewWord.NO_INVOICE_ASK;
            case NOT_ESTABLISHED -> ViewWord.NOT_ESTABLISHED_ASK;
            case SEVERAL -> ViewWord.SEVERAL_ASK;
            case UNSUPPORTED -> ViewWord.UNSUPPORTED_ASK;
            case ENCRYPTED -> ViewWord.ENCRYPTED_ASK;
            case NOT_READ -> ViewWord.NOT_READ_ASK;
            case LIMIT -> null;
        });
    }

    /** Returns a bound that was met, as the fact a reader understands. */
    private static String limit(Limit limit, RenderLanguage language, boolean check) {
        return switch (limit.kind()) {
            case SIZE -> (check ? ViewWord.LIMIT_SIZE_CHECK : ViewWord.LIMIT_SIZE_VIEW)
                    .in(language);
            case TIME -> (check ? ViewWord.LIMIT_TIME_CHECK : ViewWord.LIMIT_TIME_VIEW)
                    .in(language);
            case PAGES -> ViewWord.LIMIT_PAGES.in(language);
        };
    }

    private void deadEnd() {
        DeadEnd end = content.deadEnd;
        DeadEndAnswer answer = content.deadEndAnswer;
        out.append("<section class=\"card state")
                .append(end.kind() == DeadEnd.Kind.LIMIT ? " limit" : "");
        if (answer != null) {
            // The headline and the icon of the badge, and the sentences of the answer: the
            // page says what the badge of the same file says.
            boolean german = language == RenderLanguage.GERMAN;
            out.append(" answer answer-").append(answer.kind()).append("\">\n")
                    .append("<p class=\"answer-head\">")
                    .append(AnswerIcon.inline(answer.kind(), 20)).append("<span>")
                    .append(escape(answer.headline().in(german))).append("</span></p>\n");
            // A PDF whose attachments were not classified, and a bound that was met, are
            // more than the answer can say: the page keeps what it knows, under the
            // headline of the answer.
            if (end.kind() == DeadEnd.Kind.NOT_ESTABLISHED
                    || end.kind() == DeadEnd.Kind.LIMIT) {
                out.append("<p>").append(escape(head(end, language, content.reportAsked)))
                        .append("</p>\n");
            } else {
                for (ValidationOutcome.Said sentence : answer.sentences()) {
                    out.append("<p>").append(escape(sentence.in(german))).append("</p>\n");
                }
            }
        } else {
            out.append("\">\n").append("<p class=\"state-head\">")
                    .append(escape(head(end, language, content.reportAsked))).append("</p>\n");
        }
        if (end.kind() == DeadEnd.Kind.SEVERAL) {
            candidates(end.candidates());
        }
        // The answer to a PDF with a password and to one with several invoices says itself
        // what to ask the sender.
        if (answer == null || end.kind() != DeadEnd.Kind.ENCRYPTED
                && end.kind() != DeadEnd.Kind.SEVERAL) {
            ask(end.kind()).ifPresent(sentence -> out.append("<p>")
                    .append(escape(sentence.in(language))).append("</p>\n"));
        }
        if (end.kind() == DeadEnd.Kind.LIMIT) {
            option(end.limit());
        }
        out.append("</section>\n");
    }

    /** Writes the option that raises a bound, as code on a line of its own. */
    private void option(Limit limit) {
        if (limit.option() != null) {
            out.append("<p><code>").append(escape(text(limit.option())))
                    .append("</code></p>\n");
        }
    }

    /** Writes the attachments that could each be the invoice, with the command that opens each. */
    private void candidates(List<Candidate> candidates) {
        out.append("<table class=\"candidates\">\n<tr><th>")
                .append(escape(ViewWord.COLUMN_POSITION.in(language))).append("</th><th>")
                .append(escape(ViewWord.COLUMN_NAME.in(language))).append("</th><th>")
                .append(escape(ViewWord.COLUMN_CONTENT.in(language)))
                .append("</th><th class=\"size\">")
                .append(escape(ViewWord.COLUMN_SIZE.in(language))).append("</th><th>")
                .append(escape(ViewWord.COLUMN_RELATIONSHIP.in(language))).append("</th><th>")
                .append(escape(ViewWord.COLUMN_OPEN_WITH.in(language))).append("</th></tr>\n");
        for (Candidate candidate : candidates) {
            out.append("<tr><td>").append(candidate.position()).append("</td><td>")
                    .append(escape(text(candidate.name()))).append("</td><td>")
                    .append(escape(kind(candidate))).append("</td><td class=\"size\">")
                    .append(escape(candidate.declaredSize().isPresent()
                            ? Formats.bytes(candidate.declaredSize().getAsLong(), language)
                            : ViewWord.ABSENT.in(language)))
                    .append("</td><td>")
                    .append(escape(candidate.relationship().map(ViewPage::text)
                            .orElse(ViewWord.ABSENT.in(language))))
                    .append("</td><td><code class=\"command\">")
                    .append(escape(text(candidate.command()))).append("</code></td></tr>\n");
        }
        out.append("</table>\n");
    }

    private String kind(Candidate candidate) {
        return switch (candidate.kind()) {
            case CII_INVOICE -> ViewWord.KIND_CII.in(language);
            case UBL_INVOICE -> ViewWord.KIND_UBL_INVOICE.in(language);
            case UBL_CREDIT_NOTE -> ViewWord.KIND_UBL_CREDIT_NOTE.in(language);
            case UNDETERMINED -> ViewWord.KIND_UNDETERMINED.in(language);
            case UNREADABLE -> ViewWord.KIND_UNREADABLE.in(language);
            case OTHER -> text(candidate.described());
        };
    }

    // ------------------------------------------------------------------- the tabs

    /** The tabs of the page, in the order they stand in. */
    private enum Tab {

        PDF("pdf"), INVOICE("invoice"), KOSIT("kosit"), REPORT("report");

        private final String id;

        Tab(String id) {
            this.id = id;
        }
    }

    /** Returns the tabs that have content, in their order. */
    private List<Tab> present() {
        List<Tab> tabs = new ArrayList<>();
        if (content.received != null) {
            tabs.add(Tab.PDF);
        }
        if (content.deadEnd == null && content.document != null && content.letter != null) {
            tabs.add(Tab.INVOICE);
        }
        if (content.deadEnd == null && content.kosit != null) {
            tabs.add(Tab.KOSIT);
        }
        if (content.outcome != null) {
            tabs.add(Tab.REPORT);
        }
        return tabs;
    }

    private String label(Tab tab) {
        return switch (tab) {
            case PDF -> ViewWord.TAB_PDF.in(language);
            case INVOICE -> ViewWord.TAB_INVOICE.in(language);
            case KOSIT -> ViewWord.TAB_KOSIT.in(language);
            case REPORT -> ReportWord.TITLE.in(language);
        };
    }

    /**
     * Writes the tabs: one radio button and its label per tab, the first checked, and a
     * pane per tab that the style sheet shows while its button is checked.
     */
    private void tabs() {
        List<Tab> tabs = present();
        if (tabs.isEmpty()) {
            return;
        }
        out.append("<main class=\"tabs\">\n");
        boolean first = true;
        for (Tab tab : tabs) {
            out.append("<input type=\"radio\" name=\"tab\" id=\"tab-").append(tab.id)
                    .append('"').append(first ? " checked" : "").append("><label for=\"tab-")
                    .append(tab.id).append("\">").append(escape(label(tab)))
                    .append("</label>\n");
            first = false;
        }
        for (Tab tab : tabs) {
            out.append("<section class=\"pane\" id=\"pane-").append(tab.id)
                    .append("\" aria-label=\"").append(escape(label(tab))).append("\">\n");
            switch (tab) {
                case PDF -> pdf();
                case INVOICE -> invoice();
                case KOSIT -> kosit();
                case REPORT -> report();
            }
            out.append("</section>\n");
        }
        out.append("</main>\n");
    }

    /**
     * Writes that the account of the invoice or an amount to pay was not compared with the
     * pages, as the information it is: a letterhead that is a picture is no reason to be
     * alarmed.
     */
    private void open() {
        if (content.pages != null) {
            ReportContent.open(content.pages, language).ifPresent(what ->
                    out.append("<p class=\"open\">").append(escape(
                            ViewWord.OPEN.in(language, List.of(what))))
                            .append("</p>\n"));
        }
    }

    /**
     * Writes the pages of the received PDF: the copy that marks the values of the invoice, with
     * the list of them beside it, or the copy without marks. The frame never shows the file
     * itself, which may run a script or carry a link over its page; the file is offered for
     * download.
     */
    private void pdf() {
        String received = "received/" + content.received;
        String sheet = content.marked != null ? content.marked : content.copy;
        if (content.pages == null) {
            sheet(sheet, received);
            return;
        }
        out.append("<div class=\"pages\">\n<div class=\"values\">\n<h2>")
                .append(escape(ReportWord.PAGES.in(language))).append("</h2>\n");
        Optional<String> notCompared = ReportContent.notCompared(content.pages, language);
        if (notCompared.isPresent()) {
            out.append("<p>").append(escape(notCompared.orElseThrow())).append("</p>\n");
        } else {
            out.append("<dl>\n");
            ReportContent.pages(content.pages, language).forEach(this::value);
            out.append("</dl>\n");
        }
        if (content.marked != null && content.copy != null) {
            out.append("<p><a href=\"").append(href(content.copy))
                    .append("\" target=\"_blank\" rel=\"noopener\">")
                    .append(escape(ViewWord.WITHOUT_MARKS.in(language))).append("</a></p>\n");
        } else if (content.notMarked) {
            out.append("<p class=\"note\">").append(escape(ViewWord.NOT_MARKED.in(language)))
                    .append("</p>\n");
        }
        out.append("</div>\n<div class=\"sheet\">\n");
        sheet(sheet, received);
        out.append("</div>\n</div>\n");
    }

    /**
     * Writes the frame of a copy of the pages and the link that downloads the received file;
     * where there is no copy, one sentence in the place of the frame.
     */
    private void sheet(String copy, String received) {
        if (copy == null) {
            out.append("<p>").append(escape(ViewWord.NO_COPY.in(language))).append("</p>\n");
        } else if (content.valuesNotDrawn && copy.equals(content.copy)) {
            out.append("<p class=\"note\">").append(escape(ViewWord.VALUES_NOT_DRAWN
                    .in(language))).append("</p>\n");
        }
        // A browser that does not download a file of a page opened from the disk opens it:
        // then in a tab of its own, so that this page stays where it is.
        out.append("<p><a href=\"").append(href(received))
                .append("\" download target=\"_blank\" rel=\"noopener noreferrer\">")
                .append(escape(ViewWord.RECEIVED_FILE.in(language))).append("</a></p>\n");
        if (copy != null) {
            frame(copy, label(Tab.PDF), false);
        }
    }

    /** Writes one value of the list: what it is, what it says, and where it is on the pages. */
    private void value(ReportContent.PageLine line) {
        String on = line.onPages(language);
        out.append(switch (line.state()) {
            case MATCH -> "<div class=\"found\">";
            case MISMATCH -> line.minor() ? "<div class=\"minor\">" : "<div class=\"missing\">";
            case NOT_COMPARED -> "<div class=\"open\">";
        }).append("<dt>").append(escape(line.label())).append("</dt><dd>")
                .append(escape(line.value())).append("</dd><dd class=\"on\">")
                .append(escape(on.isEmpty() ? line.result()
                        : Character.toUpperCase(on.charAt(0)) + on.substring(1)))
                .append("</dd>");
        if (!line.also().isEmpty()) {
            out.append("<dd class=\"also\">").append(escape(line.also())).append("</dd>");
        }
        out.append("</div>\n");
    }

    private void frame(String file, String title, boolean sandboxed) {
        out.append("<iframe").append(sandboxed ? " sandbox=\"allow-scripts\"" : "")
                .append(" src=\"").append(href(file)).append("\" title=\"")
                .append(escape(title)).append("\"></iframe>\n");
    }

    /** Writes the letter, or why there is none. */
    private void invoice() {
        Letter letter = content.letter;
        if (letter.file().isPresent()) {
            out.append("<p class=\"caption\">").append(escape(ViewWord.CAPTION_INVOICE
                    .in(language))).append("</p>\n");
            frame(letter.file().get(), label(Tab.INVOICE), false);
        } else if (letter.limit().isPresent()) {
            out.append("<p>").append(escape(limit(letter.limit().get(), language,
                    content.reportAsked))).append("</p>\n");
            option(letter.limit().get());
        } else {
            out.append("<p>").append(escape(ViewWord.NOT_RENDERED.in(language)))
                    .append("</p>\n");
        }
    }

    /**
     * Writes the KoSIT visualization in a sandboxed frame: its script runs for its own tabs,
     * in an origin of its own, and reaches nothing of the page.
     */
    private void kosit() {
        if (!content.exportNotes.isEmpty()) {
            out.append("<p class=\"caption\">").append(escape(ViewWord.KOSIT_INCOMPLETE
                    .in(language))).append("</p>\n");
        }
        frame(content.kosit, label(Tab.KOSIT), true);
    }

    /** Writes the report: its one link, the verdict in the page's words, and its sections. */
    private void report() {
        out.append("<div class=\"report\">\n");
        if (content.reportPdf != null) {
            out.append("<p class=\"save\"><a href=\"").append(href(content.reportPdf))
                    .append("\" download>").append(escape(ViewWord.SAVE_PDF.in(language)))
                    .append("</a></p>\n");
        }
        ReportOptions options = ReportOptions.defaults().withLanguage(language);
        ReportHtml.card(out, content.outcome, options, token -> word(token, language));
        ReportHtml.sections(out, content.outcome, options, REPORT_LEVEL);
        out.append("</div>\n");
    }

    private void footer() {
        out.append("<footer>\n<p>").append(escape(ViewWord.FOLDER.in(language)))
                .append(" <span>").append(escape(text(content.directory))).append("</span> · ")
                .append(escape(text(content.tool))).append("</p>\n</footer>\n");
    }

    // ------------------------------------------------------------------- helpers

    /** Returns a text of the run or of the document as the page may show it. */
    private static String text(String value) {
        return ReportContent.plain(value);
    }

    private static String escape(String text) {
        return ReportHtml.escape(text);
    }

    /**
     * Returns a relative reference to a file of the page's directory: each segment of the
     * path percent-encoded in UTF-8, every byte but the unreserved characters of RFC 3986,
     * so that a name with a space, a {@code #}, a {@code %} or an umlaut names that file and
     * nothing else.
     *
     * @param path the path relative to the page, segments separated by {@code /}
     * @return the reference, safe in an attribute
     */
    static String href(String path) {
        StringBuilder encoded = new StringBuilder();
        for (byte b : path.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            boolean unreserved = c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z'
                    || c >= '0' && c <= '9' || c == '-' || c == '.' || c == '_' || c == '~'
                    || c == '/';
            if (unreserved) {
                encoded.append((char) c);
            } else {
                encoded.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 0xf, 16)));
            }
        }
        return encoded.toString();
    }

    // ------------------------------------------------------------------- the facts

    /** The facts of the header, read from the document and written as the letter writes them. */
    private static final class Facts {

        private final SemanticDocument document;
        private final Registry registry;
        private final RenderLanguage language;

        Facts(SemanticDocument document, Registry registry, RenderLanguage language) {
            this.document = document;
            this.registry = registry;
            this.language = language;
        }

        /** Returns the type of the document by name, where it is not a plain invoice. */
        Optional<String> kind() {
            String code = content("/BT-3");
            if (code.isEmpty() || "380".equals(code)) {
                return Optional.empty();
            }
            return Optional.of(codeList("BT-3").flatMap(DisplayNames.CodeList::of)
                    .flatMap(list -> DisplayNames.of(list, code, language))
                    .orElse(code));
        }

        /** Returns who the invoice is from and to whom it goes. */
        String parties() {
            return orAbsent(content("/BG-4/BT-27")) + " → " + orAbsent(content("/BG-7/BT-44"));
        }

        String number() {
            return content("/BT-1");
        }

        String date() {
            return formatted("/BT-2", SemanticType.DATE);
        }

        /** Returns the amount the invoice closes with, the currency of the document behind it. */
        String due() {
            String amount = formatted("/BG-22/BT-115", SemanticType.AMOUNT);
            if (amount.isEmpty()) {
                return "";
            }
            String currency = content("/BT-5");
            return currency.isEmpty() ? amount : amount + " " + currency;
        }

        /** Tells whether the document is a credit note, as the letter tells it. */
        boolean creditNote() {
            return LetterLayout.CREDIT_NOTES.contains(content("/BT-3"));
        }

        private String content(String path) {
            return document.value(SemanticPath.of(path)).map(SemanticValue::content)
                    .map(ReportContent::plain).map(Characters::oneLine).orElse("");
        }

        private String formatted(String path, SemanticType type) {
            String value = content(path);
            return value.isEmpty() ? "" : Formats.value(type, value, language);
        }

        private Optional<String> codeList(String termId) {
            return registry == null ? Optional.empty()
                    : registry.term(termId).flatMap(Term::codeList);
        }

        private String orAbsent(String value) {
            return value.isEmpty() ? ViewWord.ABSENT.in(language) : value;
        }
    }

    // ------------------------------------------------------------------- the content

    /**
     * Why a page shows no invoice: the run reached a dead end before a document was built.
     *
     * @param kind       which dead end
     * @param candidates the attachments that could each be the invoice, for
     *                   {@link Kind#SEVERAL}; empty for every other kind
     * @param limit      the bound that was met, for {@link Kind#LIMIT}; {@code null} for
     *                   every other kind
     */
    public record DeadEnd(Kind kind, List<Candidate> candidates, Limit limit) {

        /**
         * Checks the parts and copies the list.
         *
         * @param kind       which dead end
         * @param candidates the attachments, for {@link Kind#SEVERAL}
         * @param limit      the bound, for {@link Kind#LIMIT}
         */
        public DeadEnd {
            Objects.requireNonNull(kind, "kind");
            candidates = List.copyOf(candidates);
            if ((kind == Kind.LIMIT) != (limit != null)) {
                throw new IllegalArgumentException("a limit, and only a limit, names its bound");
            }
        }

        /**
         * Returns a dead end that says no more than which it is.
         *
         * @param kind which dead end, neither {@link Kind#SEVERAL} nor {@link Kind#LIMIT}
         * @return the dead end
         */
        public static DeadEnd of(Kind kind) {
            return new DeadEnd(kind, List.of(), null);
        }

        /**
         * Returns the dead end of several candidates.
         *
         * @param candidates the attachments that could each be the invoice
         * @return the dead end
         */
        public static DeadEnd several(List<Candidate> candidates) {
            return new DeadEnd(Kind.SEVERAL, candidates, null);
        }

        /**
         * Returns the dead end of a bound that was met.
         *
         * @param limit the bound
         * @return the dead end
         */
        public static DeadEnd limit(Limit limit) {
            return new DeadEnd(Kind.LIMIT, List.of(), limit);
        }

        /** The dead ends of a run. */
        public enum Kind {

            /** A PDF without an electronic invoice. */
            NO_INVOICE,

            /** A PDF whose attachments were not classified, so nothing was established. */
            NOT_ESTABLISHED,

            /** A PDF with several attachments that could each be the invoice. */
            SEVERAL,

            /** A ZUGFeRD 1.0 invoice. */
            UNSUPPORTED,

            /** An encrypted PDF. */
            ENCRYPTED,

            /** A file that was not read. */
            NOT_READ,

            /** A limit of the run. */
            LIMIT
        }
    }

    /**
     * The answer for the person who received a file that leads nowhere: the headline and the
     * icon of its badge and its sentences. A page that carries it says what the badge of the
     * same file says.
     *
     * @param kind      the token of the kind of answer, which names its icon
     * @param headline  the headline of the answer
     * @param sentences the sentences of the answer, in their order
     */
    public record DeadEndAnswer(String kind, ValidationOutcome.Said headline,
                                List<ValidationOutcome.Said> sentences) {

        /**
         * Checks the parts and copies the list.
         *
         * @param kind      the token of the kind of answer, which names its icon
         * @param headline  the headline of the answer
         * @param sentences the sentences of the answer, in their order
         */
        public DeadEndAnswer {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(headline, "headline");
            sentences = List.copyOf(sentences);
        }
    }

    /**
     * A bound of the run that was met: what kind of bound, in the terms a reader has for it,
     * and the option that raises it.
     *
     * @param kind   what the bound is about
     * @param option the option that raises it, or {@code null} where none does
     */
    public record Limit(Kind kind, String option) {

        /**
         * Checks the kind.
         *
         * @param kind   what the bound is about
         * @param option the option that raises it, or {@code null}
         */
        public Limit {
            Objects.requireNonNull(kind, "kind");
        }

        /** What a bound is about. */
        public enum Kind {

            /** The size of the file or of what was read out of it. */
            SIZE,

            /** The time the run was given. */
            TIME,

            /** The pages of the letter. */
            PAGES
        }
    }

    /**
     * One attachment of a PDF that could be the invoice.
     *
     * @param position     its position among the attachments, counted from one
     * @param name         its name, as the container names it
     * @param kind         what its bytes were classified as
     * @param described    what the reader calls it, for {@link Kind#OTHER}
     * @param declaredSize the size the container declares for it, where it declares one
     * @param relationship its {@code AFRelationship}, where it has one
     * @param command      the command line that opens it
     */
    public record Candidate(int position, String name, Kind kind, String described,
                            OptionalLong declaredSize, Optional<String> relationship,
                            String command) {

        /**
         * Checks the parts.
         *
         * @param position     its position among the attachments
         * @param name         its name
         * @param kind         what its bytes were classified as
         * @param described    what the reader calls it
         * @param declaredSize the size the container declares
         * @param relationship its {@code AFRelationship}
         * @param command      the command line that opens it
         */
        public Candidate {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(described, "described");
            Objects.requireNonNull(declaredSize, "declaredSize");
            Objects.requireNonNull(relationship, "relationship");
            Objects.requireNonNull(command, "command");
        }

        /** What the bytes of an attachment were classified as. */
        public enum Kind {

            /** A cross industry invoice. */
            CII_INVOICE,

            /** A UBL invoice. */
            UBL_INVOICE,

            /** A UBL credit note. */
            UBL_CREDIT_NOTE,

            /** XML whose root element lies beyond the bytes it was classified by. */
            UNDETERMINED,

            /** Filtered with something the reader does not decode. */
            UNREADABLE,

            /** Anything else, named as the reader names it. */
            OTHER
        }
    }

    /**
     * The letter of the invoice tab: the file that was written, the bound the rendering met,
     * or neither, where the invoice could not be rendered.
     *
     * @param file  the file name of the letter, relative to the page
     * @param limit the bound the rendering met
     */
    public record Letter(Optional<String> file, Optional<Limit> limit) {

        /**
         * Checks that at most one of the two is present.
         *
         * @param file  the file name of the letter
         * @param limit the bound
         */
        public Letter {
            Objects.requireNonNull(file, "file");
            Objects.requireNonNull(limit, "limit");
            if (file.isPresent() && limit.isPresent()) {
                throw new IllegalArgumentException("a letter is a file or a limit, not both");
            }
        }

        /**
         * Returns the letter that was written.
         *
         * @param file its file name, relative to the page
         * @return the letter
         */
        public static Letter written(String file) {
            return new Letter(Optional.of(file), Optional.empty());
        }

        /**
         * Returns the letter that could not be rendered.
         *
         * @return the letter
         */
        public static Letter refused() {
            return new Letter(Optional.empty(), Optional.empty());
        }

        /**
         * Returns the letter that met a bound.
         *
         * @param limit the bound
         * @return the letter
         */
        public static Letter limited(Limit limit) {
            return new Letter(Optional.empty(), Optional.of(limit));
        }
    }

    /**
     * What the check of the domain signature came to, in the terms of a reader.
     *
     * @param kind   which case it is
     * @param signer the domain the signature names; present for {@link Kind#SIGNED},
     *               {@link Kind#KEY_UNKNOWN}, {@link Kind#KEY_NOT_VALID} and
     *               {@link Kind#BY_ANOTHER}
     * @param seller for {@link Kind#MISSING} and {@link Kind#BY_ANOTHER} the domain that says it
     *               signs every invoice; for {@link Kind#SIGNED} the domains of the seller's
     *               e-mail addresses the signer does not speak for, for {@link Kind#UNSIGNED} all
     *               of them
     * @param pdf    whether the invoice was taken out of a PDF, whose pages the signature is
     *               not about
     */
    public record Signature(Kind kind, Optional<String> signer, Optional<String> seller,
                            boolean pdf) {

        /**
         * Checks that every domain a sentence about the case names is there.
         *
         * @param kind   which case it is
         * @param signer the domain the signature names
         * @param seller the domain of the seller
         * @param pdf    whether the invoice was taken out of a PDF
         */
        public Signature {
            Objects.requireNonNull(kind, "kind");
            boolean needsSigner = switch (kind) {
                case SIGNED, KEY_UNKNOWN, KEY_NOT_VALID, BY_ANOTHER -> true;
                default -> false;
            };
            boolean needsSeller = kind == Kind.MISSING || kind == Kind.BY_ANOTHER;
            if (needsSigner && signer.isEmpty() || needsSeller && seller.isEmpty()) {
                throw new IllegalArgumentException(kind + " names a domain, and there is none");
            }
        }

        /** The cases a reader is told apart. */
        public enum Kind {

            /** A domain signed it, and it is unchanged. */
            SIGNED,

            /** The signature and the file do not fit. */
            BROKEN,

            /** The domain does not publish the key. */
            KEY_UNKNOWN,

            /** The key does not count, or did not on the day of signing. */
            KEY_NOT_VALID,

            /** Not signed, and the seller's domain says that it signs every invoice. */
            MISSING,

            /** The same, and another domain signed it. */
            BY_ANOTHER,

            /** Not signed, and nothing says that it should be. */
            UNSIGNED,

            /** The DNS gave no answer. */
            NO_ANSWER,

            /** Not checked, because an address of the seller cannot be read as one. */
            ADDRESS_UNREADABLE,

            /** Not checked for another reason. */
            NOT_CHECKED;

            /** Tells whether something is wrong. */
            boolean doubt() {
                return switch (this) {
                    case BROKEN, KEY_UNKNOWN, KEY_NOT_VALID, MISSING, BY_ANOTHER -> true;
                    case SIGNED, UNSIGNED, NO_ANSWER, ADDRESS_UNREADABLE, NOT_CHECKED -> false;
                };
            }

            /** Tells whether the question stayed open. */
            boolean open() {
                return switch (this) {
                    case NO_ANSWER, ADDRESS_UNREADABLE, NOT_CHECKED -> true;
                    default -> false;
                };
            }

            /**
             * Tells whether a reader should ask the sender before paying. A question that
             * stayed open is one a forger can have kept open; where the DNS did not answer, the
             * page has words of its own.
             */
            boolean asks() {
                return doubt() || open() && this != NO_ANSWER;
            }
        }
    }

    /**
     * What a run of {@code esj view} came to, and the files it wrote beside the page: the
     * one input of {@link #html(Content)}. Every file name is relative to the page; what is
     * left unset is not on the page.
     */
    public static final class Content {

        private final RenderLanguage language;
        private final String fileName;
        private final String directory;
        private final String tool;
        private String received;
        private PageComparison pages;
        private String marked;
        private boolean notMarked;
        private String copy;
        private boolean valuesNotDrawn;
        private String notEn16931;
        private SemanticDocument document;
        private Registry registry;
        private ValidationOutcome outcome;
        private boolean reportAsked;
        private String reportPdf;
        private Letter letter;
        private String kosit;
        private List<String> exportNotes = List.of();
        private DeadEnd deadEnd;
        private DeadEndAnswer deadEndAnswer;
        private Signature signature;

        /**
         * Starts the content of a page.
         *
         * @param language  the language of the page, of its words and of the values
         * @param fileName  the name of the input file, the heading of the page
         * @param directory the absolute directory the page and its files lie in
         * @param tool      the tool that wrote it, {@code esj} and its version
         */
        public Content(RenderLanguage language, String fileName, String directory,
                       String tool) {
            this.language = Objects.requireNonNull(language, "language");
            this.fileName = Objects.requireNonNull(fileName, "fileName");
            this.directory = Objects.requireNonNull(directory, "directory");
            this.tool = Objects.requireNonNull(tool, "tool");
        }

        /**
         * Names the copy of the received PDF, in {@code received/} beside the page.
         *
         * @param name its file name
         * @return this content
         */
        public Content received(String name) {
            this.received = Objects.requireNonNull(name, "name");
            return this;
        }

        /**
         * Names the copy of the pages of the received PDF without marks, beside the page: what
         * the PDF tab shows where there is no marked copy. Without one, the tab shows no PDF.
         *
         * @param name           its file name
         * @param valuesNotDrawn whether the copy leaves out values of form fields that the file
         *                       leaves to the viewer to draw
         * @return this content
         */
        public Content copy(String name, boolean valuesNotDrawn) {
            this.copy = Objects.requireNonNull(name, "name");
            this.valuesNotDrawn = valuesNotDrawn;
            return this;
        }

        /**
         * Gives where the values of the invoice stand on the pages of the received PDF, and
         * the copy of the pages that marks them.
         *
         * @param value the comparison
         * @param copy  the file name of the marked copy, or {@code null} where the page shows
         *              the copy without marks
         * @return this content
         */
        public Content pages(PageComparison value, String copy) {
            this.pages = Objects.requireNonNull(value, "value");
            this.marked = copy;
            return this;
        }

        /**
         * Takes back what was said about the pages, so that the page shows the copy without
         * marks as it would without the comparison.
         *
         * @return this content
         */
        public Content withoutPages() {
            this.pages = null;
            this.marked = null;
            this.notMarked = false;
            this.outcome = outcome == null ? null : outcome.withoutPages();
            return this;
        }

        /**
         * Notes that the places could not be marked, so that the page says why the PDF beside
         * the list of them shows none.
         *
         * @return this content
         */
        public Content notMarked() {
            this.notMarked = true;
            return this;
        }

        /**
         * Says that the profile of the container is not an EN 16931 invoice.
         *
         * @param conformanceLevel the level the container names
         * @return this content
         */
        public Content notEn16931(String conformanceLevel) {
            this.notEn16931 = Objects.requireNonNull(conformanceLevel, "conformanceLevel");
            return this;
        }

        /**
         * Gives the document the facts of the header are read from.
         *
         * @param value the document
         * @param terms the registry of its edition, which names its codes; {@code null}
         *              where this build carries none
         * @return this content
         */
        public Content document(SemanticDocument value, Registry terms) {
            this.document = Objects.requireNonNull(value, "value");
            this.registry = terms;
            return this;
        }

        /**
         * Gives the report of the run that validated the invoice, and the PDF it was
         * written to.
         *
         * @param value the outcome
         * @param pdf   the file name of its PDF form, or {@code null} where none was written
         * @return this content
         */
        public Content report(ValidationOutcome value, String pdf) {
            this.outcome = Objects.requireNonNull(value, "value");
            this.reportPdf = pdf;
            return this;
        }

        /**
         * Records that the run was asked to check the invoice, which is what a bound that was
         * met is a bound of.
         *
         * @return this content
         */
        public Content reportAsked() {
            this.reportAsked = true;
            return this;
        }

        /**
         * Gives the letter of the invoice tab.
         *
         * @param value the letter, its limit, or that there is none
         * @return this content
         */
        public Content letter(Letter value) {
            this.letter = Objects.requireNonNull(value, "value");
            return this;
        }

        /**
         * Names the KoSIT visualization, with what did not reach it.
         *
         * @param file  its file name
         * @param notes the values of the document it has no place for, as the export wrote them
         * @return this content
         */
        public Content kosit(String file, List<String> notes) {
            this.kosit = Objects.requireNonNull(file, "file");
            this.exportNotes = List.copyOf(notes);
            return this;
        }

        /**
         * Gives what the check of the signature came to, for a run that was asked for one.
         *
         * @param value what it came to
         * @return this content
         */
        public Content signature(Signature value) {
            this.signature = Objects.requireNonNull(value, "value");
            return this;
        }

        /**
         * Makes the page a dead end.
         *
         * @param value which
         * @return this content
         */
        public Content deadEnd(DeadEnd value) {
            this.deadEnd = Objects.requireNonNull(value, "value");
            return this;
        }

        /**
         * Gives a dead end the answer for the person who received the file, in place of the
         * line that says what the file is.
         *
         * @param value the answer
         * @return this content
         */
        public Content deadEndAnswer(DeadEndAnswer value) {
            this.deadEndAnswer = Objects.requireNonNull(value, "value");
            return this;
        }

        /** Refuses a content that has a document and no letter for it. */
        private void check() {
            if (deadEnd == null && document != null && letter == null) {
                throw new IllegalStateException("a page with an invoice shows its letter, or"
                        + " says why there is none");
            }
        }
    }
}

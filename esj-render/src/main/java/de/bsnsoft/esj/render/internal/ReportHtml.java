package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.internal.report.AnswerIcon;
import de.bsnsoft.esj.internal.report.PageComparison;
import de.bsnsoft.esj.internal.report.Text;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.render.RenderLanguage;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The validation report as one HTML page.
 *
 * <p>One file and nothing beside it. The style sheet is inline, there is no script, no
 * font, no image and no link to anything that would have to be fetched, so the page opens
 * from a directory, from an attachment and from a cold archive years from now. That is
 * what a proof about an invoice has to survive.
 *
 * <h2>The invoice stands in a frame of its own</h2>
 *
 * <p>The rendered invoice is the page {@link HtmlRenderer} produces, and that page is a
 * whole HTML document with a style sheet of its own — one that styles {@code html},
 * {@code body} and {@code *}. Pasting its body into this one would let it decide what the
 * report around it looks like, and a newer release of the vendored stylesheet would decide
 * it differently. So it goes into an {@code <iframe srcdoc="…">}: the file stays one file,
 * the two style sheets cannot reach each other, and nothing is fetched when the page is
 * opened.
 *
 * <p>The frame is sandboxed with {@code allow-scripts} and without
 * {@code allow-same-origin}. The vendored visualization needs its script to show four of
 * its five tabs, so a frame that ran nothing would hide most of the invoice; a frame
 * without {@code allow-same-origin} runs it in an origin of its own, where it can reach
 * neither this page nor anything the reader is signed in to. The two scripts in there are
 * the ones the stylesheet inlines and no others, whatever the invoice says — which is what
 * {@code UntrustedContentTest} is about.
 *
 * <p>What a frame costs is printing: a browser prints the box the frame occupies and not
 * the document inside it, so a printed page carries the report in full and the invoice
 * only as far as the frame shows it. The PDF form of the report is the one that prints the
 * invoice, as pages. The sentence under the heading of the invoice says so on the page
 * itself, so that the reader who would be cut short is the reader who is told;
 * {@code docs/cli.md}, "The report", is where it is written down.
 *
 * <h2>Untrusted content</h2>
 *
 * <p>Everything that came out of the run — the name of the input, a message of a rule set,
 * the place it names — is content of a document somebody else wrote or of a command line
 * somebody else typed. Every one of them goes through {@link #escape(String)} before it
 * reaches the page, so a {@code <script>} inside an invoice text is five characters a
 * reader sees. {@link ReportContent} takes the characters that direct the reading order
 * out first, so a line cannot be made to read differently from the finding it stands for.
 */
final class ReportHtml {

    /**
     * The style sheet of the report, inline because the page carries no second file.
     *
     * <p>{@link ViewPage} writes it into its own page unchanged, before the rules of its own,
     * so that the sections of a report look the same in both and a change here is a change
     * to both.
     */
    static final String STYLE = """
            :root {
              --ink: #16191d; --soft: #5b6470; --rule: #d7dce2; --panel: #f6f8fa;
              --ok: #1f7a4d; --bad: #b3261e; --warn: #8a5a00; --none: #5b6470;
            }
            * { box-sizing: border-box; }
            body {
              margin: 0; padding: 2rem 1rem; background: #fff; color: var(--ink);
              font: 15px/1.5 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
            }
            main { max-width: 60rem; margin: 0 auto; }
            h1 { font-size: 1.4rem; margin: 0 0 1.2rem; }
            h2 { font-size: 1.05rem; margin: 2rem 0 .6rem; }
            h3 { font-size: .95rem; margin: 1.2rem 0 .4rem; color: var(--soft); }
            .card { border: 1px solid var(--rule); border-radius: 6px; padding: 1rem 1.2rem; }
            .verdict { display: flex; align-items: baseline; gap: .8rem; flex-wrap: wrap; }
            .verdict b { font-size: 1.5rem; letter-spacing: .04em; }
            .verdict-VALID b { color: var(--ok); }
            .verdict-INVALID b { color: var(--bad); }
            .verdict-INDETERMINATE b { color: var(--warn); }
            .verdict-NONE b { color: var(--none); }
            .verdict span { color: var(--soft); }
            .subjects { margin: .4rem 0 0; }
            .subjects span { color: var(--soft); }
            dl { display: grid; grid-template-columns: max-content 1fr; gap: .25rem .9rem;
                 margin: 1rem 0 0; }
            dt { color: var(--soft); }
            dd { margin: 0; overflow-wrap: anywhere; }
            table { border-collapse: collapse; width: 100%; }
            th, td { text-align: left; padding: .3rem .6rem .3rem 0;
                     border-bottom: 1px solid var(--rule); vertical-align: top; }
            tr.block th { background: var(--panel); padding-left: .6rem; }
            td.status { width: 40%; }
            .finding { border-left: 3px solid var(--rule); padding: .1rem 0 .1rem .8rem;
                       margin: .8rem 0; break-inside: avoid; }
            .finding-error { border-left-color: var(--bad); }
            .finding-warning { border-left-color: var(--warn); }
            .finding-head { font-weight: 600; margin: 0; }
            .finding-where, .mono { font-family: ui-monospace, SFMono-Regular, Menlo,
                                    Consolas, monospace; font-size: .85em; }
            .finding-where { color: var(--soft); margin: .15rem 0; overflow-wrap: anywhere; }
            .finding-message { margin: .15rem 0; overflow-wrap: anywhere; }
            .note { color: var(--soft); margin: .2rem 0 .8rem; }
            ul { margin: .2rem 0; padding-left: 1.2rem; }
            iframe { width: 100%; height: 1400px; border: 1px solid var(--rule);
                     border-radius: 6px; background: #fff; }
            @media print {
              body { padding: 0; font-size: 11pt; }
              .card, .finding, section { break-inside: avoid; }
              iframe { height: 24cm; page-break-before: always; }
            }
            """;

    /**
     * The rules of the answer for the person who received the invoice, written after
     * {@link #STYLE} only where the outcome carries one, so that a report without it keeps
     * its bytes.
     */
    static final String ANSWER_STYLE = """
            .answer { margin-top: 1rem; }
            .answer-head { display: flex; align-items: center; gap: .5rem; margin: 0;
                           font-size: 1.2rem; font-weight: 700; }
            .answer-clear .answer-head { color: var(--ok); }
            .answer-review .answer-head { color: var(--warn); }
            .answer-correction .answer-head, .answer-do-not-pay .answer-head {
              color: var(--bad); }
            .answer-no-invoice .answer-head, .answer-partial .answer-head { color: var(--none); }
            .answer-icon { flex: none; }
            .answer ol, .points ol { margin: .6rem 0 0; padding-left: 1.4rem; }
            .answer li, .points li { margin: .25rem 0; }
            .answer li b, .points li b { display: block; }
            .points details { margin-top: .4rem; }
            .points summary { cursor: pointer; color: var(--soft); }
            .remarks { margin-top: .6rem; color: var(--soft); font-size: .9rem; }
            .remarks p { margin: .2rem 0; }
            .remarks .remarks-head { font-weight: 600; }
            .remarks ul { margin: .2rem 0 0; padding-left: 1.2rem; }
            .remarks li { margin: .15rem 0; }
            """;

    /**
     * More points than this, and a person reads the first {@link #READ} and the rest stands
     * folded under them. The same numbers order the points in {@code esj-check}.
     */
    static final int MANY = 5;

    /** The points a person reads of an answer with more than {@link #MANY}. */
    static final int READ = 3;

    /** The heading level of the sections of the report page, under its one h1. */
    private static final int REPORT_LEVEL = 2;

    private final ValidationOutcome outcome;
    private final ReportOptions options;
    private final RenderLanguage language;
    private final StringBuilder out;
    private final int level;

    private ReportHtml(ValidationOutcome outcome, ReportOptions options, StringBuilder out,
                       int level) {
        this.outcome = outcome;
        this.options = options;
        this.language = options.language();
        this.out = out;
        this.level = level;
    }

    /**
     * Writes a report as one HTML page.
     *
     * @param outcome what the run came to
     * @param options the language, and the moment the caller passed
     * @param invoice what this report says about the invoice: the rendering for the
     *                frame, or why there is none
     * @return the page
     */
    static String of(ValidationOutcome outcome, ReportOptions options,
                     ReportInvoice invoice) {
        ReportHtml page = new ReportHtml(outcome, options, new StringBuilder(), REPORT_LEVEL);
        page.write(invoice);
        return page.out.toString();
    }

    /**
     * Writes the verdict card of a report into another page: the word and its detail, the
     * verdicts of the subjects and the scope of the verdict — the card of {@link #of}
     * without the identity, which that page writes in a section of its own
     * ({@link #sections}), and with every verdict word written as that page writes it.
     *
     * @param out     where the card is written
     * @param outcome what the run came to
     * @param options the language of the report
     * @param words   what a verdict word is written as on that page
     */
    static void card(StringBuilder out, ValidationOutcome outcome, ReportOptions options,
                     UnaryOperator<String> words) {
        new ReportHtml(outcome, options, out, REPORT_LEVEL).verdict(false, words);
    }

    /**
     * Writes the sections of a report into another page, one heading level below that
     * page's own: the identity of what was judged, the check table, the findings and what
     * was done to the bytes before they were read, with the bounds and the cuts of the
     * report page. The rendered invoice is not among them; the page that takes the sections
     * shows the invoice in a view of its own.
     *
     * @param out     where the sections are written
     * @param outcome what the run came to
     * @param options the language of the report, and the moment the caller passed
     * @param level   the heading level of the sections; their blocks are one below it
     */
    static void sections(StringBuilder out, ValidationOutcome outcome, ReportOptions options,
                         int level) {
        ReportHtml sections = new ReportHtml(outcome, options, out, level);
        sections.heading(ReportWord.IDENTITY.in(options.language()));
        sections.identity();
        sections.out.append("</section>\n");
        sections.checks();
        sections.pages();
        sections.findings();
        sections.provenance();
    }

    private void write(ReportInvoice invoice) {
        String title = ReportWord.TITLE.in(language) + " — "
                + ReportContent.cut(ReportContent.plain(outcome.identity().input()), language);
        out.append("<!DOCTYPE html>\n<html lang=\"").append(language.code())
                .append("\">\n<head>\n<meta charset=\"UTF-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width,")
                .append(" initial-scale=1\">\n<title>").append(escape(title))
                .append("</title>\n<style>\n").append(STYLE)
                .append(outcome.answer().isPresent() ? ANSWER_STYLE : "")
                .append("</style>\n</head>\n")
                .append("<body>\n<main>\n<h1>").append(escape(ReportWord.TITLE.in(language)))
                .append("</h1>\n");
        verdict(true, UnaryOperator.identity());
        answer(out, outcome, language);
        checks();
        pages();
        findings();
        provenance();
        invoice(invoice);
        out.append("</main>\n</body>\n</html>\n");
    }

    /**
     * Writes the card a reader looks at first: the verdict, and what was judged.
     *
     * @param identity whether the identity of what was judged is part of the card, as it is
     *                 on the report page
     * @param words    what a verdict word is written as: itself on the report page
     */
    private void verdict(boolean identity, UnaryOperator<String> words) {
        String word = words.apply(ReportContent.verdict(outcome));
        String kind = outcome.verdict().map(Enum::name).orElse("NONE");
        out.append("<section class=\"card\">\n<p class=\"verdict verdict-").append(kind)
                .append("\"><span>").append(escape(ReportWord.VERDICT.in(language)))
                .append("</span> <b>").append(escape(word)).append("</b>");
        outcome.detail().ifPresent(detail -> out.append(" <span>")
                .append(escape(ReportContent.resolve(detail, language))).append("</span>"));
        out.append("</p>\n");
        subjects(words);
        out.append("<p class=\"note\">").append(escape(ReportWord.SCOPE.in(language)))
                .append("</p>\n");
        if (identity) {
            identity();
        }
        out.append("</section>\n");
    }

    /**
     * Writes the answer for the person who received the invoice, where the run made one:
     * its icon, its headline and its points, in the language of the report.
     *
     * @param out      where the card is written
     * @param outcome  what the run came to
     * @param language the language
     */
    static void answer(StringBuilder out, ValidationOutcome outcome, RenderLanguage language) {
        if (outcome.answer().isEmpty()) {
            return;
        }
        ValidationOutcome.Answer answer = outcome.answer().get();
        boolean german = language == RenderLanguage.GERMAN;
        out.append("<section class=\"card answer answer-").append(answer.kind())
                .append("\">\n<p class=\"answer-head\">")
                .append(AnswerIcon.inline(answer.kind(), 20)).append("<span>")
                .append(escape(answer.headline().in(german))).append("</span></p>\n");
        points(out, answer.points(), language);
        remarks(out, answer, language);
        out.append("</section>\n");
    }

    /**
     * Writes the remarks of an answer, where it has any: what was checked, and under it the
     * small differences between the pages and the data as a quiet list, without the colour
     * of a warning.
     *
     * @param out      where the list is written
     * @param answer   the answer
     * @param language the language of the page
     */
    static void remarks(StringBuilder out, ValidationOutcome.Answer answer,
                        RenderLanguage language) {
        if (answer.remarks().isEmpty()) {
            return;
        }
        boolean german = language == RenderLanguage.GERMAN;
        out.append("<div class=\"remarks\">\n");
        if (!answer.checked().in(german).isEmpty()) {
            out.append("<p>").append(escape(answer.checked().in(german))).append("</p>\n");
        }
        out.append("<p class=\"remarks-head\">").append(escape(ReportWord.REMARKS.in(language)))
                .append("</p>\n<ul>\n");
        for (ValidationOutcome.AnswerPoint remark : answer.remarks()) {
            out.append("<li><b>").append(escape(remark.title().in(german)))
                    .append("</b> ").append(escape(remark.text().in(german)))
                    .append("</li>\n");
        }
        out.append("</ul>\n</div>\n");
    }

    /**
     * Writes the points of an answer as a list. Of more than {@link #MANY}, the first
     * {@link #READ} stand open and the rest in a folded part under them, which needs no
     * script.
     *
     * @param out      where the list is written
     * @param points   the points, in their order
     * @param language the language of the page
     */
    static void points(StringBuilder out, List<ValidationOutcome.AnswerPoint> points,
                       RenderLanguage language) {
        if (points.isEmpty()) {
            return;
        }
        int open = points.size() > MANY ? READ : points.size();
        list(out, points.subList(0, open), 1, language);
        if (open < points.size()) {
            out.append("<details>\n<summary>").append(escape(ReportWord.MORE_POINTS.in(
                    language, List.of(Integer.toString(points.size() - open)))))
                    .append("</summary>\n");
            list(out, points.subList(open, points.size()), open + 1, language);
            out.append("</details>\n");
        }
    }

    private static void list(StringBuilder out, List<ValidationOutcome.AnswerPoint> points,
                             int start, RenderLanguage language) {
        boolean german = language == RenderLanguage.GERMAN;
        out.append(start == 1 ? "<ol>\n" : "<ol start=\"" + start + "\">\n");
        for (ValidationOutcome.AnswerPoint point : points) {
            out.append("<li><b>").append(escape(point.title().in(german)))
                    .append("</b> ").append(escape(point.text().in(german)))
                    .append("</li>\n");
        }
        out.append("</ol>\n");
    }

    /** Writes the identity of what was judged: the input, the digests, the packs, the tool. */
    private void identity() {
        out.append("<dl>\n");
        for (ReportContent.Line line : ReportContent.identity(outcome, options)) {
            out.append("<dt>").append(escape(line.label())).append("</dt><dd class=\"mono\">")
                    .append(escape(line.value())).append("</dd>\n");
        }
        out.append("</dl>\n");
    }

    /** Opens a section with its heading, at the level of this page's sections. */
    private void heading(String title) {
        out.append("<section>\n<h").append(level).append('>').append(escape(title))
                .append("</h").append(level).append(">\n");
    }

    /** Writes the heading of a block inside a section, one level below the section's. */
    private void block(String title) {
        out.append("<h").append(level + 1).append('>').append(escape(title))
                .append("</h").append(level + 1).append(">\n");
    }

    /**
     * Writes the verdicts of the subjects a run judged apart, under the one word.
     *
     * <p>A container and the invoice inside it are two questions and the run answered
     * both. The headline is the answer a pipeline branched on; these two lines are what
     * keep a reader from booking a conformant container as a bad invoice, or a sound
     * invoice as the reason a file was rejected.
     */
    private void subjects(UnaryOperator<String> words) {
        List<ReportContent.Line> lines = ReportContent.subjects(outcome, language, words);
        if (lines.isEmpty()) {
            return;
        }
        out.append("<p class=\"subjects\">");
        boolean first = true;
        for (ReportContent.Line line : lines) {
            if (!first) {
                out.append("<br>");
            }
            out.append("<span>").append(escape(line.label())).append(":</span> ")
                    .append(escape(line.value()));
            first = false;
        }
        out.append("</p>\n");
    }

    /** Writes the check table: one group of rows per engine that had something to say. */
    private void checks() {
        heading(ReportWord.CHECKS.in(language));
        out.append("<table>\n");
        for (ValidationOutcome.Block block : outcome.blocks()) {
            out.append("<tr class=\"block\"><th colspan=\"2\">")
                    .append(escape(ReportContent.heading(block.kind(), language)))
                    .append("</th></tr>\n");
            for (ValidationOutcome.Row row : block.rows()) {
                out.append("<tr><td>")
                        .append(escape(ReportContent.resolve(row.label(), language)))
                        .append("</td><td class=\"status\">")
                        .append(escape(ReportContent.status(row, language)))
                        .append("</td></tr>\n");
            }
        }
        out.append("</table>\n</section>\n");
    }

    /**
     * Writes where the values of the invoice stand on the pages of the PDF it came in, where
     * they were looked for: a table of value, result and page, a mismatch in bold.
     */
    private void pages() {
        if (outcome.pages().isEmpty()) {
            return;
        }
        PageComparison pages = outcome.pages().orElseThrow();
        heading(ReportWord.PAGES.in(language));
        note(ReportWord.PAGES_SCOPE.in(language));
        Optional<String> notCompared = ReportContent.notCompared(pages, language);
        if (notCompared.isPresent()) {
            out.append("<p>").append(escape(notCompared.orElseThrow()))
                    .append("</p>\n</section>\n");
            return;
        }
        out.append("<table>\n<tr class=\"block\"><th>")
                .append(escape(ReportWord.PAGES_VALUE.in(language))).append("</th><th>")
                .append(escape(ReportWord.PAGES_RESULT.in(language))).append("</th><th>")
                .append(escape(ReportWord.PAGES_PAGE.in(language))).append("</th></tr>\n");
        for (ReportContent.PageLine line : ReportContent.pages(pages, language)) {
            out.append("<tr><td>").append(escape(line.label())).append(": ")
                    .append(escape(line.value()));
            if (!line.also().isEmpty()) {
                out.append("<br><span class=\"note\">").append(escape(line.also()))
                        .append("</span>");
            }
            out.append("</td><td class=\"status\">")
                    .append(line.mismatch() ? "<b>" : "").append(escape(line.result()))
                    .append(line.mismatch() ? "</b>" : "").append("</td><td>")
                    .append(escape(line.pages())).append("</td></tr>\n");
        }
        out.append("</table>\n</section>\n");
    }

    /** Writes the findings, under the heading of the engine that produced each. */
    private void findings() {
        heading(ReportWord.FINDINGS.in(language));
        if (ReportContent.findings(outcome).isEmpty()) {
            out.append("<p class=\"note\">")
                    .append(escape(ReportWord.NOTHING_FOUND.in(language)))
                    .append("</p>\n</section>\n");
            return;
        }
        for (ValidationOutcome.Block block : outcome.blocks()) {
            if (block.findings().isEmpty()) {
                continue;
            }
            block(ReportContent.heading(block.kind(), language));
            for (ValidationOutcome.Finding finding : ReportContent.findings(block)) {
                finding(finding);
            }
            for (String note : ReportContent.notes(block, language)) {
                out.append("<p class=\"note\">").append(escape(note)).append("</p>\n");
            }
        }
        outcome.pages().filter(pages -> !pages.findings().isEmpty()).ifPresent(pages -> {
            block(ReportWord.PAGES.in(language));
            pages.findings().forEach(this::finding);
        });
        out.append("</section>\n");
    }

    private void finding(ValidationOutcome.Finding finding) {
        out.append("<article class=\"finding finding-")
                .append(finding.severity().token().toLowerCase(Locale.ROOT))
                .append("\">\n<p class=\"finding-head\">")
                .append(escape(ReportContent.head(finding, language))).append("</p>\n");
        String where = ReportContent.where(finding, language);
        if (!where.isEmpty()) {
            out.append("<p class=\"finding-where\">").append(escape(where)).append("</p>\n");
        }
        out.append("<p class=\"finding-message\">")
                .append(escape(ReportContent.message(finding, language)))
                .append("</p>\n</article>\n");
    }

    /** Writes what was done to the bytes before they were read, where anything was. */
    private void provenance() {
        List<Text> notes = outcome.provenance();
        if (notes.isEmpty()) {
            return;
        }
        heading(ReportWord.PROVENANCE.in(language));
        out.append("<ul>\n");
        for (Text note : notes) {
            out.append("<li>").append(escape(ReportContent.resolve(note, language)))
                    .append("</li>\n");
        }
        out.append("</ul>\n</section>\n");
    }

    /** Writes the rendered invoice, or the sentence that says why it is not here. */
    private void invoice(ReportInvoice invoice) {
        if (!invoice.present()) {
            return;
        }
        out.append("<section>\n<h2>").append(escape(ReportWord.INVOICE.in(language)))
                .append("</h2>\n");
        if (invoice.refusal().isPresent()) {
            note(ReportWord.INVOICE_REFUSED.in(language) + " "
                    + ReportContent.plain(invoice.refusal().orElseThrow()));
            out.append("</section>\n");
            return;
        }
        if (invoice.oversize().isPresent()) {
            note(ReportWord.INVOICE_TOO_LARGE.in(language, List.of(
                    Integer.toString(invoice.oversize().orElseThrow()))));
            out.append("</section>\n");
            return;
        }
        if (invoice.oversizeValues().isPresent()) {
            note(ReportWord.INVOICE_TOO_LARGE_DOCUMENT.in(language, List.of(
                    Integer.toString(invoice.oversizeValues().orElseThrow()))));
            out.append("</section>\n");
            return;
        }
        note(ReportWord.INVOICE_FRAME.in(language));
        exportNotes(invoice.notes());
        out.append("<iframe sandbox=\"allow-scripts\" title=\"")
                .append(escape(ReportWord.INVOICE.in(language))).append("\" srcdoc=\"")
                .append(escape(invoice.rendering().orElseThrow()))
                .append("\"></iframe>\n</section>\n");
    }

    /**
     * Writes what did not reach the rendering below, where anything did not.
     *
     * <p>The rendering goes through a representation that carries the business terms of
     * the semantic model and nothing else, so a value it has no place for is a value the
     * frame does not show. A report whose invoice is incomplete is still a report; one
     * that shows an incomplete invoice under the digest of the whole document, and says
     * nothing, is not.
     */
    private void exportNotes(List<String> notes) {
        if (notes.isEmpty()) {
            return;
        }
        note((notes.size() == 1 ? ReportWord.EXPORT_NOTE : ReportWord.EXPORT_NOTES)
                .in(language, List.of(Integer.toString(notes.size()))));
        out.append("<ul>\n");
        for (String line : ReportContent.exportNotes(notes, language)) {
            out.append("<li>").append(escape(line)).append("</li>\n");
        }
        out.append("</ul>\n");
    }

    /** Writes one sentence of this report's own, in the grey of a remark. */
    private void note(String sentence) {
        out.append("<p class=\"note\">").append(escape(sentence)).append("</p>\n");
    }

    /**
     * Returns a text in the form the page may carry it, in an element and in an attribute
     * alike.
     *
     * <p>The five characters are escaped together and always, rather than one set for text
     * and another for an attribute: the whole of the rendered invoice is written into the
     * {@code srcdoc} attribute of the frame, so an escaping that was right in one place and
     * short in the other would be a defect that only a crafted invoice finds.
     *
     * @param text the text
     * @return the text with {@code & < > " '} replaced by their references
     */
    static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }
}

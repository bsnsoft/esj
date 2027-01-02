package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.internal.report.PageComparison;
import de.bsnsoft.esj.internal.report.Phrase;
import de.bsnsoft.esj.internal.report.Text;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.RenderLanguage;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * The page {@code esj view} writes: one HTML file that shows an invoice to the person who
 * received it.
 *
 * <p>From top to bottom and nothing else: the card of the answer, with its icon, its headline
 * and under it only what the headline does not say; a control of the views — the pages of the
 * PDF, the invoice rendered from its data, the KoSIT visualization — with {@code Details} at
 * its right end; and the sheet of the view that is chosen. A view is there only where its
 * content is. The details hold what the invoice is, the small differences and the notes, the
 * values found in the PDF, what was checked and what was not, the files beside the page, and
 * with {@code --report} the technical report, folded. A file that leads nowhere says what it
 * is in the card, with one sentence.
 *
 * <h2>Inert</h2>
 *
 * <p>The page fetches nothing and runs nothing. The views are radio buttons and labels, shown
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
 * <p>{@link ReportHtml#STYLE} comes first, so that the technical report looks as it does in
 * the report, then {@link AnswerCard#STYLE}, the card the HTML report shows as well, and the
 * rules of the page after them.
 */
public final class ViewPage {

    /**
     * The content security policy of the page: nothing but its own style sheet and the frames
     * of the files beside it. A page opened from the disk has a {@code file:} address, which
     * {@code 'self'} does not reach in every browser.
     */
    static final String POLICY = "default-src 'none'; style-src 'unsafe-inline';"
            + " frame-src 'self' file:; base-uri 'none'; form-action 'none'";

    /** The heading level of the sections of the technical report in the details. */
    private static final int REPORT_LEVEL = 3;

    /** The rules of the page, after the report's and the card's. */
    private static final String STYLE = """
            .r { position: absolute; opacity: 0; width: 1px; height: 1px; margin: 0;
                 pointer-events: none; }
            nav { display: flex; flex-wrap: wrap; align-items: center; gap: 8px;
                  margin: 20px 0 14px; font-size: 14px; }
            nav label { cursor: pointer; }
            .p { display: flex; gap: 2px; padding: 3px; border-radius: 10px;
                 background: #e0e5eb; }
            .p label { padding: 5px 15px; border-radius: 8px; color: #56616f; }
            nav .d { margin-left: auto; padding: 5px 8px; border-radius: 8px; color: #56616f; }
            #tab-pdf:checked ~ nav [for="tab-pdf"],
            #tab-invoice:checked ~ nav [for="tab-invoice"],
            #tab-kosit:checked ~ nav [for="tab-kosit"] {
              background: #fff; color: #1b2430; font-weight: 600;
              box-shadow: 0 1px 3px rgba(20, 30, 45, .14); }
            #tab-details:checked ~ nav .d { color: #1b2430; font-weight: 600;
                                            text-decoration: underline; text-underline-offset: 4px; }
            #tab-pdf:focus-visible ~ nav [for="tab-pdf"],
            #tab-invoice:focus-visible ~ nav [for="tab-invoice"],
            #tab-kosit:focus-visible ~ nav [for="tab-kosit"],
            #tab-details:focus-visible ~ nav [for="tab-details"] {
              outline: 2px solid #1b2430; outline-offset: 2px; }
            .pane { display: none; }
            #tab-pdf:checked ~ main #pane-pdf, #tab-invoice:checked ~ main #pane-invoice,
            #tab-kosit:checked ~ main #pane-kosit, #tab-details:checked ~ main #pane-details {
              display: block; }
            .w { border-radius: 6px; overflow: hidden; background: #fff;
                 height: max(600px, calc(100vh - 48px));
                 box-shadow: 0 1px 3px rgba(20, 30, 45, .12), 0 12px 34px rgba(20, 30, 45, .13); }
            .w iframe { display: block; border: 0; border-radius: 0; width: 100%; height: 100%; }
            .w.pdf iframe { width: calc(100% + 28px); height: calc(100% + 4px);
                            margin: -4px 0 0 -14px; }
            .x { max-width: 760px; font-size: 15px; color: #1b2430; }
            .x h2 { margin: 22px 0 6px; font-size: 13px; font-weight: 600; color: #56616f;
                    letter-spacing: .02em; }
            .x > h2:first-child { margin-top: 4px; }
            .x p, .x ul { margin: 0; }
            .x ul { padding-left: 1.1rem; }
            .x li { margin: 2px 0; overflow-wrap: anywhere; }
            .x dl { margin: 0; grid-template-columns: max-content minmax(0, 1fr); gap: 2px 18px; }
            .x dt { color: #56616f; }
            .x table { width: 100%; font-size: 14px; }
            .x th { font-weight: 600; color: #56616f; border-bottom: 1px solid #cfd6de; }
            .x td { border-bottom: 1px solid #dde2e8; overflow-wrap: break-word; }
            .x table.f td:first-child { white-space: nowrap; }
            .x tr.m td { font-weight: 600; }
            .x tr.minor td:last-child { font-style: italic; }
            .x small { color: #56616f; font-size: 13px; }
            .x a { color: #1b2430; }
            .x a:focus-visible, .tech summary:focus-visible {
              outline: 2px solid #1b2430; outline-offset: 2px; }
            .x code { font: 13px ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; }
            table.candidates td { overflow-wrap: anywhere; }
            table.candidates .size { text-align: right; }
            .tech { margin-top: 22px; }
            .tech summary { cursor: pointer; font-size: 13px; font-weight: 600; color: #56616f; }
            .tech .card { margin-top: 10px; background: #fff; }
            .tech h3 { font-size: 14px; }
            footer { margin-top: 28px; color: #56616f; font-size: 13px; overflow-wrap: anywhere; }
            @media (max-width: 600px) {
              nav .d { margin-left: 0; }
              .p label { padding: 5px 11px; }
              .w { height: max(480px, calc(100vh - 32px)); }
              .x table.f tr { display: grid; grid-template-columns: minmax(0, 1fr) auto;
                              border-bottom: 1px solid #dde2e8; padding: 4px 0; }
              .x table.f th { display: none; }
              .x table.f td { border: 0; padding: 0; }
              .x table.f td:first-child { white-space: normal; }
              .x table.f td:nth-child(2) { grid-column: 1 / 3; grid-row: 2; color: #414c5a; }
              .x table.f td:last-child { grid-column: 2; grid-row: 1; }
            }
            @media print {
              nav, .r { display: none; }
              .w { box-shadow: none; height: 24cm; }
            }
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
                .append(ReportHtml.STYLE).append(AnswerCard.STYLE).append(STYLE)
                .append("</style>\n</head>\n")
                .append("<body>\n<div class=\"v\">\n");
        card();
        tabs();
        footer();
        out.append("</div>\n</body>\n</html>\n");
    }

    /** Returns the title: the headline, then the file. */
    private String title() {
        return headline() + " – " + text(content.fileName);
    }

    /** Returns the headline the card stands under. */
    private String headline() {
        boolean german = language == RenderLanguage.GERMAN;
        if (content.deadEndAnswer != null) {
            return content.deadEndAnswer.headline().in(german);
        }
        if (content.deadEnd != null) {
            if (content.deadEnd.kind() == DeadEnd.Kind.LIMIT) {
                return ViewWord.NO_RESULT.in(language);
            }
            String head = head(content.deadEnd, language, content.reportAsked);
            return head.endsWith(".") ? head.substring(0, head.length() - 1) : head;
        }
        return answer().map(found -> found.headline().in(german)).orElse(verdictWord());
    }

    /** Returns the verdict as the page writes it, or "not checked" where nothing was checked. */
    private String verdictWord() {
        return content.outcome == null ? ViewWord.NOT_CHECKED.in(language)
                : word(ReportContent.verdict(content.outcome), language);
    }

    /** Returns the answer for the person who received the invoice, where the page has one. */
    private Optional<ValidationOutcome.Answer> answer() {
        return content.outcome == null ? Optional.empty() : content.outcome.answer();
    }

    // ------------------------------------------------------------------- the card

    /**
     * Writes the card: the icon and the headline of the answer, and under it only what the
     * headline does not say. Everything else is in the details.
     */
    private void card() {
        boolean german = language == RenderLanguage.GERMAN;
        if (content.deadEnd != null) {
            DeadEnd end = content.deadEnd;
            DeadEndAnswer answer = content.deadEndAnswer;
            String sentence;
            if (answer == null || end.kind() == DeadEnd.Kind.NOT_ESTABLISHED
                    || end.kind() == DeadEnd.Kind.LIMIT) {
                sentence = head(end, language, content.reportAsked);
            } else {
                sentence = answer.sentences().isEmpty() ? ""
                        : answer.sentences().get(0).in(german);
            }
            // What to do about it, where the sentence does not say it already.
            Optional<String> then = answer != null && answer.sentences().size() > 1
                    && end.kind() != DeadEnd.Kind.LIMIT
                    ? Optional.of(answer.sentences().get(1).in(german))
                    : ask(end.kind()).map(said -> said.in(language));
            then = then.filter(said -> !said.equals(sentence));
            String kind = answer == null ? "partial" : answer.kind();
            shown.add(sentence);
            then.ifPresent(shown::add);
            AnswerCard.write(out, kind, headline(), List.of(),
                    sentence.isEmpty() ? Optional.empty() : Optional.of(sentence), then,
                    language, AnswerCard.Points.FOLDED);
            doubt();
            return;
        }
        Optional<ValidationOutcome.Answer> found = answer();
        if (found.isEmpty()) {
            AnswerCard.write(out, "partial", headline(), List.of(), Optional.empty(), language,
                    AnswerCard.Points.FOLDED);
            doubt();
            return;
        }
        ValidationOutcome.Answer answer = found.get();
        Optional<String> sentence = answer.points().isEmpty() && !"clear".equals(answer.kind())
                ? answer.details().stream().map(said -> said.in(german)).findFirst()
                : Optional.empty();
        sentence.ifPresent(shown::add);
        for (ValidationOutcome.AnswerPoint point : answer.points()) {
            shown.add(point.title().in(german));
            shown.add(point.text().in(german));
            shown.add(AnswerCard.line(point, german));
        }
        AnswerCard.write(out, answer.kind(), headline(), answer.points(), sentence, language,
                AnswerCard.Points.FOLDED);
        doubt();
    }

    /**
     * Adds a doubt about the signature to the card just written: whoever pays should read it
     * before the details. A signature without doubt is a note in the details.
     */
    private void doubt() {
        if (content.signature == null || !content.signature.kind().asks()) {
            return;
        }
        int end = out.lastIndexOf("</div>\n</section>\n");
        StringBuilder lines = new StringBuilder();
        for (String said : sentences(content.signature, language)) {
            shown.add(said);
            lines.append("<p class=\"t\">").append(escape(said)).append("</p>\n");
        }
        out.insert(end, lines);
        int card = out.lastIndexOf("<section class=\"a ");
        int one = out.indexOf(" one\"", card);
        if (one > 0 && one < out.indexOf(">", card)) {
            out.delete(one, one + 4);
        }
    }

    /** The texts the card shows, which the details do not repeat. */
    private final Set<String> shown = new HashSet<>();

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

    /** The views of the page, in the order they stand in. */
    private enum Tab {

        PDF("pdf"), INVOICE("invoice"), KOSIT("kosit"), DETAILS("details");

        private final String id;

        Tab(String id) {
            this.id = id;
        }
    }

    /** Returns the views that have content, in their order. */
    private List<Tab> present() {
        List<Tab> tabs = new ArrayList<>();
        if (sheet() != null) {
            tabs.add(Tab.PDF);
        }
        if (content.deadEnd == null && content.document != null && content.letter != null
                && content.letter.file().isPresent()) {
            tabs.add(Tab.INVOICE);
        }
        if (content.deadEnd == null && content.kosit != null) {
            tabs.add(Tab.KOSIT);
        }
        tabs.add(Tab.DETAILS);
        return tabs;
    }

    /** Returns the copy of the pages the PDF view shows, or {@code null} where there is none. */
    private String sheet() {
        if (content.received == null) {
            return null;
        }
        return content.marked != null ? content.marked : content.copy;
    }

    private String label(Tab tab) {
        return switch (tab) {
            case PDF -> ViewWord.TAB_PDF.in(language);
            case INVOICE -> ViewWord.TAB_INVOICE.in(language);
            case KOSIT -> ViewWord.TAB_KOSIT.in(language);
            case DETAILS -> ViewWord.DETAILS.in(language);
        };
    }

    /**
     * Writes the control and the views: one radio button per view, the first checked, the
     * labels in the control above the sheet, and a view per button that the style sheet
     * shows while its button is checked. The buttons come first, so that the rules reach the
     * labels and the views without a script.
     */
    private void tabs() {
        List<Tab> tabs = present();
        int mark = out.length();
        boolean first = true;
        for (Tab tab : tabs) {
            out.append("<input class=\"r\" type=\"radio\" name=\"view\" id=\"tab-").append(tab.id)
                    .append("\" aria-label=\"").append(escape(label(tab))).append('"')
                    .append(first ? " checked" : "").append(">\n");
            first = false;
        }
        out.append("<nav aria-label=\"").append(escape(ViewWord.DETAILS.in(language)))
                .append("\">");
        List<Tab> sheets = tabs.stream().filter(tab -> tab != Tab.DETAILS).toList();
        if (!sheets.isEmpty()) {
            out.append("<div class=\"p\">");
            for (Tab tab : sheets) {
                out.append("<label for=\"tab-").append(tab.id).append("\">")
                        .append(escape(label(tab))).append("</label>");
            }
            out.append("</div>");
        }
        out.append("<label class=\"d\" for=\"tab-details\">")
                .append(escape(label(Tab.DETAILS))).append("</label></nav>\n<main>\n");
        for (Tab tab : tabs) {
            out.append("<section class=\"pane\" id=\"pane-").append(tab.id)
                    .append("\" aria-label=\"").append(escape(label(tab))).append("\">\n");
            switch (tab) {
                case PDF -> frame(sheet(), label(Tab.PDF), true, false);
                case INVOICE -> frame(content.letter.file().orElseThrow(), label(Tab.INVOICE),
                        true, false);
                case KOSIT -> frame(content.kosit, label(Tab.KOSIT), false, true);
                case DETAILS -> details();
            }
            out.append("</section>\n");
        }
        out.append("</main>\n");
        if (tabs.equals(List.of(Tab.DETAILS))
                && out.lastIndexOf("<div class=\"x\">\n</div>\n") == out.length()
                - "<div class=\"x\">\n</div>\n</section>\n</main>\n".length()) {
            // Details with nothing in them are no tab.
            out.setLength(mark);
        }
    }

    /**
     * Writes a sheet: a frame of a file beside the page, in the shadow of a sheet of paper.
     * A PDF is shown without the tools of the viewer, at the width of the sheet, and its
     * dark edge is cut off. The KoSIT visualization runs its own script for its own tabs,
     * in a sandbox of its own origin.
     */
    private void frame(String file, String title, boolean pdf, boolean sandboxed) {
        out.append("<div class=\"w").append(pdf ? " pdf" : "").append("\"><iframe")
                .append(sandboxed ? " sandbox=\"allow-scripts\"" : "").append(" src=\"")
                .append(href(file)).append(pdf ? "#toolbar=0&amp;navpanes=0&amp;view=FitH" : "")
                .append("\" title=\"").append(escape(title)).append("\"></iframe></div>\n");
    }

    // ------------------------------------------------------------------- the details

    /**
     * Writes the details: what the invoice is, the small differences and the notes, the
     * values found in the PDF, what was checked, the files, and with {@code --report} the
     * technical report, folded.
     */
    private void details() {
        out.append("<div class=\"x\">\n");
        facts();
        notes();
        found();
        checked();
        candidates();
        files();
        technical();
        out.append("</div>\n");
    }

    private void section(String heading) {
        out.append("<h2>").append(escape(heading)).append("</h2>\n");
    }

    /** Writes what the invoice says: seller, buyer, type, number, date and amount due. */
    private void facts() {
        if (content.document == null || content.deadEnd != null) {
            return;
        }
        InvoiceFacts facts = new InvoiceFacts(content.document, content.registry, language);
        section(ViewWord.TAB_INVOICE.in(language));
        out.append("<dl>\n");
        fact(ViewWord.SELLER.in(language), facts.seller());
        fact(ViewWord.BUYER.in(language), facts.buyer());
        facts.kind().ifPresent(kind -> fact(ViewWord.TYPE.in(language), kind));
        boolean credit = facts.creditNote();
        fact(credit ? Word.CREDIT_NOTE_NUMBER.in(language) : ViewWord.NUMBER.in(language),
                facts.number());
        fact(credit ? Word.CREDIT_NOTE_DATE.in(language) : ViewWord.DATE.in(language),
                facts.date());
        fact(credit ? Word.AMOUNT_CREDITED.in(language) : ViewWord.DUE.in(language),
                facts.due());
        out.append("</dl>\n");
    }

    private void fact(String label, String value) {
        if (!value.isEmpty()) {
            out.append("<dt>").append(escape(label)).append("</dt><dd>").append(escape(value))
                    .append("</dd>\n");
        }
    }

    /**
     * Writes the small differences and the notes: the remarks of the answer, its further
     * sentences, the signature, what was not compared or not drawn. A sentence the card says
     * is not said again.
     */
    private void notes() {
        boolean german = language == RenderLanguage.GERMAN;
        List<String> lines = new ArrayList<>();
        Optional<ValidationOutcome.Answer> answer = answer();
        answer.ifPresent(found -> {
            found.remarks().forEach(remark -> lines.add(AnswerCard.line(remark, german)));
            found.details().forEach(detail -> lines.add(detail.in(german)));
        });
        if (content.deadEndAnswer != null) {
            content.deadEndAnswer.sentences().forEach(said -> lines.add(said.in(german)));
        }
        if (content.deadEnd != null && content.deadEndAnswer == null) {
            ask(content.deadEnd.kind()).ifPresent(said -> lines.add(said.in(language)));
        }
        if (answer.isEmpty() && content.notEn16931 != null) {
            lines.add(ReportWord.DETAIL_NOT_EN16931.in(language,
                    List.of(text(content.notEn16931))));
        }
        if (answer.isEmpty() && content.outcome != null) {
            extensionOpen(content.outcome).ifPresent(lines::add);
        }
        if (content.signature != null) {
            lines.addAll(sentences(content.signature, language));
        }
        if (content.pages != null) {
            (answer.isPresent() ? ReportContent.openBesideAnswer(content.pages, language)
                    : ReportContent.open(content.pages, language))
                    .ifPresent(what -> lines.add(ViewWord.OPEN.in(language, List.of(what))));
        }
        if (content.notMarked) {
            lines.add(ViewWord.NOT_MARKED.in(language));
        }
        if (content.valuesNotDrawn && sheet() != null && sheet().equals(content.copy)) {
            lines.add(ViewWord.VALUES_NOT_DRAWN.in(language));
        }
        if (content.received != null && sheet() == null
                && (content.deadEnd == null
                        || content.deadEnd.kind() != DeadEnd.Kind.ENCRYPTED)) {
            lines.add(ViewWord.NO_COPY.in(language));
        }
        if (content.deadEnd == null && content.letter != null
                && content.letter.file().isEmpty()) {
            lines.add(content.letter.limit().map(bound -> limit(bound, language,
                    content.reportAsked)).orElse(ViewWord.NOT_RENDERED.in(language)));
        }
        if (content.deadEnd == null && content.kosit != null
                && !content.exportNotes.isEmpty()) {
            lines.add(ViewWord.KOSIT_INCOMPLETE.in(language));
        }
        List<String> said = new ArrayList<>();
        for (String line : lines) {
            String plain = text(line);
            if (!plain.isEmpty() && !shown.contains(line) && !said.contains(plain)) {
                said.add(plain);
            }
        }
        Optional<Limit> bound = content.deadEnd != null
                && content.deadEnd.kind() == DeadEnd.Kind.LIMIT
                ? Optional.of(content.deadEnd.limit())
                : content.letter == null ? Optional.empty() : content.letter.limit();
        Optional<String> option = bound.map(Limit::option).filter(Objects::nonNull);
        if (said.isEmpty() && option.isEmpty()) {
            return;
        }
        section(ViewWord.SECTION_NOTES.in(language));
        out.append("<ul>\n");
        for (String line : said) {
            out.append("<li>").append(escape(line)).append("</li>\n");
        }
        option.ifPresent(code -> out.append("<li><code>").append(escape(text(code)))
                .append("</code></li>\n"));
        out.append("</ul>\n");
    }

    /**
     * Returns why the verdict is open although findings are counted, where the invoice names
     * an extension or an edition this build has no rules for.
     */
    private Optional<String> extensionOpen(ValidationOutcome outcome) {
        return outcome.detail()
                .filter(Text.Phrased.class::isInstance)
                .map(Text.Phrased.class::cast)
                .filter(detail -> detail.phrase() == Phrase.DETAIL_EXTENSION_OPEN
                        || detail.phrase() == Phrase.DETAIL_EDITION_OPEN)
                .map(detail -> (detail.phrase() == Phrase.DETAIL_EDITION_OPEN
                        ? ViewWord.EDITION_OPEN : ViewWord.EXTENSION_OPEN).in(language,
                        List.of(detail.arguments().get(1))));
    }

    /** Writes the values of the invoice found in the PDF, in a plain table of three columns. */
    private void found() {
        if (content.pages == null) {
            return;
        }
        section(ReportWord.PAGES.in(language));
        Optional<String> notCompared = ReportContent.notCompared(content.pages, language);
        if (notCompared.isPresent()) {
            out.append("<p>").append(escape(notCompared.orElseThrow())).append("</p>\n");
            return;
        }
        out.append("<table class=\"f\">\n<tr><th>")
                .append(escape(ViewWord.COLUMN_WHAT.in(language))).append("</th><th>")
                .append(escape(ViewWord.COLUMN_VALUE.in(language))).append("</th><th>")
                .append(escape(ViewWord.COLUMN_PAGE.in(language))).append("</th></tr>\n");
        for (ReportContent.PageLine line : ReportContent.pages(content.pages, language)) {
            String on = line.onPages(language);
            boolean missing = line.state() == PageComparison.State.MISMATCH && !line.minor();
            boolean minor = line.state() == PageComparison.State.MISMATCH && line.minor();
            out.append("<tr").append(missing ? " class=\"m\"" : minor ? " class=\"minor\"" : "")
                    .append("><td>")
                    .append(escape(line.label())).append("</td><td>")
                    .append(escape(line.value()));
            if (!line.also().isEmpty()) {
                out.append("<br><small>").append(escape(line.also())).append("</small>");
            }
            String page = on.isEmpty() ? line.result() : on;
            out.append("</td><td>").append(escape(page.isEmpty() ? page
                    : Character.toUpperCase(page.charAt(0)) + page.substring(1)))
                    .append("</td></tr>\n");
        }
        out.append("</table>\n");
    }

    /** Writes what was checked and what no check of a file answers. */
    private void checked() {
        boolean german = language == RenderLanguage.GERMAN;
        answer().ifPresent(found -> {
            said(ViewWord.SECTION_CHECKED, found.checked().in(german));
            said(ViewWord.SECTION_NOT_CHECKED, found.notChecked().in(german));
        });
    }

    /** Writes a sentence of the form "Heading: list." under its heading, as the list alone. */
    private void said(ViewWord heading, String sentence) {
        if (sentence.isEmpty()) {
            return;
        }
        String list = sentence;
        int colon = sentence.indexOf(": ");
        if (colon > 0 && colon < 20) {
            list = sentence.substring(colon + 2);
        }
        section(heading.in(language));
        out.append("<p>").append(escape(text(list))).append("</p>\n");
    }

    /** Writes the attachments that could each be the invoice, where there are several. */
    private void candidates() {
        if (content.deadEnd != null && content.deadEnd.kind() == DeadEnd.Kind.SEVERAL) {
            section(ViewWord.SECTION_CANDIDATES.in(language));
            candidates(content.deadEnd.candidates());
        }
    }

    /**
     * Writes the files beside the page: the received file to download, the copy of its pages
     * without marks, and the report as a PDF.
     */
    private void files() {
        List<String[]> links = new ArrayList<>();
        if (content.received != null && !(content.deadEnd != null
                && content.deadEnd.kind() == DeadEnd.Kind.ENCRYPTED)) {
            links.add(new String[] {"received/" + content.received,
                    ViewWord.RECEIVED_FILE.in(language), "download"});
        }
        if (content.marked != null && content.copy != null) {
            links.add(new String[] {content.copy, ViewWord.COPY_LINK.in(language), ""});
        }
        if (content.reportPdf != null) {
            links.add(new String[] {content.reportPdf, ViewWord.REPORT_PDF.in(language),
                    "download"});
        }
        if (links.isEmpty()) {
            return;
        }
        section(ViewWord.SECTION_FILES.in(language));
        out.append("<ul>\n");
        for (String[] link : links) {
            // A browser that does not download a file of a page opened from the disk opens
            // it: then in a tab of its own, so that this page stays where it is.
            out.append("<li><a href=\"").append(href(link[0])).append('"')
                    .append(link[2].isEmpty() ? "" : " download")
                    .append(" target=\"_blank\" rel=\"noopener noreferrer\">")
                    .append(escape(link[1])).append("</a></li>\n");
        }
        out.append("</ul>\n");
    }

    /** Writes the technical report, folded: the verdict and the sections of the report. */
    private void technical() {
        if (!content.reportAsked || content.outcome == null) {
            return;
        }
        out.append("<details class=\"tech\">\n<summary>")
                .append(escape(ViewWord.TECHNICAL.in(language))).append("</summary>\n");
        ReportOptions options = ReportOptions.defaults().withLanguage(language);
        ReportHtml.card(out, content.outcome, options, token -> word(token, language));
        ReportHtml.sections(out, content.outcome, options, REPORT_LEVEL);
        out.append("</details>\n");
    }

    private void footer() {
        out.append("<footer>").append(escape(text(content.tool))).append(" · ")
                .append(escape(text(content.directory))).append("</footer>\n");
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

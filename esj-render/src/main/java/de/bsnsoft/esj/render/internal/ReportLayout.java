package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.internal.report.PageComparison;
import de.bsnsoft.esj.internal.report.Text;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.render.RenderLanguage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.apache.pdfbox.pdmodel.PDPageContentStream;

/**
 * The validation report, laid out on a {@link Sheet}.
 *
 * <p>It is the same report the HTML page carries, in the same order and with the same
 * words: the verdict and what was judged, the check table, the findings under the engine
 * that produced each, and what was done to the bytes before they were read.
 * {@link ReportContent} decides every one of those texts, so the two forms cannot drift
 * apart.
 *
 * <p>The pages of the invoice follow this layout on the same sheet rather than in a second
 * document, which is why nothing here closes the sheet: {@link ReportRenderer} draws this,
 * then hands the sheet to {@link PdfLayout} or finishes it itself. A report and the invoice
 * it is about are one file, and the footer runs through both.
 */
final class ReportLayout {

    /** The type size of the title. */
    private static final float TITLE_SIZE = 15f;

    /** The type size of the verdict. */
    private static final float VERDICT_SIZE = 13f;

    /** The type size of a section heading. */
    private static final float SECTION_SIZE = 10f;

    /** The type size of a label and of the value beside it. */
    private static final float FIELD_SIZE = 8.4f;

    /** The type size of the place a finding names, which is the smallest thing here. */
    private static final float WHERE_SIZE = 7.6f;

    /** The size of the headline of the answer on its card. */
    private static final float HEADLINE_SIZE = 18f;

    /** The air inside the panel of the card, around what it holds. */
    private static final float CARD_PAD = 14f;

    /** The radius of the corners of the panel. */
    private static final float CARD_RADIUS = 10f;

    /** The diameter of the symbol of the answer. */
    private static final float SYMBOL = 30f;

    /** The air between the symbol and the text. */
    private static final float SYMBOL_GAP = 12f;

    /** The air between two sections. */
    private static final float SECTION_GAP = 11f;

    /** The air between two findings. */
    private static final float FINDING_GAP = 5f;

    /** The gap between a label and the value beside it. */
    private static final float LABEL_GAP = 6f;

    /** How much of the width the label of an identity row takes. */
    private static final float IDENTITY_SHARE = 0.26f;

    /** How much of the width the label of a check row takes. */
    private static final float CHECK_SHARE = 0.58f;

    private final ValidationOutcome outcome;
    private final ReportOptions options;
    private final RenderLanguage language;
    private final Sheet sheet;

    /**
     * Prepares the layout of a report.
     *
     * @param outcome what the run came to
     * @param options the language, and the moment the caller passed
     * @param sheet   the sheet to draw on
     */
    ReportLayout(ValidationOutcome outcome, ReportOptions options, Sheet sheet) {
        this.outcome = outcome;
        this.options = options;
        this.language = options.language();
        this.sheet = sheet;
    }

    /** Draws the report, leaving the sheet open for whatever follows it. */
    void draw() {
        title();
        identity();
        checks();
        pages();
        findings();
        provenance();
    }

    /**
     * Returns what the footer of every page of this file carries on the left: the name of
     * the report and the name of the file it is about, without its folders.
     *
     * <p>A report is passed on, and nobody needs the folders of the computer it was made
     * on. A file name wider than the room beside the page count is shortened in its middle.
     * The identity block of the report names the input whole, and so does the HTML form.
     *
     * @param room how wide the text may be, as {@link Sheet#footerRoom(String)} says
     * @return the text
     */
    String footer(float room) {
        Fonts.Face face = sheet.fonts().regular();
        String name = face.line(ReportWord.TITLE.in(language) + " — ");
        String input = face.line(ReportContent.fileName(outcome.identity().input()));
        return name + Sheet.shortened(input, room - face.width(name, Sheet.FOOTER_SIZE), face,
                Sheet.FOOTER_SIZE);
    }

    /**
     * Writes the section about the invoice where the pages of it cannot say it
     * themselves: the sentence that stands in its place, and what did not reach it.
     *
     * <p>Both forms of the report write the same sentences here, out of
     * {@link ReportContent}, because a reader of the PDF and a reader of the page have to
     * be told the same thing about the same document.
     *
     * @param invoice what this report says about the invoice
     */
    void invoiceSection(ReportInvoice invoice) {
        List<String> notes = ReportContent.exportNotes(invoice.notes(), language);
        if (invoice.refusal().isEmpty() && invoice.oversize().isEmpty()
                && invoice.oversizeValues().isEmpty() && notes.isEmpty()) {
            return;
        }
        heading(ReportWord.INVOICE.in(language));
        invoice.refusal().ifPresent(reason -> sentence(
                ReportWord.INVOICE_REFUSED.in(language) + " " + ReportContent.plain(reason)));
        invoice.oversize().ifPresent(characters -> sentence(ReportWord.INVOICE_TOO_LARGE
                .in(language, List.of(Integer.toString(characters)))));
        invoice.oversizeValues().ifPresent(values -> sentence(
                ReportWord.INVOICE_TOO_LARGE_DOCUMENT
                        .in(language, List.of(Integer.toString(values)))));
        if (!notes.isEmpty()) {
            sentence((invoice.notes().size() == 1 ? ReportWord.EXPORT_NOTE
                    : ReportWord.EXPORT_NOTES).in(language,
                            List.of(Integer.toString(invoice.notes().size()))));
            for (String note : notes) {
                sentence("— " + note);
            }
        }
    }

    /** Writes one sentence of the report's own, in the type of a field. */
    private void sentence(String text) {
        sheet.block(text, sheet.left(), sheet.width(), sheet.fonts().regular(),
                FIELD_SIZE, sheet.palette().text());
    }

    private void title() {
        sheet.block(ReportWord.TITLE.in(language), sheet.left(), sheet.width(),
                sheet.fonts().bold(), TITLE_SIZE, sheet.palette().text());
        sheet.down(4f);
        sheet.rule();
        sheet.down(SECTION_GAP);
        verdict();
    }

    /** Writes the verdict, the verdicts of the subjects and the scope of the verdict. */
    private void verdict() {
        sheet.block(ReportWord.VERDICT.in(language), sheet.left(), sheet.width(),
                sheet.fonts().regular(), FIELD_SIZE, sheet.palette().muted());
        sheet.block(ReportContent.verdict(outcome), sheet.left(), sheet.width(),
                sheet.fonts().bold(), VERDICT_SIZE, sheet.palette().text());
        outcome.detail().ifPresent(detail ->
                sheet.block(ReportContent.resolve(detail, language), sheet.left(),
                        sheet.width(), sheet.fonts().regular(), FIELD_SIZE,
                        sheet.palette().muted()));
        for (ReportContent.Line line : ReportContent.subjects(outcome, language)) {
            sheet.down(2f);
            pair(line.label() + ":", line.value(), IDENTITY_SHARE);
        }
        sheet.down(2f);
        sheet.block(ReportWord.SCOPE.in(language), sheet.left(), sheet.width(),
                sheet.fonts().regular(), FIELD_SIZE, sheet.palette().muted());
    }

    /**
     * Draws the first page of a report that carries an answer: the headline, the points with
     * their texts, one line of what the invoice is, what was checked and what was not, and a
     * small line with the version. Nothing technical: that follows the invoice, on pages of
     * its own.
     *
     * @param facts seller, number, date and amount due in one line; empty for none
     */
    void drawAnswer(String facts) {
        ValidationOutcome.Answer answer = outcome.answer().orElseThrow();
        boolean german = language == RenderLanguage.GERMAN;
        card(answer, german);
        if (!facts.isEmpty()) {
            sheet.down(SECTION_GAP);
            sheet.block(ReportContent.plain(facts), sheet.left(), sheet.width(),
                    sheet.fonts().regular(), FIELD_SIZE, sheet.palette().muted());
        }
        if (!answer.remarks().isEmpty()) {
            sheet.down(SECTION_GAP);
            sheet.require(Sheet.lineHeight(FIELD_SIZE) * 2);
            sheet.block(ReportWord.REMARKS.in(language), sheet.left(), sheet.width(),
                    sheet.fonts().bold(), FIELD_SIZE, sheet.palette().muted());
            for (ValidationOutcome.AnswerPoint remark : answer.remarks()) {
                sheet.block(AnswerCard.line(remark, german), sheet.left(), sheet.width(),
                        sheet.fonts().regular(), FIELD_SIZE, sheet.palette().muted());
            }
        }
        sheet.down(SECTION_GAP);
        for (ValidationOutcome.Said said : List.of(answer.checked(), answer.notChecked())) {
            if (!said.in(german).isEmpty()) {
                sheet.block(said.in(german), sheet.left(), sheet.width(),
                        sheet.fonts().regular(), FIELD_SIZE, sheet.palette().muted());
            }
        }
        sheet.down(SECTION_GAP);
        sheet.block(ReportContent.plain(outcome.identity().tool()), sheet.left(),
                sheet.width(), sheet.fonts().regular(), WHERE_SIZE, sheet.palette().muted());
    }

    /**
     * Draws the card of the answer, as the HTML report shows it: a rounded panel over the
     * text width in the light colour of the answer — the lower one of the HTML card, which
     * still shows on white paper, as a flat fill — its symbol at the left, the headline in
     * the dark colour of the answer and the points under it, each title bold with its text
     * below. The panel grows with its points. Where they do not fit on the page, the panel
     * ends at its foot and the rest of the points go on, without a panel, on the next page:
     * nothing is cut off. The headline is text, as every word of the card is.
     */
    private void card(ValidationOutcome.Answer answer, boolean german) {
        AnswerCard.Tone tone = AnswerCard.Tone.of(answer.kind());
        Ink text = Ink.parse(AnswerCard.TEXT, "the text of a card");
        Ink soft = Ink.parse(AnswerCard.SOFT, "the soft text of a card");
        float inner = sheet.width() - 2 * CARD_PAD - SYMBOL - SYMBOL_GAP;
        List<CardLine> lines = new ArrayList<>();
        add(lines, answer.headline().in(german), sheet.fonts().bold(), HEADLINE_SIZE,
                Ink.parse(tone.dark(), "the headline of a card"), 0f, inner, 0);
        if (answer.points().isEmpty() && !"clear".equals(answer.kind())) {
            answer.details().stream().findFirst().ifPresent(detail -> add(lines,
                    detail.in(german), sheet.fonts().regular(), SECTION_SIZE, text, 6f, inner, 0));
        }
        int group = 0;
        for (ValidationOutcome.AnswerPoint point : answer.points()) {
            group++;
            add(lines, point.title().in(german), sheet.fonts().bold(), SECTION_SIZE, text,
                    group == 1 ? 6f : FINDING_GAP + 2f, inner, group);
            if (!AnswerCard.titleOnly(point, german)) {
                add(lines, point.text().in(german), sheet.fonts().regular(), SECTION_SIZE,
                        soft, 0f, inner, group);
            }
        }
        float headline = Sheet.lineHeight(HEADLINE_SIZE);
        sheet.require(2 * CARD_PAD + Math.max(SYMBOL, headline));
        float top = sheet.y();
        float room = top - sheet.bottom();
        float used = 0f;
        int fit = 0;
        for (CardLine line : lines) {
            float next = used + line.before() + Sheet.lineHeight(line.size());
            if (2 * CARD_PAD + Math.max(SYMBOL, next) > room) {
                break;
            }
            used = next;
            fit++;
        }
        // A point goes to the next page whole rather than leave its title behind.
        while (fit < lines.size() && fit > 1 && lines.get(fit).group() > 0
                && lines.get(fit).group() == lines.get(fit - 1).group()) {
            fit--;
            used -= lines.get(fit).before() + Sheet.lineHeight(lines.get(fit).size());
        }
        float panel = 2 * CARD_PAD + Math.max(SYMBOL, used);
        float left = sheet.left();
        Ink fill = Ink.parse(tone.lighter(), "the panel of a card");
        sheet.draw(stream -> {
            fill.fills(stream);
            rounded(stream, left, top - panel, sheet.width(), panel, CARD_RADIUS);
            stream.fill();
        });
        // A card with the headline alone centres it on the symbol, as the HTML card does.
        float lift = fit == 1 && lines.size() == 1 ? (SYMBOL - headline) / 2f : 0f;
        sheet.draw(AnswerSymbol.of(answer.kind(), left + CARD_PAD, top - CARD_PAD, SYMBOL,
                Ink.parse(tone.mark(), "the symbol of a card")));
        float x = left + CARD_PAD + SYMBOL + SYMBOL_GAP;
        float at = top - CARD_PAD - lift;
        for (CardLine line : lines.subList(0, fit)) {
            at -= line.before();
            sheet.show(line.text(), x, at - line.size(), line.face(), line.size(), line.ink());
            at -= Sheet.lineHeight(line.size());
        }
        sheet.down(panel);
        if (fit < lines.size()) {
            sheet.newPage();
            for (int i = fit; i < lines.size(); i++) {
                CardLine line = lines.get(i);
                if (i == fit || line.group() != lines.get(i - 1).group()) {
                    sheet.require(line.before() + height(lines, i));
                }
                sheet.down(line.before());
                sheet.lines(List.of(line.text()), x, line.face(), line.size(), line.ink());
            }
        }
    }

    /** Breaks a text of the card into its lines, the first with air above it. */
    private static void add(List<CardLine> lines, String text, Fonts.Face face, float size,
                            Ink ink, float before, float width, int group) {
        List<String> broken = Sheet.wrap(face.showable(text), face, size, width);
        for (int i = 0; i < broken.size(); i++) {
            lines.add(new CardLine(broken.get(i), face, size, ink, i == 0 ? before : 0f,
                    group));
        }
    }

    /** Returns how tall the lines of the group a line starts are, without the air above. */
    private static float height(List<CardLine> lines, int from) {
        float height = 0f;
        for (int i = from; i < lines.size() && lines.get(i).group() == lines.get(from).group();
             i++) {
            height += Sheet.lineHeight(lines.get(i).size());
        }
        return height;
    }

    /** Adds a rectangle with rounded corners to the path of a page. */
    private static void rounded(PDPageContentStream stream, float x, float y, float width,
                                float height, float r) throws IOException {
        float c = r * 0.5523f;
        float right = x + width;
        float top = y + height;
        stream.moveTo(x + r, y);
        stream.lineTo(right - r, y);
        stream.curveTo(right - r + c, y, right, y + r - c, right, y + r);
        stream.lineTo(right, top - r);
        stream.curveTo(right, top - r + c, right - r + c, top, right - r, top);
        stream.lineTo(x + r, top);
        stream.curveTo(x + r - c, top, x, top - r + c, x, top - r);
        stream.lineTo(x, y + r);
        stream.curveTo(x, y + r - c, x + r - c, y, x + r, y);
        stream.closePath();
    }

    /**
     * One line of the card: its text, its type and colour, the air above it, and the point it
     * belongs to, counted from one; zero for the headline and its sentence.
     */
    private record CardLine(String text, Fonts.Face face, float size, Ink ink, float before,
                            int group) {
    }

    /**
     * Draws the technical appendix of a report that carries an answer, on a page of its own:
     * the verdict, what was judged, the checks, the values in the PDF, the findings and what
     * was done to the bytes before they were read.
     */
    void drawTechnical() {
        sheet.block(ReportWord.APPENDIX.in(language), sheet.left(), sheet.width(),
                sheet.fonts().bold(), TITLE_SIZE, sheet.palette().text());
        sheet.down(4f);
        sheet.rule();
        sheet.down(SECTION_GAP);
        verdict();
        identity();
        checks();
        pages();
        findings();
        provenance();
    }

    private void identity() {
        heading(ReportWord.IDENTITY.in(language));
        for (ReportContent.Line line : ReportContent.identity(outcome, options)) {
            pair(line.label(), line.value(), IDENTITY_SHARE);
        }
    }

    private void checks() {
        heading(ReportWord.CHECKS.in(language));
        for (ValidationOutcome.Block block : outcome.blocks()) {
            sheet.down(4f);
            sheet.require(Sheet.lineHeight(FIELD_SIZE) * 2);
            sheet.block(ReportContent.heading(block.kind(), language), sheet.left(),
                    sheet.width(), sheet.fonts().bold(), FIELD_SIZE, sheet.palette().text());
            for (ValidationOutcome.Row row : block.rows()) {
                pair(ReportContent.resolve(row.label(), language),
                        ReportContent.status(row, language), CHECK_SHARE);
            }
        }
    }

    /** Writes where the values of the invoice stand on the pages of the PDF it came in. */
    private void pages() {
        if (outcome.pages().isEmpty()) {
            return;
        }
        PageComparison pages = outcome.pages().orElseThrow();
        heading(ReportWord.PAGES.in(language));
        sheet.block(ReportWord.PAGES_SCOPE.in(language), sheet.left(), sheet.width(),
                sheet.fonts().regular(), FIELD_SIZE, sheet.palette().muted());
        sheet.down(4f);
        Optional<String> notCompared = ReportContent.notCompared(pages, language);
        if (notCompared.isPresent()) {
            sentence(notCompared.orElseThrow());
            return;
        }
        for (ReportContent.PageLine line : ReportContent.pages(pages, language)) {
            String on = line.onPages(language);
            pair(line.label() + ": " + line.value(),
                    line.result() + (on.isEmpty() ? "" : ", " + on), CHECK_SHARE);
            if (!line.also().isEmpty()) {
                sheet.block(line.also(), sheet.left(), sheet.width(),
                        sheet.fonts().regular(), FIELD_SIZE, sheet.palette().muted());
            }
        }
    }

    private void findings() {
        heading(ReportWord.FINDINGS.in(language));
        if (ReportContent.findings(outcome).isEmpty()) {
            sheet.block(ReportWord.NOTHING_FOUND.in(language), sheet.left(), sheet.width(),
                    sheet.fonts().regular(), FIELD_SIZE, sheet.palette().muted());
            return;
        }
        for (ValidationOutcome.Block block : outcome.blocks()) {
            if (block.findings().isEmpty()) {
                continue;
            }
            engine(ReportContent.heading(block.kind(), language));
            for (ValidationOutcome.Finding finding : ReportContent.findings(block)) {
                finding(finding);
            }
            for (String note : ReportContent.notes(block, language)) {
                sheet.down(FINDING_GAP);
                sheet.block(note, sheet.left(), sheet.width(), sheet.fonts().regular(),
                        FIELD_SIZE, sheet.palette().muted());
            }
        }
        outcome.pages().filter(pages -> !pages.findings().isEmpty()).ifPresent(pages -> {
            engine(ReportWord.PAGES.in(language));
            pages.findings().forEach(this::finding);
        });
    }

    /** Writes the name of an engine over its findings. */
    private void engine(String name) {
        sheet.down(4f);
        sheet.require(Sheet.lineHeight(FIELD_SIZE) * 3);
        sheet.block(name, sheet.left(), sheet.width(), sheet.fonts().bold(), FIELD_SIZE,
                sheet.palette().text());
    }

    private void finding(ValidationOutcome.Finding finding) {
        sheet.down(FINDING_GAP);
        sheet.require(Sheet.lineHeight(FIELD_SIZE) * 2);
        sheet.block(ReportContent.head(finding, language), sheet.left(), sheet.width(),
                sheet.fonts().bold(), FIELD_SIZE, sheet.palette().text());
        String where = ReportContent.where(finding, language);
        if (!where.isEmpty()) {
            sheet.block(where, sheet.left(), sheet.width(), sheet.fonts().regular(),
                    WHERE_SIZE, sheet.palette().muted());
        }
        sheet.block(ReportContent.message(finding, language), sheet.left(), sheet.width(),
                sheet.fonts().regular(), FIELD_SIZE, sheet.palette().text());
    }

    private void provenance() {
        if (outcome.provenance().isEmpty()) {
            return;
        }
        heading(ReportWord.PROVENANCE.in(language));
        for (Text note : outcome.provenance()) {
            sheet.block("— " + ReportContent.resolve(note, language), sheet.left(),
                    sheet.width(), sheet.fonts().regular(), FIELD_SIZE, sheet.palette().text());
        }
    }

    /** Writes a section heading with the rule under it, starting a page where it must. */
    private void heading(String text) {
        sheet.down(SECTION_GAP);
        sheet.require(Sheet.lineHeight(SECTION_SIZE) + Sheet.RULE_HEIGHT + 6f
                + Sheet.lineHeight(FIELD_SIZE));
        sheet.block(text, sheet.left(), sheet.width(), sheet.fonts().bold(), SECTION_SIZE,
                sheet.palette().text());
        sheet.down(2f);
        sheet.rule();
        sheet.down(4f);
    }

    /**
     * Writes a label and a value beside each other, and moves the cursor below them.
     *
     * <p>A pair taller than a whole page is stacked instead. Nothing in a report bounds how
     * long a value is — the label of a check row and the place a finding names both come out
     * of a document a stranger wrote — and a two-column block that did not fit on a page of
     * its own would run off the paper and take what is under it with it.
     */
    private void pair(String label, String value, float labelShare) {
        Fonts.Face face = sheet.fonts().regular();
        float labelWidth = sheet.width() * labelShare - LABEL_GAP;
        float valueWidth = sheet.width() - labelWidth - LABEL_GAP;
        float height = Math.max(Sheet.measure(label, face, FIELD_SIZE, labelWidth),
                Sheet.measure(value, face, FIELD_SIZE, valueWidth));
        if (height > sheet.usableHeight()) {
            sheet.block(label, sheet.left(), sheet.width(), face, FIELD_SIZE,
                    sheet.palette().muted());
            sheet.block(value, sheet.left(), sheet.width(), face, FIELD_SIZE,
                    sheet.palette().text());
            return;
        }
        sheet.require(height);
        float top = sheet.y();
        sheet.blockAt(label, sheet.left(), top, labelWidth, face, FIELD_SIZE,
                sheet.palette().muted());
        sheet.blockAt(value, sheet.left() + labelWidth + LABEL_GAP, top, valueWidth, face,
                FIELD_SIZE, sheet.palette().text());
        sheet.down(height);
    }
}

package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.internal.report.AnswerIcon;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.render.RenderLanguage;
import java.util.List;
import java.util.Optional;

/**
 * The card at the top of the page of {@code esj view} and of the HTML report: the icon of the
 * answer in a filled circle, its headline, and under it only what the headline does not say.
 *
 * <p>A clear answer has nothing under its headline. One point stands as its title, with its
 * text under it in a softer colour; a possible fraud stands as its text alone, which says
 * what to do. Of several points each title is a line, and in the page of {@code esj view} a
 * title opens to its text; three stand open, and the rest under one line that counts them.
 * An answer without points says its one sentence. Nothing of the invoice is on the card: no
 * file name, no seller, no amount, no verdict.
 */
final class AnswerCard {

    /** The rules of the card and of the page around it, the same on both pages. */
    static final String STYLE = """
            :root { color-scheme: light; }
            body { margin: 0; padding: 0; color: #1b2430; background: #eef1f5; min-height: 100vh;
                   font: 16px/1.5 -apple-system, "Segoe UI", Inter, "Helvetica Neue", Arial,
                         sans-serif; }
            .v { max-width: 980px; margin: 0 auto; padding: 28px 24px 40px; }
            .a { display: flex; gap: 18px; align-items: flex-start; padding: 22px 26px;
                 border-radius: 16px; background: linear-gradient(180deg, var(--t1), var(--t2));
                 box-shadow: 0 1px 2px rgba(20, 30, 45, .05); }
            .a.one { align-items: center; }
            .a > div { min-width: 0; }
            .i { flex: none; width: 46px; height: 46px; border-radius: 50%; display: grid;
                 place-items: center; background: var(--c); color: #fff;
                 box-shadow: 0 4px 12px var(--g); }
            .a h1 { margin: 0; font-size: 27px; line-height: 1.25; font-weight: 680;
                    letter-spacing: -.01em; color: var(--k); overflow-wrap: anywhere; }
            .a:not(.one) h1 { margin-top: 5px; }
            .a .s { margin: 6px 0 0; color: #2b3644; overflow-wrap: anywhere; }
            .a .t { margin: 2px 0 0; color: #414c5a; overflow-wrap: anywhere; }
            .a .l { margin: 8px 0 0; padding: 0; list-style: none; }
            .a .l li { margin: 2px 0; color: #2b3644; overflow-wrap: anywhere; }
            .a .l summary { cursor: pointer; list-style: none; color: #2b3644; }
            .a .l summary::-webkit-details-marker { display: none; }
            .a .l summary::after { content: ""; display: inline-block; width: 6px; height: 6px;
                                   margin: 0 0 2px 9px; border: solid var(--k);
                                   border-width: 0 1.6px 1.6px 0; transform: rotate(-45deg);
                                   opacity: .75; }
            .a .l details[open] > summary::after { transform: rotate(45deg); }
            .a .l summary:focus-visible { outline: 2px solid var(--k); outline-offset: 2px;
                                          border-radius: 3px; }
            .a .l p { margin: 2px 0 6px; color: #414c5a; }
            .a .l.open li { margin: 0 0 8px; }
            .a .l.open b { display: block; font-weight: 600; color: #2b3644; }
            .cok { --c: #1f8a56; --k: #14603a; --t1: #e6f6ec; --t2: #dcf2e5;
                   --g: rgba(31, 138, 86, .28); }
            .cwarn { --c: #a86f00; --k: #7a4c00; --t1: #fff6df; --t2: #ffefc9;
                     --g: rgba(208, 138, 0, .28); }
            .cbad { --c: #c8322b; --k: #96201a; --t1: #fdeceb; --t2: #fbdfdd;
                    --g: rgba(200, 50, 43, .28); }
            .cnone { --c: #64748b; --k: #374151; --t1: #f8fafc; --t2: #eef1f5;
                     --g: rgba(100, 116, 139, .25); }
            @media (max-width: 600px) {
              .v { padding: 16px 14px 28px; }
              .a { gap: 14px; padding: 18px; }
              .a h1 { font-size: 22px; }
              .i { width: 38px; height: 38px; }
            }
            @media print {
              body { background: #fff; }
              .a { box-shadow: none; break-inside: avoid; }
            }
            """;

    /** More points than this, and the rest stands folded under one line that counts them. */
    static final int OPEN = 3;

    private AnswerCard() {
    }

    /** How the points of several stand on the card. */
    enum Points {
        /** Each title a line that opens to its text: the page of {@code esj view}. */
        FOLDED,
        /** Each title with its text under it: the report, which is also printed. */
        OPEN
    }

    /**
     * Returns the colour set of the card of an answer.
     *
     * @param kind the token of the kind
     * @return the class of the card
     */
    static String tone(String kind) {
        return switch (kind) {
            case "clear" -> "cok";
            case "review" -> "cwarn";
            case "correction", "do-not-pay" -> "cbad";
            default -> "cnone";
        };
    }

    /**
     * Returns whether the text of a point says nothing more than its title: it is the title
     * with a full stop, or empty.
     *
     * @param point  the point
     * @param german the language
     * @return whether only the title is to be shown
     */
    static boolean titleOnly(ValidationOutcome.AnswerPoint point, boolean german) {
        String title = point.title().in(german);
        String text = point.text().in(german);
        return text.isEmpty() || text.equals(title + ".") || text.equals(title);
    }

    /**
     * Returns a point as one line of text: its title, and its text where that adds anything.
     *
     * @param point  the point
     * @param german the language
     * @return the line
     */
    static String line(ValidationOutcome.AnswerPoint point, boolean german) {
        String title = point.title().in(german);
        return titleOnly(point, german) ? title + "."
                : title + ". " + point.text().in(german);
    }

    /**
     * Writes the card of an answer.
     *
     * @param out      where it is written
     * @param kind     the token of the kind
     * @param headline the headline
     * @param points   the points
     * @param sentence the one sentence of an answer without points, where there is one
     * @param language the language
     * @param mode     how several points stand
     */
    static void write(StringBuilder out, String kind, String headline,
                      List<ValidationOutcome.AnswerPoint> points, Optional<String> sentence,
                      RenderLanguage language, Points mode) {
        write(out, kind, headline, points, sentence, Optional.empty(), language, mode);
    }

    /**
     * Writes the card of an answer without points, with a second, softer sentence that says
     * what to do.
     *
     * @param out      where it is written
     * @param kind     the token of the kind
     * @param headline the headline
     * @param points   the points
     * @param sentence the one sentence of an answer without points, where there is one
     * @param then     what to do, under the sentence, where there is something
     * @param language the language
     * @param mode     how several points stand
     */
    static void write(StringBuilder out, String kind, String headline,
                      List<ValidationOutcome.AnswerPoint> points, Optional<String> sentence,
                      Optional<String> then, RenderLanguage language, Points mode) {
        boolean german = language == RenderLanguage.GERMAN;
        boolean one = points.isEmpty() && sentence.isEmpty() && then.isEmpty();
        out.append("<section class=\"a ").append(tone(kind)).append(one ? " one" : "")
                .append("\" aria-labelledby=\"answer\">\n<span class=\"i\">")
                .append(AnswerIcon.inline(kind, 24)).append("</span>\n<div>\n<h1 id=\"answer\">")
                .append(escape(headline)).append("</h1>\n");
        List<ValidationOutcome.AnswerPoint> listed = points;
        if (points.isEmpty()) {
            sentence.ifPresent(said -> out.append("<p class=\"s\">").append(escape(said))
                    .append("</p>\n"));
            then.ifPresent(said -> out.append("<p class=\"t\">").append(escape(said))
                    .append("</p>\n"));
        } else if ("do-not-pay".equals(kind)) {
            // A possible fraud says what to do, and that is its text.
            out.append("<p class=\"s\">").append(escape(points.get(0).text().in(german)))
                    .append("</p>\n");
            listed = points.subList(1, points.size());
        } else if (points.size() == 1) {
            ValidationOutcome.AnswerPoint point = points.get(0);
            out.append("<p class=\"s\">").append(escape(point.title().in(german)))
                    .append("</p>\n");
            if (!titleOnly(point, german)) {
                out.append("<p class=\"t\">").append(escape(point.text().in(german)))
                        .append("</p>\n");
            }
            listed = List.of();
        }
        if (listed.isEmpty()) {
            // Nothing more.
        } else if (mode == Points.OPEN) {
            out.append("<ul class=\"l open\">\n");
            for (ValidationOutcome.AnswerPoint point : listed) {
                out.append("<li><b>").append(escape(point.title().in(german))).append("</b>");
                if (!titleOnly(point, german)) {
                    out.append(escape(point.text().in(german)));
                }
                out.append("</li>\n");
            }
            out.append("</ul>\n");
        } else {
            int open = listed.size() > OPEN ? OPEN : listed.size();
            out.append("<ul class=\"l\">\n");
            folded(out, listed.subList(0, open), german);
            if (open < listed.size()) {
                out.append("<li><details><summary>").append(escape(ViewWord.MORE.in(language,
                        List.of(Integer.toString(listed.size() - open))))).append("</summary>\n")
                        .append("<ul class=\"l\">\n");
                folded(out, listed.subList(open, listed.size()), german);
                out.append("</ul>\n</details></li>\n");
            }
            out.append("</ul>\n");
        }
        out.append("</div>\n</section>\n");
    }

    private static void folded(StringBuilder out, List<ValidationOutcome.AnswerPoint> points,
                               boolean german) {
        for (ValidationOutcome.AnswerPoint point : points) {
            if (titleOnly(point, german)) {
                out.append("<li>").append(escape(point.title().in(german))).append("</li>\n");
            } else {
                out.append("<li><details><summary>").append(escape(point.title().in(german)))
                        .append("</summary><p>").append(escape(point.text().in(german)))
                        .append("</p></details></li>\n");
            }
        }
    }

    private static String escape(String text) {
        return ReportHtml.escape(ReportContent.plain(text));
    }
}

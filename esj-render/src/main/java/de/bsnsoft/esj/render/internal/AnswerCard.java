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

    /** The colour of the text on a card: the sentence, and the title of a point. */
    static final String TEXT = "#2b3644";

    /** The softer colour of the text of a point, under its title. */
    static final String SOFT = "#414c5a";

    /**
     * The colours of an answer, in one place for the HTML card and the PDF report: the
     * colour of its symbol, the dark colour of its headline, the two light colours of the
     * panel from top to bottom, and the glow under the symbol.
     */
    enum Tone {
        /** A valid e-invoice. */
        OK("cok", "#1f8a56", "#14603a", "#e6f6ec", "#dcf2e5", "rgba(31, 138, 86, .28)"),
        /** Points to check. */
        WARN("cwarn", "#a86f00", "#7a4c00", "#fff6df", "#ffefc9", "rgba(208, 138, 0, .28)"),
        /** A correction, or a possible fraud. */
        BAD("cbad", "#c8322b", "#96201a", "#fdeceb", "#fbdfdd", "rgba(200, 50, 43, .28)"),
        /** No e-invoice, or checked in part. */
        NONE("cnone", "#64748b", "#374151", "#f8fafc", "#eef1f5", "rgba(100, 116, 139, .25)");

        private final String css;
        private final String mark;
        private final String dark;
        private final String light;
        private final String lighter;
        private final String glow;

        Tone(String css, String mark, String dark, String light, String lighter, String glow) {
            this.css = css;
            this.mark = mark;
            this.dark = dark;
            this.light = light;
            this.lighter = lighter;
            this.glow = glow;
        }

        /** Returns the class of the card in the HTML page. */
        String css() {
            return css;
        }

        /** Returns the colour of the symbol, as {@code #rrggbb}. */
        String mark() {
            return mark;
        }

        /** Returns the colour of the headline, as {@code #rrggbb}. */
        String dark() {
            return dark;
        }

        /** Returns the upper light colour of the panel, where the HTML card starts its fade. */
        String light() {
            return light;
        }

        /**
         * Returns the lower light colour of the panel, where the HTML card ends its fade, and
         * the flat fill of the card in the PDF report.
         */
        String lighter() {
            return lighter;
        }

        /** Returns the rule of the HTML card for this tone. */
        private String rule() {
            String head = "." + css + " { ";
            return head + "--c: " + mark + "; --k: " + dark + "; --t1: " + light + "; --t2: "
                    + lighter + ";\n" + " ".repeat(head.length()) + "--g: " + glow
                    + "; }\n";
        }

        /**
         * Returns the tone of the card of an answer.
         *
         * @param kind the token of the kind
         * @return the tone
         */
        static Tone of(String kind) {
            return switch (kind) {
                case "clear" -> OK;
                case "review" -> WARN;
                case "correction", "do-not-pay" -> BAD;
                default -> NONE;
            };
        }
    }

    /** The rules of the card and of the page around it, the same on both pages. */
    static final String STYLE = style("""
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
            .a .s { margin: 6px 0 0; color: %TEXT%; overflow-wrap: anywhere; }
            .a .s.pt { font-weight: 600; }
            .a .t { margin: 2px 0 0; color: %SOFT%; overflow-wrap: anywhere; }
            .a .l { margin: 8px 0 0; padding: 0; list-style: none; }
            .a .l li { margin: 2px 0; color: %TEXT%; overflow-wrap: anywhere; }
            .a .l > li, .a .l summary { font-weight: 600; }
            .a .l summary { cursor: pointer; list-style: none; color: %TEXT%; }
            .a .l summary.m { font-weight: 400; }
            .a .l summary::-webkit-details-marker { display: none; }
            .a .l summary::after { content: ""; display: inline-block; width: 6px; height: 6px;
                                   margin: 0 0 2px 9px; border: solid var(--k);
                                   border-width: 0 1.6px 1.6px 0; transform: rotate(-45deg);
                                   opacity: .75; }
            .a .l details[open] > summary::after { transform: rotate(45deg); }
            .a .l summary:focus-visible { outline: 2px solid var(--k); outline-offset: 2px;
                                          border-radius: 3px; }
            .a .l p { margin: 2px 0 6px; color: %SOFT%; font-weight: 400; }
            .a .l.open li { margin: 0 0 8px; font-weight: 400; }
            .a .l.open b { display: block; font-weight: 600; color: %TEXT%; }
            %TONES%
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
            """);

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
        return Tone.of(kind).css();
    }

    /** Fills the colours of one place into the rules of the card. */
    private static String style(String rules) {
        StringBuilder tones = new StringBuilder();
        for (Tone tone : Tone.values()) {
            tones.append(tone.rule());
        }
        return rules.replace("%TEXT%", TEXT).replace("%SOFT%", SOFT)
                .replace("%TONES%\n", tones);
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
            out.append("<p class=\"s pt\">").append(escape(point.title().in(german)))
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
                String more = ViewWord.MORE.in(language,
                        List.of(Integer.toString(listed.size() - open)));
                out.append("<li><details><summary class=\"m\">").append(escape(more))
                        .append("</summary>\n<ul class=\"l\">\n");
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

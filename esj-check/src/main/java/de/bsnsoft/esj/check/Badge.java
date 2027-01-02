package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.check.internal.BadgeGlyphs;
import de.bsnsoft.esj.check.internal.Sentences;
import de.bsnsoft.esj.internal.report.AnswerIcon;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;

/**
 * Draws an {@link Answer} as a small picture of one line, which any software can show beside
 * an invoice: an icon, the headline, a thin line and {@code ESJ}.
 *
 * <p>Every badge has the same size, in both languages and for every kind of answer: the line
 * stands where the longest headline leaves room for it. Software can place a badge once and
 * swap it without moving anything.
 *
 * <p>The picture is an SVG file that holds everything it needs: no script, no link, no font,
 * no style sheet, nothing it would load. The text is drawn as outlines of Liberation Sans
 * (SIL Open Font License 1.1), so that it looks the same everywhere. Nothing of the invoice
 * goes into it: the title is the headline, the description says what was checked and which
 * version of ESJ checked it. The same answer gives the same bytes.
 *
 * <p>A badge belongs into the software of the one who received the invoice. A badge that its
 * sender printed on an invoice proves nothing.
 */
@Preview
public final class Badge {

    /** How a badge looks: on a light ground or on a dark one. */
    @Preview
    public enum Appearance {
        /** Dark ink on a light ground. */
        LIGHT,
        /** Light ink on a dark ground. */
        DARK
    }

    /** The height of a badge, in pixels. */
    public static final int HEIGHT = 28;

    /** Where the headline starts, right of the icon. */
    private static final double TEXT_X = 32;

    /** The baseline of the headline. */
    private static final double BASELINE = 18.6;

    /** The size of the headline. */
    private static final double SIZE = 13;

    /** The least space between the end of a headline and the line before the mark. */
    static final double GAP = 9;

    /** Where the line before the mark stands on every badge. */
    static final double LINE = line();

    private static final String VERSION = version();

    private Badge() {
    }

    /**
     * Draws a badge.
     *
     * @param answer     the answer
     * @param language   the language of its words
     * @param appearance light or dark
     * @return the SVG document, in UTF-8 when written as bytes
     */
    public static String svg(Answer answer, AnswerLanguage language, Appearance appearance) {
        Objects.requireNonNull(answer, "answer");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(appearance, "appearance");
        String[] colours = colours(answer.kind(), appearance);
        String ink = colours[0];
        String ground = colours[1];
        String edge = colours[2];
        String text = answer.headline().in(language);
        BadgeGlyphs.Run headline = BadgeGlyphs.run(BadgeGlyphs.Face.BOLD, text, TEXT_X,
                BASELINE, SIZE);
        // Every badge has one width: the one the widest headline needs, of every kind in
        // both languages and up to 99 points. Only a headline wider than that, of a hundred
        // points or more, makes its badge wider.
        double line = Math.max(LINE, Math.rint(headline.end() + GAP) + .5);
        BadgeGlyphs.Run mark = BadgeGlyphs.run(BadgeGlyphs.Face.REGULAR, "ESJ", line + 8.5,
                18.4, 12);
        int width = (int) Math.rint(mark.end() + 9);
        String description = answer.checked().in(language) + " ESJ " + VERSION + ".";
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" + width + "\" height=\""
                + HEIGHT + "\" viewBox=\"0 0 " + width + " " + HEIGHT + "\" role=\"img\""
                // No id: two badges inlined in one page would share it. The label carries
                // the text, title and desc stay for the tools that read those.
                + " aria-label=\"" + escape(text) + " (ESJ)\">\n"
                + "<title>" + escape(text) + " (ESJ)</title>\n"
                + "<desc>" + escape(description) + "</desc>\n"
                + "<rect x=\".5\" y=\".5\" width=\"" + (width - 1) + "\" height=\""
                + (HEIGHT - 1) + "\" rx=\"6.5\" fill=\"" + ground + "\" stroke=\"" + edge
                + "\"/>\n"
                + "<path d=\"M" + BadgeGlyphs.number(line) + " 7V21\" stroke=\"" + edge
                + "\"/>\n"
                + "<g transform=\"translate(9 6)\" fill=\"none\" stroke=\"" + ink + "\""
                + " stroke-width=\"1.8\" stroke-linecap=\"round\" stroke-linejoin=\"round\">"
                + AnswerIcon.of(answer.kind().token()) + "</g>\n"
                + "<path fill=\"" + ink + "\" d=\"" + headline.path() + mark.path() + "\"/>\n"
                + "</svg>\n";
    }

    /**
     * Returns the colours of a badge: the ink, the ground and the edge.
     *
     * @param kind       the kind of the answer
     * @param appearance light or dark
     * @return three colours as {@code #rrggbb}
     */
    public static String[] colours(AnswerKind kind, Appearance appearance) {
        boolean dark = appearance == Appearance.DARK;
        return switch (kind) {
            case CLEAR -> dark ? new String[] {"#a8e0b8", "#14301f", "#3f7d55"}
                    : new String[] {"#14532d", "#e9f7ee", "#86c79b"};
            case REVIEW -> dark ? new String[] {"#f5d583", "#33270c", "#86692a"}
                    : new String[] {"#713f12", "#fff6dd", "#dcb45a"};
            case CORRECTION, DO_NOT_PAY -> dark ? new String[] {"#f6b5b5", "#3a1717", "#8f4646"}
                    : new String[] {"#8a1c1c", "#fdeeee", "#e2a0a0"};
            case NO_INVOICE, PARTIAL -> dark ? new String[] {"#cfd5dc", "#262b31", "#5b6570"}
                    : new String[] {"#3f4650", "#f2f4f6", "#b4bcc6"};
        };
    }

    /**
     * Returns where the line before the mark stands: behind the widest headline of every
     * kind, in both languages, of up to 99 points.
     */
    private static double line() {
        double widest = 0;
        for (AnswerLanguage language : AnswerLanguage.values()) {
            for (AnswerKind kind : AnswerKind.values()) {
                for (int points : kind == AnswerKind.REVIEW ? new int[] {1, 99} : new int[] {1}) {
                    widest = Math.max(widest, width(Sentences.headline(kind, points)
                            .in(language)));
                }
            }
            widest = Math.max(widest, width(Sentences.headline(AnswerKind.NO_INVOICE,
                    Optional.of(NoInvoiceReason.PASSWORD), 0).in(language)));
        }
        return Math.rint(widest + GAP) + .5;
    }

    /** Returns where a headline ends. */
    static double width(String headline) {
        return BadgeGlyphs.run(BadgeGlyphs.Face.BOLD, headline, TEXT_X, BASELINE, SIZE).end();
    }

    private static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static String version() {
        Properties properties = new Properties();
        try (InputStream in = Badge.class.getResourceAsStream(
                "/de/bsnsoft/esj/check/version.properties")) {
            if (in == null) {
                return "unknown";
            }
            properties.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return properties.getProperty("version", "unknown");
    }
}

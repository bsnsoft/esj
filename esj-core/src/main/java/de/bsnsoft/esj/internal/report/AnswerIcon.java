package de.bsnsoft.esj.internal.report;

/**
 * The icons of the six answers for the person who received an invoice: strokes in a square
 * of 16, without colour, so that the badge, the report and the page of {@code esj view}
 * draw the same picture in the colours of their own.
 */
public final class AnswerIcon {

    private AnswerIcon() {
    }

    /**
     * Returns the SVG elements of an icon, to be drawn inside a group that gives the stroke.
     *
     * @param kind {@code clear}, {@code review}, {@code correction}, {@code do-not-pay},
     *             {@code no-invoice} or {@code partial}
     * @return the elements
     * @throws IllegalArgumentException for another word
     */
    public static String of(String kind) {
        return switch (kind) {
            case "clear" -> "<path d=\"M2.5 8.6 6.2 12.3 13.5 4.2\"/>";
            case "review" -> "<path d=\"M1.3 8C3 5 5.3 3.5 8 3.5S13 5 14.7 8C13 11 10.7 12.5 8"
                    + " 12.5S3 11 1.3 8Z\"/><circle cx=\"8\" cy=\"8\" r=\"2\"/>";
            case "correction" -> "<circle cx=\"8\" cy=\"8\" r=\"6.2\"/><path d=\"M5.7 5.7"
                    + " 10.3 10.3M10.3 5.7 5.7 10.3\"/>";
            case "do-not-pay" -> "<path d=\"M7.1 2.4a1 1 0 0 1 1.8 0l5.8 10.4a1 1 0 0 1-.9 1.5H2.2a1"
                    + " 1 0 0 1-.9-1.5Z\"/><path d=\"M8 6.2V9.4\"/><path d=\"M8 11.8V11.9\"/>";
            case "no-invoice" -> "<path d=\"M9.5 1.8H4.3a1 1 0 0 0-1 1V13.2a1 1 0 0 0 1 1H11.7a1"
                    + " 1 0 0 0 1-1V5Z\"/><path d=\"M9.5 1.8V5H12.7\"/>";
            case "partial" -> "<circle cx=\"8\" cy=\"8\" r=\"6.2\"/><path d=\"M8 4.5V8L10.3"
                    + " 9.8\"/>";
            default -> throw new IllegalArgumentException("no answer is called " + kind);
        };
    }

    /**
     * Returns the icon as an inline SVG for an HTML page, drawn in the colour of the text
     * around it and hidden from a screen reader, which reads the headline beside it.
     *
     * @param kind the kind of the answer, as {@link #of(String)} names it
     * @param size the width and height in CSS pixels
     * @return the element
     */
    public static String inline(String kind, int size) {
        return "<svg class=\"answer-icon\" width=\"" + size + "\" height=\"" + size
                + "\" viewBox=\"0 0 16 16\" aria-hidden=\"true\" focusable=\"false\">"
                + "<g fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.8\""
                + " stroke-linecap=\"round\" stroke-linejoin=\"round\">" + of(kind)
                + "</g></svg>";
    }
}

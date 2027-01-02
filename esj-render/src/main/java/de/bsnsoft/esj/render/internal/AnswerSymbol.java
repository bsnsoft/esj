package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.internal.report.AnswerIcon;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDPageContentStream;

/**
 * The symbol of an answer on a PDF page: a filled circle in the colour of the answer, and in
 * it the strokes of {@link AnswerIcon} in white.
 *
 * <p>The strokes are read from the same SVG elements the HTML card and the badge draw, so the
 * three show one picture. They use what those elements use and nothing more: the path
 * commands {@code M L H V C S A Z}, upper and lower case, and circles.
 */
final class AnswerSymbol {

    /** The side of the square the strokes of an icon are drawn in. */
    private static final float GRID = 16f;

    /** The width of a stroke on that grid, as the HTML card draws it. */
    private static final float STROKE = 1.8f;

    /** How much of the circle the icon takes: 24 pixels of 46 in the HTML card. */
    private static final float ICON_SHARE = 24f / 46f;

    private static final Pattern PATH = Pattern.compile("<path d=\"([^\"]*)\"/>");
    private static final Pattern CIRCLE =
            Pattern.compile("<circle cx=\"([^\"]*)\" cy=\"([^\"]*)\" r=\"([^\"]*)\"/>");
    private static final Pattern TOKEN =
            Pattern.compile("[MmLlHhVvCcSsAaZz]|-?(?:\\d+\\.?\\d*|\\.\\d+)");

    private AnswerSymbol() {
    }

    /**
     * Returns the picture of the symbol of an answer.
     *
     * @param kind     the token of the kind
     * @param left     the left edge of the circle
     * @param top      the top edge of the circle
     * @param diameter its diameter
     * @param fill     the colour of the circle
     * @return what draws it
     */
    static Sheet.Picture of(String kind, float left, float top, float diameter, Ink fill) {
        String icon = AnswerIcon.of(kind);
        return stream -> {
            float radius = diameter / 2f;
            fill.fills(stream);
            circle(stream, left + radius, top - radius, radius);
            stream.fill();
            float side = diameter * ICON_SHARE;
            float unit = side / GRID;
            float x0 = left + (diameter - side) / 2f;
            float y0 = top - (diameter - side) / 2f;
            Ink.WHITE.strokes(stream);
            stream.setLineWidth(STROKE * unit);
            stream.setLineCapStyle(1);
            stream.setLineJoinStyle(1);
            Matcher circles = CIRCLE.matcher(icon);
            while (circles.find()) {
                circle(stream, x0 + number(circles.group(1)) * unit,
                        y0 - number(circles.group(2)) * unit, number(circles.group(3)) * unit);
                stream.stroke();
            }
            Matcher paths = PATH.matcher(icon);
            while (paths.find()) {
                new Pen(stream, x0, y0, unit).trace(paths.group(1));
                stream.stroke();
            }
        };
    }

    private static float number(String text) {
        return Float.parseFloat(text);
    }

    /** Adds a circle to the path of a page, as four Bézier curves. */
    private static void circle(PDPageContentStream stream, float cx, float cy, float r)
            throws IOException {
        float c = r * 0.5523f;
        stream.moveTo(cx + r, cy);
        stream.curveTo(cx + r, cy + c, cx + c, cy + r, cx, cy + r);
        stream.curveTo(cx - c, cy + r, cx - r, cy + c, cx - r, cy);
        stream.curveTo(cx - r, cy - c, cx - c, cy - r, cx, cy - r);
        stream.curveTo(cx + c, cy - r, cx + r, cy - c, cx + r, cy);
        stream.closePath();
    }

    /** Follows the commands of one SVG path, in the coordinates of the grid. */
    private static final class Pen {

        private final PDPageContentStream stream;
        private final float left;
        private final float top;
        private final float unit;
        private float x;
        private float y;
        private float startX;
        private float startY;
        private float controlX;
        private float controlY;
        private boolean curved;

        Pen(PDPageContentStream stream, float left, float top, float unit) {
            this.stream = stream;
            this.left = left;
            this.top = top;
            this.unit = unit;
        }

        void trace(String d) throws IOException {
            List<String> tokens = new ArrayList<>();
            Matcher matcher = TOKEN.matcher(d);
            while (matcher.find()) {
                tokens.add(matcher.group());
            }
            char command = 'M';
            int i = 0;
            while (i < tokens.size()) {
                String token = tokens.get(i);
                if (Character.isLetter(token.charAt(0))) {
                    command = token.charAt(0);
                    i++;
                    if (command == 'Z' || command == 'z') {
                        stream.closePath();
                        x = startX;
                        y = startY;
                        curved = false;
                        continue;
                    }
                }
                i = step(command, tokens, i);
                // After a move, further pairs are lines.
                if (command == 'M') {
                    command = 'L';
                } else if (command == 'm') {
                    command = 'l';
                }
            }
        }

        private int step(char command, List<String> t, int i) throws IOException {
            boolean relative = Character.isLowerCase(command);
            float bx = relative ? x : 0f;
            float by = relative ? y : 0f;
            switch (Character.toUpperCase(command)) {
                case 'M' -> {
                    x = bx + f(t, i);
                    y = by + f(t, i + 1);
                    startX = x;
                    startY = y;
                    stream.moveTo(px(x), py(y));
                    curved = false;
                    return i + 2;
                }
                case 'L' -> {
                    x = bx + f(t, i);
                    y = by + f(t, i + 1);
                    stream.lineTo(px(x), py(y));
                    curved = false;
                    return i + 2;
                }
                case 'H' -> {
                    x = bx + f(t, i);
                    stream.lineTo(px(x), py(y));
                    curved = false;
                    return i + 1;
                }
                case 'V' -> {
                    y = by + f(t, i);
                    stream.lineTo(px(x), py(y));
                    curved = false;
                    return i + 1;
                }
                case 'C' -> {
                    curve(bx + f(t, i), by + f(t, i + 1), bx + f(t, i + 2), by + f(t, i + 3),
                            bx + f(t, i + 4), by + f(t, i + 5));
                    return i + 6;
                }
                case 'S' -> {
                    float x1 = curved ? 2 * x - controlX : x;
                    float y1 = curved ? 2 * y - controlY : y;
                    curve(x1, y1, bx + f(t, i), by + f(t, i + 1), bx + f(t, i + 2),
                            by + f(t, i + 3));
                    return i + 4;
                }
                case 'A' -> {
                    arc(f(t, i), f(t, i + 1), f(t, i + 3) != 0, f(t, i + 4) != 0,
                            bx + f(t, i + 5), by + f(t, i + 6));
                    return i + 7;
                }
                default -> throw new IllegalStateException("no path command " + command);
            }
        }

        private void curve(float x1, float y1, float x2, float y2, float x3, float y3)
                throws IOException {
            stream.curveTo(px(x1), py(y1), px(x2), py(y2), px(x3), py(y3));
            controlX = x2;
            controlY = y2;
            x = x3;
            y = y3;
            curved = true;
        }

        /** Draws an elliptical arc of the SVG kind, without rotation, as Bézier curves. */
        private void arc(float rx, float ry, boolean large, boolean sweep, float ex, float ey)
                throws IOException {
            double x1 = x;
            double y1 = y;
            if (rx == 0 || ry == 0 || (x1 == ex && y1 == ey)) {
                stream.lineTo(px(ex), py(ey));
                x = ex;
                y = ey;
                curved = false;
                return;
            }
            double a = Math.abs(rx);
            double b = Math.abs(ry);
            double dx = (x1 - ex) / 2;
            double dy = (y1 - ey) / 2;
            double scale = dx * dx / (a * a) + dy * dy / (b * b);
            if (scale > 1) {
                a *= Math.sqrt(scale);
                b *= Math.sqrt(scale);
            }
            double numerator = a * a * b * b - a * a * dy * dy - b * b * dx * dx;
            double factor = Math.sqrt(Math.max(0, numerator
                    / (a * a * dy * dy + b * b * dx * dx)));
            if (large == sweep) {
                factor = -factor;
            }
            double cx = factor * a * dy / b + (x1 + ex) / 2;
            double cy = -factor * b * dx / a + (y1 + ey) / 2;
            double start = Math.atan2((y1 - cy) / b, (x1 - cx) / a);
            double end = Math.atan2((ey - cy) / b, (ex - cx) / a);
            double delta = end - start;
            if (sweep && delta < 0) {
                delta += 2 * Math.PI;
            } else if (!sweep && delta > 0) {
                delta -= 2 * Math.PI;
            }
            int parts = (int) Math.ceil(Math.abs(delta) / (Math.PI / 2));
            double step = delta / parts;
            double k = 4.0 / 3.0 * Math.tan(step / 4);
            double angle = start;
            for (int n = 0; n < parts; n++) {
                double next = angle + step;
                double cos1 = Math.cos(angle);
                double sin1 = Math.sin(angle);
                double cos2 = Math.cos(next);
                double sin2 = Math.sin(next);
                curve((float) (cx + a * (cos1 - k * sin1)), (float) (cy + b * (sin1 + k * cos1)),
                        (float) (cx + a * (cos2 + k * sin2)), (float) (cy + b * (sin2 - k * cos2)),
                        (float) (cx + a * cos2), (float) (cy + b * sin2));
                angle = next;
            }
            x = ex;
            y = ey;
            curved = false;
        }

        private static float f(List<String> tokens, int i) {
            return Float.parseFloat(tokens.get(i));
        }

        private float px(float gridX) {
            return left + gridX * unit;
        }

        private float py(float gridY) {
            return top - gridY * unit;
        }
    }
}

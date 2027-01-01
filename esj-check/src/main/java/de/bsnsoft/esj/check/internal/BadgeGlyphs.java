package de.bsnsoft.esj.check.internal;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The outlines of the characters the badge is written with, from Liberation Sans, so that a
 * badge draws its text as paths and needs no font where it is shown.
 *
 * <p>{@code dist/artwork/Glyphs.java} writes the file, in units of the font with the y axis
 * pointing down; a test makes it again and compares.
 */
public final class BadgeGlyphs {

    /** The file of outlines. */
    static final String RESOURCE = "/de/bsnsoft/esj/check/badge/glyphs.txt";

    /** The faces. */
    public enum Face {
        /** Liberation Sans Bold. */
        BOLD('B'),
        /** Liberation Sans Regular. */
        REGULAR('R');

        private final char tag;

        Face(char tag) {
            this.tag = tag;
        }
    }

    private record Glyph(int advance, String outline) {
    }

    private static final Map<Face, Map<Integer, Glyph>> GLYPHS = new HashMap<>();
    private static final Map<Face, Integer> UNITS = new HashMap<>();

    static {
        try (InputStream in = BadgeGlyphs.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " is missing from the build");
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8));
            for (Face face : Face.values()) {
                GLYPHS.put(face, new HashMap<>());
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#") || line.isBlank()) {
                    continue;
                }
                String[] parts = line.split(" ", 4);
                Face face = parts[0].charAt(0) == 'B' ? Face.BOLD : Face.REGULAR;
                if ("em".equals(parts[1])) {
                    UNITS.put(face, Integer.parseInt(parts[2]));
                } else {
                    GLYPHS.get(face).put(Integer.parseInt(parts[1], 16),
                            new Glyph(Integer.parseInt(parts[2]),
                                    parts.length > 3 ? parts[3] : ""));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private BadgeGlyphs() {
    }

    /**
     * Tells whether every character of a text has an outline in a face.
     *
     * @param face the face
     * @param text the text
     * @return whether it can be drawn
     */
    public static boolean covers(Face face, String text) {
        return text.codePoints().allMatch(GLYPHS.get(face)::containsKey);
    }

    /**
     * A run of text drawn as a path.
     *
     * @param path the path data, in the coordinates of the picture
     * @param end  where the next character would begin
     */
    public record Run(String path, double end) {
    }

    /**
     * Draws a text as a path.
     *
     * @param face     the face
     * @param text     the text
     * @param x        where it begins
     * @param baseline where its baseline is
     * @param size     the size of the face
     * @return the path and where it ends
     * @throws IllegalArgumentException where a character has no outline
     */
    public static Run run(Face face, String text, double x, double baseline, double size) {
        double scale = size / UNITS.get(face);
        StringBuilder path = new StringBuilder();
        double at = x;
        for (int code : text.codePoints().toArray()) {
            Glyph glyph = GLYPHS.get(face).get(code);
            if (glyph == null) {
                throw new IllegalArgumentException("the badge has no outline for U+"
                        + Integer.toHexString(code));
            }
            transform(glyph.outline(), at, baseline, scale, path);
            at += glyph.advance() * scale;
        }
        return new Run(path.toString(), at);
    }

    private static void transform(String outline, double x, double y, double scale,
                                  StringBuilder out) {
        int i = 0;
        while (i < outline.length()) {
            char command = outline.charAt(i++);
            out.append(command);
            int count = switch (command) {
                case 'M', 'L' -> 1;
                case 'Q' -> 2;
                case 'C' -> 3;
                default -> 0;
            };
            for (int point = 0; point < count; point++) {
                for (int axis = 0; axis < 2; axis++) {
                    int start = i;
                    while (i < outline.length() && outline.charAt(i) != ' '
                            && !Character.isLetter(outline.charAt(i))) {
                        i++;
                    }
                    int value = Integer.parseInt(outline.substring(start, i));
                    if (i < outline.length() && outline.charAt(i) == ' ') {
                        i++;
                    }
                    double shown = (axis == 0 ? x : y) + value * scale;
                    if (point > 0 || axis > 0) {
                        out.append(' ');
                    }
                    out.append(number(shown));
                }
            }
        }
    }

    /**
     * Writes a number as a path writes it: at most two decimals, without trailing zeros.
     *
     * @param value the number
     * @return the text
     */
    public static String number(double value) {
        String text = new BigDecimal(value).setScale(2, RoundingMode.HALF_EVEN)
                .stripTrailingZeros().toPlainString();
        return "-0".equals(text) ? "0" : text;
    }
}

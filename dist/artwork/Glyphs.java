import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.PathIterator;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;

/**
 * Writes the outlines of the characters the badge of esj-check draws, so that a badge needs
 * no font where it is shown.
 *
 *     java dist/artwork/Glyphs.java            writes the file into esj-check
 *     java dist/artwork/Glyphs.java --print    prints it instead
 *
 * run from the root of the repository with a JDK of 17 or later. The outlines come from the
 * two faces of Liberation Sans that esj-render carries, under the SIL Open Font License 1.1,
 * and only for the characters listed below. They are taken at the size of one em, in units
 * of the font, so that every number is an integer, and with the y axis pointing down, as in
 * SVG. A test of esj-check runs this file and compares what it prints with the file it
 * wrote.
 *
 * One line per character and face: the face ({@code B} bold, {@code R} regular), the code
 * point in hexadecimal, the advance width, and the outline as the path commands M, L, Q and
 * Z with their coordinates.
 */
public final class Glyphs {

    /** The faces, from the resources of esj-render. */
    private static final String FONTS =
            "esj-render/src/main/resources/de/bsnsoft/esj/render/fonts/";

    /** Where the outlines go. */
    private static final Path TARGET = Path.of(
            "esj-check/src/main/resources/de/bsnsoft/esj/check/badge/glyphs.txt");

    /**
     * Every character a headline of the badge or its mark is written with: the letters of
     * the fourteen headlines in German and English, the digits of a number of points, and the
     * punctuation between them.
     */
    private static final String CHARACTERS = "Keine Auffälligkeiten"
            + "Bitte ansehen: Punkte Punkt"
            + "Berichtigung anfordern"
            + "Keine E-Rechnung gefunden"
            + "Nur teilweise geprüft"
            + "No issues found"
            + "Please review: points point"
            + "Ask for a correction"
            + "No e-invoice found"
            + "Only partly checked"
            + "Nicht zahlen: Konto prüfen"
            + "Do not pay: check the account"
            + "PDF mit Passwort"
            + "PDF with a password"
            + "0123456789"
            + "ESJ";

    public static void main(String[] args) throws Exception {
        String text = glyphs();
        if (args.length > 0 && "--print".equals(args[0])) {
            System.out.print(text);
        } else {
            Files.writeString(TARGET, text, StandardCharsets.UTF_8);
        }
    }

    static String glyphs() throws IOException, java.awt.FontFormatException {
        TreeSet<Integer> codes = new TreeSet<>();
        CHARACTERS.codePoints().forEach(codes::add);
        StringBuilder out = new StringBuilder();
        out.append("# Outlines of Liberation Sans (SIL Open Font License 1.1), made by")
                .append(" dist/artwork/Glyphs.java.\n");
        face(out, 'B', "LiberationSans-Bold.ttf", codes);
        face(out, 'R', "LiberationSans-Regular.ttf", codes);
        return out.toString();
    }

    private static void face(StringBuilder out, char tag, String file, TreeSet<Integer> codes)
            throws IOException, java.awt.FontFormatException {
        byte[] bytes = Files.readAllBytes(Path.of(FONTS + file));
        int units = unitsPerEm(bytes);
        out.append(tag).append(" em ").append(units).append('\n');
        Font font = Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(bytes))
                .deriveFont((float) units);
        FontRenderContext context = new FontRenderContext(new AffineTransform(), false, true);
        for (int code : codes) {
            if (code == ' ') {
                GlyphVector space = font.createGlyphVector(context, " ");
                out.append(tag).append(' ').append(Integer.toHexString(code)).append(' ')
                        .append(integer(space.getGlyphMetrics(0).getAdvance())).append('\n');
                continue;
            }
            GlyphVector glyph = font.createGlyphVector(context,
                    new String(Character.toChars(code)));
            out.append(tag).append(' ').append(Integer.toHexString(code)).append(' ')
                    .append(integer(glyph.getGlyphMetrics(0).getAdvance())).append(' ')
                    .append(path(glyph.getGlyphOutline(0).getPathIterator(null))).append('\n');
        }
    }

    private static String path(PathIterator it) {
        StringBuilder path = new StringBuilder();
        float[] c = new float[6];
        while (!it.isDone()) {
            switch (it.currentSegment(c)) {
                case PathIterator.SEG_MOVETO -> path.append('M').append(points(c, 1));
                case PathIterator.SEG_LINETO -> path.append('L').append(points(c, 1));
                case PathIterator.SEG_QUADTO -> path.append('Q').append(points(c, 2));
                case PathIterator.SEG_CUBICTO -> path.append('C').append(points(c, 3));
                case PathIterator.SEG_CLOSE -> path.append('Z');
                default -> throw new IllegalStateException("unknown segment");
            }
            it.next();
        }
        return path.toString();
    }

    private static String points(float[] c, int count) {
        StringBuilder points = new StringBuilder();
        for (int i = 0; i < count * 2; i++) {
            points.append(i == 0 ? "" : " ").append(integer(c[i]));
        }
        return points.toString();
    }

    private static int integer(float value) {
        return Math.round(value);
    }

    /** Reads unitsPerEm from the table head, which AWT does not tell. */
    private static int unitsPerEm(byte[] font) {
        ByteBuffer buffer = ByteBuffer.wrap(font);
        int tables = buffer.getShort(4) & 0xffff;
        for (int i = 0; i < tables; i++) {
            int entry = 12 + 16 * i;
            String tag = new String(font, entry, 4, StandardCharsets.US_ASCII);
            if (tag.equals("head")) {
                return buffer.getShort(buffer.getInt(entry + 8) + 18) & 0xffff;
            }
        }
        throw new IllegalStateException("the font has no table head");
    }
}

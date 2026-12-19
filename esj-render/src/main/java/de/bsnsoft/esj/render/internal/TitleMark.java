package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.render.InvoiceMark;
import de.bsnsoft.esj.render.RenderLanguage;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDPageContentStream;

/**
 * The mark of a hybrid invoice at the right end of the title row: a page symbol and the
 * words <i>EN 16931:2017 via ESJ</i>, as {@link InvoiceMark} describes it.
 *
 * <p>It stands beside the first line of the title and ends with the text of the page. The
 * title keeps {@link #TITLE_AIR} points of white before it: its first line is set in what
 * is left of the width, and the lines after it run at the full width under the mark, whose
 * lower edge ends above their capitals. Where that would leave the title less than half of
 * the width, or would cut its first word, the mark takes a row of its own at the right,
 * directly over the title; and where the text is narrower than the mark itself there is no
 * mark, because there is no place for it that is not printed matter or margin.
 *
 * <p>The symbol is drawn from the paths of the application icon, {@code dist/desktop/esj.svg},
 * on its grid of 256 units. A curve of the icon is an arc of eight units there and a Bézier
 * curve here.
 *
 * <p>The whole of it is a link to the project. That link is the one annotation and the one
 * action a rendering carries, and its address is a constant: nothing of a document and
 * nothing of a template reaches it.
 *
 * @param framed        whether it is drawn in a frame on a ground of its own
 * @param standard      the standard and the year of its edition, as the bold face writes it
 * @param tool          the tool, as the regular face writes it
 * @param standardWidth how wide the first is
 * @param textWidth     how wide the two are together
 * @param ink           the colour of the frame, the symbol and the standard
 * @param description   what the link leads to, in the language of the page
 */
record TitleMark(boolean framed, String standard, String tool, float standardWidth,
                 float textWidth, Ink ink, String description) {

    /** Where the mark leads. */
    static final String PROJECT = "https://github.com/bsnsoft/esj";

    /** The white between the title and the mark. */
    static final float TITLE_AIR = 12f;

    /** The white between a mark on a row of its own and the title under it. */
    private static final float ROW_GAP = 4f;

    /** The least contrast on white paper at which small type is read, as WCAG 2 has it. */
    private static final double READABLE = 4.5;

    /** How tall the frame is. */
    private static final float FRAME_HEIGHT = 17f;

    /** How far it is rounded at its corners. */
    private static final float FRAME_RADIUS = 2.6f;

    /** The line the frame is drawn with. */
    private static final float FRAME_LINE = 0.9f;

    /** How far over the baseline of the title the middle of the frame is. */
    private static final float FRAME_MIDDLE = 6.7f;

    /** How wide the filled field at the left end of the frame is. */
    private static final float FIELD_WIDTH = 17.5f;

    /** The white left and right of the words in the frame. */
    private static final float FRAME_AIR = 6f;

    /** The type size in the frame. */
    private static final float FRAMED_SIZE = 8.8f;

    /** How far the baseline of the words is over the lower edge of the frame. */
    private static final float FRAMED_BASELINE = 5.5f;

    /** The side of the icon's grid in the frame. */
    private static final float FRAMED_SYMBOL = 14f;

    /** How far the left edge of that grid is from the one of the frame. */
    private static final float FRAMED_SYMBOL_X = 1.75f;

    /** How far its lower edge is over the one of the frame. */
    private static final float FRAMED_SYMBOL_Y = 1.6f;

    /** The side of the icon's grid without a frame. */
    private static final float PLAIN_SYMBOL = 14.5f;

    /** How much of that grid is under the baseline of the title. */
    private static final float PLAIN_SYMBOL_DROP = 0.27f;

    /** The type size without a frame. */
    private static final float PLAIN_SIZE = 9f;

    /** The white between the symbol and the words without a frame. */
    private static final float PLAIN_GAP = 3.5f;

    /** The side of the icon's grid in its own units. */
    private static final float GRID = 256f;

    /** Where on that grid the page of the symbol begins, its line included. */
    private static final float PAGE_LEFT = 44f;

    /** How wide the page of the symbol is there, its line included. */
    private static final float PAGE_WIDTH = 168f;

    /** Where it ends at the top, counted from the top of the grid. */
    private static final float PAGE_TOP = 14f;

    /** Where it ends at the bottom. */
    private static final float PAGE_BOTTOM = 242f;

    /**
     * How much heavier than in the icon the lines are in the frame. The icon is drawn for a
     * screen at many times this size, and its lines would be hairlines here.
     */
    private static final float FRAMED_WEIGHT = 1.25f;

    /** The same without a frame, where the lines are dark on light and look heavier. */
    private static final float PLAIN_WEIGHT = 1.15f;

    /** The shadow of the folded corner, where the page of the symbol is white paper. */
    private static final Ink FOLD = new Ink(0xd7 / 255f, 0xdc / 255f, 0xe2 / 255f);

    /** How far the control points of a quarter circle are from its ends, per unit of radius. */
    private static final float ARC = 0.5523f;

    /**
     * Returns the mark of a document.
     *
     * @param look     how it is drawn
     * @param edition  the {@code semanticModel} of the document
     * @param language the language of the rendering
     * @param fonts    the faces of the rendering
     * @param palette  the colours of the rendering
     * @return the mark, or {@code null} where the look is neither framed nor plain
     */
    static TitleMark of(InvoiceMark look, String edition, RenderLanguage language,
                        Fonts fonts, Palette palette) {
        if (look != InvoiceMark.FRAMED && look != InvoiceMark.PLAIN) {
            return null;
        }
        boolean framed = look == InvoiceMark.FRAMED;
        float size = framed ? FRAMED_SIZE : PLAIN_SIZE;
        String standard = fonts.bold().line("EN 16931:" + year(edition));
        String tool = fonts.regular().line(" via ESJ");
        float standardWidth = fonts.bold().width(standard, size);
        Ink ink = palette.heading().contrastOnWhite() < READABLE
                ? palette.text() : palette.heading();
        return new TitleMark(framed, standard, tool, standardWidth,
                standardWidth + fonts.regular().width(tool, size), ink,
                Word.MARK_LINK.in(language));
    }

    /**
     * Returns the year of an edition, which the edition grammar puts behind the first colon:
     * {@code 2017} for {@code EN16931-1:2017+A1:2019/AC:2020}.
     */
    private static String year(String edition) {
        int from = edition.indexOf(':') + 1;
        return edition.substring(from, from + 4);
    }

    /** Returns how wide the mark is. */
    float width() {
        return framed ? FIELD_WIDTH + FRAME_AIR + textWidth + FRAME_AIR
                : PLAIN_SYMBOL * PAGE_WIDTH / GRID + PLAIN_GAP + textWidth;
    }

    /** Returns how far the mark reaches over the baseline of the title. */
    float above() {
        return framed ? FRAME_MIDDLE + (FRAME_HEIGHT + FRAME_LINE) / 2f
                : PLAIN_SYMBOL * (1f - PLAIN_SYMBOL_DROP - PAGE_TOP / GRID);
    }

    /** Returns how far it reaches under that baseline. */
    float below() {
        return framed ? (FRAME_HEIGHT + FRAME_LINE) / 2f - FRAME_MIDDLE
                : PLAIN_SYMBOL * (PLAIN_SYMBOL_DROP - 1f + PAGE_BOTTOM / GRID);
    }

    /**
     * Writes the title at the cursor, at the full width of the text or beside the mark, and
     * draws the mark. The mark and the first line of the title are on one page.
     *
     * @param sheet the sheet
     * @param title the title
     * @param size  the type size of the title
     * @param color the colour of the title
     */
    void title(Sheet sheet, String title, float size, Ink color) {
        Fonts.Face face = sheet.fonts().bold();
        float line = Sheet.lineHeight(size);
        float beside = sheet.width() - width() - TITLE_AIR;
        if (beside >= sheet.width() / 2f
                && Sheet.holdsFirstWord(face.showable(title), face, size, beside)) {
            sheet.require(Math.max(line, size + below()));
            float baseline = sheet.y() - size;
            List<String> lines = Sheet.wrap(face.showable(title), face, size, beside,
                    sheet.width());
            // The title first: whoever reads the text out of the file gets it in this order.
            sheet.lines(lines.subList(0, 1), sheet.left(), face, size, color);
            draw(sheet, baseline);
            sheet.lines(lines.subList(1, lines.size()), sheet.left(), face, size, color);
            return;
        }
        if (width() <= sheet.width()) {
            float row = above() + below() + ROW_GAP;
            sheet.require(row + line);
            draw(sheet, sheet.y() - above());
            sheet.down(row);
        }
        sheet.block(title, sheet.left(), sheet.width(), face, size, color);
    }

    /**
     * Draws the mark at the right edge of the text, for a title on a baseline, and makes
     * the place it takes the link.
     */
    private void draw(Sheet sheet, float baseline) {
        float left = sheet.right() - width();
        if (framed) {
            framed(sheet, left, baseline);
        } else {
            plain(sheet, left, baseline);
        }
        sheet.link(left, baseline - below(), width(), above() + below(), PROJECT, description);
    }

    private void framed(Sheet sheet, float left, float baseline) {
        // The line of the frame is centred on its path, so the path stands half a line
        // inside the text: the frame ends where the text ends.
        float inset = FRAME_LINE / 2f;
        float x = left + inset;
        float width = width() - FRAME_LINE;
        float y = baseline + FRAME_MIDDLE - FRAME_HEIGHT / 2f;
        sheet.draw(stream -> {
            Ink.WHITE.fills(stream);
            frame(stream, x, y, width);
            stream.fill();
            ink.fills(stream);
            field(stream, x, y);
            stream.fill();
            symbol(stream, x + FRAMED_SYMBOL_X, y + FRAMED_SYMBOL_Y, FRAMED_SYMBOL,
                    FRAMED_WEIGHT, Ink.WHITE, ink, ink);
            ink.strokes(stream);
            stream.setLineWidth(FRAME_LINE);
            frame(stream, x, y, width);
            stream.stroke();
        });
        words(sheet, left + FIELD_WIDTH + FRAME_AIR, y + FRAMED_BASELINE, FRAMED_SIZE);
    }

    private void plain(Sheet sheet, float left, float baseline) {
        sheet.draw(stream -> symbol(stream, left - PLAIN_SYMBOL * PAGE_LEFT / GRID,
                baseline - PLAIN_SYMBOL * PLAIN_SYMBOL_DROP, PLAIN_SYMBOL, PLAIN_WEIGHT, ink,
                Ink.WHITE, FOLD));
        words(sheet, left + PLAIN_SYMBOL * PAGE_WIDTH / GRID + PLAIN_GAP, baseline,
                PLAIN_SIZE);
    }

    private void words(Sheet sheet, float x, float baseline, float size) {
        sheet.show(standard, x, baseline, sheet.fonts().bold(), size, ink);
        sheet.show(tool, x + standardWidth, baseline, sheet.fonts().regular(), size,
                sheet.palette().muted());
    }

    /** Adds the path of the frame: a rectangle with rounded corners. */
    private static void frame(PDPageContentStream stream, float x, float y, float width)
            throws IOException {
        float right = x + width;
        float top = y + FRAME_HEIGHT;
        float r = FRAME_RADIUS;
        float c = r * (1f - ARC);
        stream.moveTo(x + r, y);
        stream.lineTo(right - r, y);
        stream.curveTo(right - c, y, right, y + c, right, y + r);
        stream.lineTo(right, top - r);
        stream.curveTo(right, top - c, right - c, top, right - r, top);
        stream.lineTo(x + r, top);
        stream.curveTo(x + c, top, x, top - c, x, top - r);
        stream.lineTo(x, y + r);
        stream.curveTo(x, y + c, x + c, y, x + r, y);
        stream.closePath();
    }

    /** Adds the path of the filled field, which has the two left corners of the frame. */
    private static void field(PDPageContentStream stream, float x, float y)
            throws IOException {
        float top = y + FRAME_HEIGHT;
        float r = FRAME_RADIUS;
        float c = r * (1f - ARC);
        stream.moveTo(x + FIELD_WIDTH, y);
        stream.lineTo(x + FIELD_WIDTH, top);
        stream.lineTo(x + r, top);
        stream.curveTo(x + c, top, x, top - c, x, top - r);
        stream.lineTo(x, y + r);
        stream.curveTo(x, y + c, x + c, y, x + r, y);
        stream.closePath();
    }

    /**
     * Draws the symbol: a page with a folded corner and a pair of braces on it.
     *
     * @param stream the content of the page
     * @param x      the left edge of the icon's grid
     * @param y      its lower edge
     * @param side   how long a side of the grid is
     * @param weight how much heavier than in the icon the lines are
     * @param line   the colour of the lines
     * @param paper  the colour of the page
     * @param fold   the colour of the folded corner
     * @throws IOException if the page cannot be written to
     */
    private static void symbol(PDPageContentStream stream, float x, float y, float side,
                               float weight, Ink line, Ink paper, Ink fold) throws IOException {
        Grid grid = new Grid(stream, x, y + side, side / GRID);
        stream.setLineJoinStyle(1);
        stream.setLineCapStyle(1);
        line.strokes(stream);

        stream.setLineWidth(12f * weight * side / GRID);
        paper.fills(stream);
        grid.move(58, 20);
        grid.line(158, 20);
        grid.line(206, 68);
        grid.line(206, 228);
        grid.curve(206, 232.4f, 202.4f, 236, 198, 236);
        grid.line(58, 236);
        grid.curve(53.6f, 236, 50, 232.4f, 50, 228);
        grid.line(50, 28);
        grid.curve(50, 23.6f, 53.6f, 20, 58, 20);
        stream.closeAndFillAndStroke();

        fold.fills(stream);
        grid.move(158, 20);
        grid.line(158, 60);
        grid.curve(158, 64.4f, 161.6f, 68, 166, 68);
        grid.line(206, 68);
        stream.closeAndFillAndStroke();

        stream.setLineWidth(14f * weight * side / GRID);
        brace(grid, 0, 1);
        brace(grid, GRID, -1);
        stream.stroke();
    }

    /** Adds the left brace, or with -1 and the width of the grid its mirror image. */
    private static void brace(Grid grid, float at, float way) throws IOException {
        grid.move(at + way * 106, 98);
        grid.curve(at + way * 94, 98, at + way * 88, 104, at + way * 88, 116);
        grid.line(at + way * 88, 132);
        grid.curve(at + way * 88, 140, at + way * 84, 144, at + way * 76, 144);
        grid.curve(at + way * 84, 144, at + way * 88, 148, at + way * 88, 156);
        grid.line(at + way * 88, 172);
        grid.curve(at + way * 88, 184, at + way * 94, 190, at + way * 106, 190);
    }

    /**
     * The grid of the icon on the page. Its y runs down, as the one of the icon file does.
     *
     * @param stream the content of the page
     * @param left   the x of its left edge
     * @param top    the y of its upper edge
     * @param unit   how long one unit of it is
     */
    private record Grid(PDPageContentStream stream, float left, float top, float unit) {

        void move(float x, float y) throws IOException {
            stream.moveTo(left + x * unit, top - y * unit);
        }

        void line(float x, float y) throws IOException {
            stream.lineTo(left + x * unit, top - y * unit);
        }

        void curve(float x1, float y1, float x2, float y2, float x3, float y3)
                throws IOException {
            stream.curveTo(left + x1 * unit, top - y1 * unit, left + x2 * unit,
                    top - y2 * unit, left + x3 * unit, top - y3 * unit);
        }
    }
}

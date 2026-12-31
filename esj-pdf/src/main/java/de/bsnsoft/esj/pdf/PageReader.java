package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.pdf.ContentLexer.Token;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.cos.COSString;

/**
 * Reads which glyphs a page shows, and where.
 *
 * <p>This runs the text operators of a page, of the forms it draws and of the appearances
 * of its annotations, and it is no renderer: it follows the coordinate system and the text
 * state, and takes nothing else from the page than the codes that are shown. It draws no
 * glyph, opens no font program and decodes no image.
 *
 * <p>The library has an engine for the same work and a text extraction on top of it. Both
 * load the fonts, see {@link PageFont} for what that means here; the engine keeps clipping
 * paths, colours and colour spaces this check has no use for, recurses into every form and
 * every glyph of a font of drawings, and the text extraction compares glyphs with one
 * another in ways that take the square of their number. A bound can be put around such a
 * thing, and a bound inside it cannot. Here every operator and every glyph passes the
 * {@link PageBudget}.
 *
 * <p>Glyphs a person does not see are kept apart: text drawn without ink, outside the part
 * of the page a viewer shows or outside the box of its form, lower or narrower than a point,
 * fully transparent, or on a layer that is switched off. Text in the colour of its
 * background, under a picture or behind a clipping path is taken for visible.
 *
 * <p>What a page shows besides text is not read either, and is noted: pictures and how much
 * of the page they take, and how many lines and curves are drawn, because letters may be
 * drawn as outlines.
 */
final class PageReader {

    /** How deep forms may lie in one another. */
    private static final int MAX_DEPTH = 16;

    /** How many graphics states may be saved at a time. */
    private static final int MAX_SAVED = 512;

    /** How many operands one operator may have. */
    private static final int MAX_OPERANDS = 65_536;

    /**
     * How many bytes of strings one operator may have. A page has fewer glyphs, whatever
     * font they are written in.
     */
    private static final int MAX_STRINGS = 1024 * 1024;

    /** How many annotations of one page are looked at. */
    private static final int MAX_ANNOTATIONS = 1000;

    /** How many fonts one check reads. */
    private static final int MAX_FONTS = 512;

    /** How many entries the maps of all fonts of one check may hold together. */
    private static final int MAX_FONT_ENTRIES = 500_000;

    /** How many decoded bytes of forms are kept, for the letterhead on every page. */
    private static final int MAX_KEPT = 2 * 1024 * 1024;

    /**
     * The smallest text a person sees, in points: this high, and its letters this wide. It
     * is so on a page of A4 or a larger one; a smaller page is looked at from closer by.
     */
    private static final double SMALLEST = 1;
    private static final double LONG_SIDE_OF_A4 = 842;

    /**
     * How many lines and curves a page may carry before they may be writing: the frame of a
     * table and the marks for folding are fewer, and letters drawn as outlines are more.
     */
    private static final int MANY_SEGMENTS = 200;

    /** The visible characters below which a page under a picture is a picture. */
    private static final int FEW_CHARACTERS = 200;

    /** How many fields of a form may lie above one another. */
    private static final int MAX_PARENTS = 16;

    /** Farther out than this, a number is no place on a page. */
    private static final double FAR = 1e6;

    private static final double[] IDENTITY = {1, 0, 0, 1, 0, 0};

    private static final byte NUMBER = 1;
    private static final byte STRING = 2;

    private static final int ANNOTATION_HIDDEN = 2 | 32;

    /** The flag of a button that keeps no state (PDF 32000-1, table 226). */
    private static final int PUSH_BUTTON = 1 << 16;

    private static final COSName PROPERTIES = COSName.PROPERTIES;
    private static final COSName POPUP = COSName.getPDFName("Popup");
    private static final COSName FREE_TEXT = COSName.getPDFName("FreeText");
    private static final COSName TEXT_FIELD = COSName.getPDFName("Tx");
    private static final COSName CHOICE_FIELD = COSName.getPDFName("Ch");
    private static final COSName BUTTON_FIELD = COSName.getPDFName("Btn");

    /** The inside of a form whose box has no extent: no place is in it. */
    private static final double[] NOWHERE = {0, 0, -1, -1};

    private final PageStreams streams;
    private final PageBudget budget;
    private final PageLayers layers;
    private final boolean redrawsFields;
    private final Map<COSDictionary, Map<String, COSName>> keys = new IdentityHashMap<>();
    private final PageFont.Entries entries = new PageFont.Entries(MAX_FONT_ENTRIES);
    private final Map<COSDictionary, PageFont> fonts = new IdentityHashMap<>();
    private final Map<COSStream, AttachmentContent> kept = new IdentityHashMap<>();
    private long keptBytes;

    private final ContentLexer.Bytes strings = new ContentLexer.Bytes();
    private final List<String> names = new ArrayList<>();
    private byte[] kinds = new byte[64];
    private double[] numbers = new double[64];
    private int[] stringEnds = new int[64];
    private int operands;

    private final Deque<COSStream> open = new ArrayDeque<>();
    private Deque<State> saved = new ArrayDeque<>();
    private State state = new State();
    private double[] text = IDENTITY.clone();
    private double[] line = IDENTITY.clone();
    private int marked;
    private int hiddenFrom;
    private int hidden;

    private PageTree.Page page;
    private PageGlyphs glyphs;
    /** The part of the page the text has to be in to be seen, as its four sides. */
    private double[] clip;
    /** The smallest text of this page a person sees, in the units of the page. */
    private double smallest;
    private int seen;
    private int unseen;
    private int segments;
    private int pending;
    private double pictured;
    private boolean fields;
    private boolean cutOff;

    /**
     * Creates a reader.
     *
     * @param streams       decodes what the pages consist of
     * @param layers        the layers of the document
     * @param redrawsFields whether the file asks a viewer to draw the form fields itself, so
     *                      that nobody sees what the file draws for them
     * @param budget        the budget of the check
     */
    PageReader(PageStreams streams, PageLayers layers, boolean redrawsFields,
               PageBudget budget) {
        this.streams = streams;
        this.layers = layers;
        this.redrawsFields = redrawsFields;
        this.budget = budget;
    }

    /** The part of the graphics state that decides where text goes and whether it shows. */
    private static final class State implements Cloneable {

        private double[] matrix = IDENTITY;
        private PageFont font;
        private double size;
        private double characterSpace;
        private double wordSpace;
        private double stretch = 1;
        private double leading;
        private double rise;
        private int mode;
        private double fill = 1;
        private double stroke = 1;

        State copy() {
            try {
                // The matrix is replaced and never written into, so the copy may share it.
                return (State) clone();
            } catch (CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }
    }

    /**
     * What came of reading one page.
     *
     * @param hasText  whether a person sees text on it
     * @param drawn    whether it shows what may be writing and is no text: a picture, or as
     *                 many lines and curves as outlines of letters have
     * @param picture  whether it is a picture: one lies over half of it, and what a person
     *                 sees as text beside it is a stamp or less than what is hidden behind
     * @param fields   whether it carries form fields or notes whose text a viewer draws
     * @param complete whether all of it was read
     */
    record Outcome(boolean hasText, boolean drawn, boolean picture, boolean fields,
                   boolean complete) {
    }

    /**
     * Reads one page.
     *
     * @param next the page
     * @param into where its glyphs go, emptied first
     * @return what came of it
     */
    Outcome read(PageTree.Page next, PageGlyphs into) {
        page = next;
        glyphs = into;
        glyphs.clear();
        clip = next.crop();
        double[] crop = next.crop();
        double side = Math.max(crop[2] - crop[0], crop[3] - crop[1]);
        smallest = SMALLEST * Math.min(1 / next.unit(), side / LONG_SIDE_OF_A4);
        seen = 0;
        unseen = 0;
        segments = 0;
        pictured = 0;
        fields = false;
        cutOff = false;
        marked = 0;
        hiddenFrom = 0;
        hidden = 0;
        open.clear();
        begin(IDENTITY);
        contents(next.dictionary().getDictionaryObject(COSName.CONTENTS), next.resources());
        annotations(next.dictionary().getCOSArray(COSName.ANNOTS));
        double paper = (crop[2] - crop[0]) * (crop[3] - crop[1]);
        return new Outcome(seen > 0, pictured > 0 || segments > MANY_SEGMENTS,
                pictured >= paper / 2 && (seen < unseen || seen < FEW_CHARACTERS), fields,
                !cutOff);
    }

    /** Puts the graphics state back to what it is at the beginning of a page. */
    private void begin(double[] matrix) {
        state = new State();
        state.matrix = matrix;
        saved = new ArrayDeque<>();
        text = IDENTITY.clone();
        line = IDENTITY.clone();
        operands = 0;
        pending = 0;
        strings.clear();
        names.clear();
    }

    /**
     * Runs the content of the page. It may be written as several streams, and an operator
     * and its operands may stand in two of them, so the operands outlive a stream.
     */
    private void contents(COSBase contents, COSDictionary resources) {
        if (contents instanceof COSStream one) {
            run(one, resources);
        } else if (contents instanceof COSArray several) {
            for (int i = 0; i < several.size(); i++) {
                budget.operator();
                if (several.getObject(i) instanceof COSStream one) {
                    run(one, resources);
                }
            }
        }
    }

    // ---- content streams -----------------------------------------------------------------

    private void run(COSStream stream, COSDictionary resources) {
        AttachmentContent content = kept.get(stream);
        if (content == null) {
            content = streams.decode(stream, PageStreams.MAX_CONTENT);
            if (content == null) {
                cutOff = true;
                return;
            }
            if (!open.isEmpty() && keptBytes + content.length() <= MAX_KEPT) {
                kept.put(stream, content);
                keptBytes += content.length();
            }
        }
        cutOff |= content.truncated();
        ContentLexer lexer = new ContentLexer(content.array(), strings, budget);
        for (Token token = lexer.next(); token != Token.END; token = lexer.next()) {
            budget.step();
            switch (token) {
                case NUMBER -> operand(NUMBER, lexer.value());
                case STRING -> operand(STRING, 0);
                case NAME -> {
                    if (names.size() < 16) {
                        names.add(lexer.name());
                    }
                }
                case WORD -> {
                    if (lexer.isWord("true") || lexer.isWord("false")
                            || lexer.isWord("null")) {
                        continue;
                    }
                    budget.operator();
                    operator(lexer.operator(), lexer, resources);
                    operands = 0;
                    strings.clear();
                    names.clear();
                }
                default -> {
                    // Brackets: the strings and numbers of an array follow one another.
                }
            }
        }
    }

    private void operand(byte kind, double number) {
        if (operands == MAX_OPERANDS || strings.size() > MAX_STRINGS) {
            strings.cut(operands == 0 ? 0 : stringEnds[operands - 1]);
            cutOff = true;
            return;
        }
        if (operands == kinds.length) {
            kinds = Arrays.copyOf(kinds, operands * 2);
            numbers = Arrays.copyOf(numbers, operands * 2);
            stringEnds = Arrays.copyOf(stringEnds, operands * 2);
        }
        kinds[operands] = kind;
        numbers[operands] = number;
        stringEnds[operands] = strings.size();
        operands++;
    }

    /** Returns one of the last numbers before an operator, counted from the end. */
    private double number(int fromEnd) {
        int at = operands - 1 - fromEnd;
        return at >= 0 && kinds[at] == NUMBER ? numbers[at] : 0;
    }

    private static final int SAVE = ContentLexer.packed("q");
    private static final int RESTORE = ContentLexer.packed("Q");
    private static final int CONCATENATE = ContentLexer.packed("cm");
    private static final int GRAPHICS_STATE = ContentLexer.packed("gs");
    private static final int BEGIN_TEXT = ContentLexer.packed("BT");
    private static final int CHARACTER_SPACE = ContentLexer.packed("Tc");
    private static final int WORD_SPACE = ContentLexer.packed("Tw");
    private static final int STRETCH = ContentLexer.packed("Tz");
    private static final int LEADING = ContentLexer.packed("TL");
    private static final int FONT = ContentLexer.packed("Tf");
    private static final int MODE = ContentLexer.packed("Tr");
    private static final int RISE = ContentLexer.packed("Ts");
    private static final int MOVE = ContentLexer.packed("Td");
    private static final int MOVE_AND_LEAD = ContentLexer.packed("TD");
    private static final int TEXT_MATRIX = ContentLexer.packed("Tm");
    private static final int NEXT_LINE = ContentLexer.packed("T*");
    private static final int SHOW = ContentLexer.packed("Tj");
    private static final int SHOW_ARRAY = ContentLexer.packed("TJ");
    private static final int NEXT_AND_SHOW = ContentLexer.packed("'");
    private static final int SPACE_AND_SHOW = ContentLexer.packed("\"");
    private static final int DRAW = ContentLexer.packed("Do");
    private static final int IMAGE = ContentLexer.packed("ID");
    private static final int MARK = ContentLexer.packed("BMC");
    private static final int MARK_WITH = ContentLexer.packed("BDC");
    private static final int END_MARK = ContentLexer.packed("EMC");
    private static final int LINE = ContentLexer.packed("l");
    private static final int CURVE = ContentLexer.packed("c");
    private static final int CURVE_FROM = ContentLexer.packed("v");
    private static final int CURVE_TO = ContentLexer.packed("y");
    private static final int RECTANGLE = ContentLexer.packed("re");
    private static final int NO_PAINT = ContentLexer.packed("n");
    private static final int[] PAINT = {ContentLexer.packed("f"), ContentLexer.packed("F"),
            ContentLexer.packed("f*"), ContentLexer.packed("B"), ContentLexer.packed("B*"),
            ContentLexer.packed("b"), ContentLexer.packed("b*"), ContentLexer.packed("S"),
            ContentLexer.packed("s")};

    private void operator(int operator, ContentLexer lexer, COSDictionary resources) {
        if (operator == SHOW) {
            show();
        } else if (operator == SHOW_ARRAY) {
            show();
        } else if (operator == NEXT_AND_SHOW) {
            move(0, -state.leading);
            show();
        } else if (operator == SPACE_AND_SHOW) {
            state.wordSpace = number(2);
            state.characterSpace = number(1);
            move(0, -state.leading);
            // The two numbers before the string are spaces and no adjustment.
            for (int i = 0; i < operands; i++) {
                numbers[i] = 0;
            }
            show();
        } else if (operator == MOVE) {
            move(number(1), number(0));
        } else if (operator == MOVE_AND_LEAD) {
            state.leading = -number(0);
            move(number(1), number(0));
        } else if (operator == NEXT_LINE) {
            move(0, -state.leading);
        } else if (operator == TEXT_MATRIX) {
            line = operandMatrix();
            text = line.clone();
        } else if (operator == BEGIN_TEXT) {
            text = IDENTITY.clone();
            line = IDENTITY.clone();
        } else if (operator == FONT) {
            state.font = names.isEmpty() ? null
                    : font(resource(resources, COSName.FONT, last(names)));
            state.size = number(0);
        } else if (operator == CHARACTER_SPACE) {
            state.characterSpace = number(0);
        } else if (operator == WORD_SPACE) {
            state.wordSpace = number(0);
        } else if (operator == STRETCH) {
            state.stretch = number(0) / 100;
        } else if (operator == LEADING) {
            state.leading = number(0);
        } else if (operator == RISE) {
            state.rise = number(0);
        } else if (operator == MODE) {
            state.mode = (int) number(0);
        } else if (operator == SAVE) {
            save();
        } else if (operator == RESTORE) {
            if (!saved.isEmpty()) {
                state = saved.pop();
            }
        } else if (operator == CONCATENATE) {
            state.matrix = multiply(operandMatrix(), state.matrix);
        } else if (operator == GRAPHICS_STATE) {
            graphicsState(resource(resources, COSName.EXT_G_STATE, last(names)));
        } else if (operator == DRAW) {
            draw(resource(resources, COSName.XOBJECT, last(names)), resources);
        } else if (operator == IMAGE) {
            lexer.skipImageData();
            picture();
        } else if (operator == MARK) {
            marked++;
        } else if (operator == MARK_WITH) {
            marked++;
            if (hiddenFrom == 0 && names.size() >= 2 && "OC".equals(names.get(0))
                    && layers.hidden(resource(resources, PROPERTIES, names.get(1)))) {
                hiddenFrom = marked;
            }
        } else if (operator == END_MARK) {
            if (marked > 0) {
                if (hiddenFrom == marked) {
                    hiddenFrom = 0;
                }
                marked--;
            }
        } else if (operator == LINE || operator == CURVE || operator == CURVE_FROM
                || operator == CURVE_TO || operator == RECTANGLE) {
            pending++;
        } else if (operator == NO_PAINT) {
            pending = 0;
        } else if (pending > 0) {
            for (int paint : PAINT) {
                if (operator == paint) {
                    segments += hidden() ? 0 : pending;
                    pending = 0;
                }
            }
        }
    }

    /** Tells whether what is drawn now lies on a layer nobody sees. */
    private boolean hidden() {
        return hidden > 0 || hiddenFrom > 0;
    }

    /**
     * Notes a picture. What it shows is not looked at, and how much of the page it takes is:
     * the unit square under the matrix, as far as it is on the page.
     */
    private void picture() {
        double[] matrix = state.matrix;
        double[] sides = intersection(bounds(new double[] {0, 0, 1, 1}, matrix), clip);
        double shown = Math.max(0, sides[2] - sides[0]) * Math.max(0, sides[3] - sides[1]);
        double area = Math.min(shown,
                Math.abs(matrix[0] * matrix[3] - matrix[1] * matrix[2]));
        if (!hidden() && state.fill > 0 && area > 0) {
            pictured += area;
        }
    }

    private void save() {
        if (saved.size() == MAX_SAVED) {
            throw new PageBudget.Reached("a page saves more than " + MAX_SAVED
                    + " graphics states without restoring them");
        }
        saved.push(state.copy());
    }

    private double[] operandMatrix() {
        double[] matrix = new double[6];
        for (int i = 0; i < 6; i++) {
            matrix[i] = number(5 - i);
        }
        return matrix;
    }

    private void graphicsState(COSBase base) {
        if (!(base instanceof COSDictionary dictionary)) {
            return;
        }
        if (dictionary.getDictionaryObject(COSName.CA_NS) instanceof COSNumber number) {
            state.fill = number.floatValue();
        }
        if (dictionary.getDictionaryObject(COSName.CA) instanceof COSNumber number) {
            state.stroke = number.floatValue();
        }
        COSArray font = dictionary.getCOSArray(COSName.FONT);
        if (font != null && font.size() == 2 && font.getObject(1) instanceof COSNumber size) {
            state.font = font(font.getObject(0));
            state.size = size.floatValue();
        }
    }

    // ---- forms and annotations -----------------------------------------------------------

    private void draw(COSBase object, COSDictionary resources) {
        if (!(object instanceof COSStream stream)) {
            return;
        }
        if (!COSName.FORM.equals(stream.getCOSName(COSName.SUBTYPE))) {
            picture();
            return;
        }
        boolean hide = layers.hidden(stream.getDictionaryObject(COSName.OC))
                || stream.getCOSDictionary(COSName.GROUP) != null && state.fill <= 0;
        double[] matrix = matrix(stream.getCOSArray(COSName.MATRIX));
        form(stream, multiply(matrix, state.matrix), resources, hide);
    }

    /** Runs a form in a state of its own, and comes back to the state there was. */
    private void form(COSStream form, double[] matrix, COSDictionary resources, boolean hide) {
        if (open.contains(form)) {
            // A form that draws itself. A viewer leaves the inner one out as well.
            return;
        }
        if (open.size() == MAX_DEPTH) {
            cutOff = true;
            return;
        }
        State outer = state;
        Deque<State> outerSaved = saved;
        double[] outerText = text;
        double[] outerLine = line;
        double[] outerClip = clip;
        int outerMarked = marked;
        int outerHiddenFrom = hiddenFrom;
        state = outer.copy();
        state.matrix = matrix;
        clip = inside(form, matrix);
        if (form.getCOSDictionary(COSName.GROUP) != null) {
            state.fill = 1;
            state.stroke = 1;
        }
        saved = new ArrayDeque<>(2);
        text = IDENTITY.clone();
        line = IDENTITY.clone();
        operands = 0;
        strings.clear();
        names.clear();
        hidden += hide ? 1 : 0;
        open.push(form);
        COSDictionary own = form.getCOSDictionary(COSName.RESOURCES);
        run(form, own != null ? own : resources);
        open.pop();
        hidden -= hide ? 1 : 0;
        state = outer;
        saved = outerSaved;
        text = outerText;
        line = outerLine;
        clip = outerClip;
        marked = outerMarked;
        hiddenFrom = outerHiddenFrom;
    }

    /** Returns the part of the page a form can draw on: the inside of its box. */
    private double[] inside(COSStream form, double[] matrix) {
        COSArray stated = form.getCOSArray(COSName.BBOX);
        double[] box = PageTree.box(stated);
        if (box == null) {
            // Four numbers without an extent leave nothing, and no box leaves everything.
            return PageTree.sides(stated) == null ? clip : NOWHERE;
        }
        return intersection(bounds(box, matrix), clip);
    }

    /** Returns the sides of the upright rectangle around a box under a matrix. */
    private static double[] bounds(double[] box, double[] matrix) {
        double[] sides = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (int corner = 0; corner < 4; corner++) {
            double x = box[(corner & 1) == 0 ? 0 : 2];
            double y = box[(corner & 2) == 0 ? 1 : 3];
            double movedX = x * matrix[0] + y * matrix[2] + matrix[4];
            double movedY = x * matrix[1] + y * matrix[3] + matrix[5];
            sides[0] = Math.min(sides[0], movedX);
            sides[1] = Math.min(sides[1], movedY);
            sides[2] = Math.max(sides[2], movedX);
            sides[3] = Math.max(sides[3], movedY);
        }
        return sides;
    }

    private static double[] intersection(double[] one, double[] other) {
        return new double[] {Math.max(one[0], other[0]), Math.max(one[1], other[1]),
            Math.min(one[2], other[2]), Math.min(one[3], other[3])};
    }

    /**
     * Reads the appearances of the annotations: a stamp, a remark written on the page, the
     * content of a form field. A person sees them as part of the page.
     */
    private void annotations(COSArray annotations) {
        if (annotations == null) {
            return;
        }
        cutOff |= annotations.size() > MAX_ANNOTATIONS;
        for (int i = 0; i < Math.min(MAX_ANNOTATIONS, annotations.size()); i++) {
            budget.operator();
            if (annotations.getObject(i) instanceof COSDictionary annotation) {
                COSStream appearance = appearance(annotation);
                fields |= leftToViewer(annotation, appearance != null, redrawsFields);
                double[] place = appearance == null ? null
                        : placed(annotation, appearance);
                if (place != null) {
                    begin(IDENTITY);
                    form(appearance, place, page.resources(),
                            layers.hidden(annotation.getDictionaryObject(COSName.OC))
                                    || redrawsFields && isTextField(annotation));
                }
            }
        }
    }

    /**
     * Tells whether a viewer draws the words of an annotation where the file does not: the
     * text of a note written on the page, the value of a form field, which may stand in a
     * field above it (PDF 32000-1, 12.7.3), and the words on a button.
     *
     * @param drawn   whether the file has an appearance for it
     * @param redraws whether the file asks the viewer to draw every field anew
     */
    static boolean leftToViewer(COSDictionary annotation, boolean drawn, boolean redraws) {
        COSName subtype = annotation.getCOSName(COSName.SUBTYPE);
        if (isHidden(annotation)) {
            return false;
        }
        if (FREE_TEXT.equals(subtype)) {
            return !drawn && isText(annotation.getDictionaryObject(COSName.CONTENTS));
        }
        if (!isTextField(annotation) || drawn && !redraws) {
            return false;
        }
        if (isButton(inherited(annotation, COSName.FT))) {
            return isLabelled(annotation);
        }
        COSBase value = inherited(annotation, COSName.V);
        return value instanceof COSArray || isText(value);
    }

    /**
     * Tells whether an annotation is a form field whose text a viewer can draw itself: one
     * for text, one to choose from, and a button with words on it.
     */
    static boolean isTextField(COSDictionary annotation) {
        COSBase type = COSName.WIDGET.equals(annotation.getCOSName(COSName.SUBTYPE))
                ? inherited(annotation, COSName.FT) : null;
        return TEXT_FIELD.equals(type) || CHOICE_FIELD.equals(type)
                || isButton(type) && (isLabelled(annotation)
                        || inherited(annotation, COSName.FF) instanceof COSNumber flags
                                && (flags.intValue() & PUSH_BUTTON) != 0);
    }

    private static boolean isButton(COSBase type) {
        return BUTTON_FIELD.equals(type);
    }

    /**
     * Tells whether a button has words or a picture on it. The caption of a box to tick is
     * one character, the tick, and no label.
     */
    private static boolean isLabelled(COSDictionary annotation) {
        COSDictionary look = annotation.getCOSDictionary(COSName.MK);
        return look != null && (look.getDictionaryObject(COSName.CA) instanceof COSString words
                && words.getString().strip().length() > 1
                || look.getDictionaryObject(COSName.I) instanceof COSStream);
    }

    /** Returns an entry of a form field, its own or that of a field above it. */
    private static COSBase inherited(COSDictionary annotation, COSName key) {
        COSDictionary field = annotation;
        for (int i = 0; i < MAX_PARENTS && field != null; i++) {
            COSBase value = field.getDictionaryObject(key);
            if (value != null) {
                return value;
            }
            field = field.getCOSDictionary(COSName.PARENT);
        }
        return null;
    }

    private static boolean isText(COSBase value) {
        return value instanceof COSStream
                || value instanceof COSString text && !text.getString().isBlank();
    }

    private static boolean isHidden(COSDictionary annotation) {
        return (annotation.getInt(COSName.F, 0) & ANNOTATION_HIDDEN) != 0;
    }

    /** Returns what an annotation looks like on the page, {@code null} for nothing. */
    static COSStream appearance(COSDictionary annotation) {
        if (isHidden(annotation) || POPUP.equals(annotation.getCOSName(COSName.SUBTYPE))) {
            return null;
        }
        COSDictionary appearances = annotation.getCOSDictionary(COSName.AP);
        COSBase normal = appearances == null ? null
                : appearances.getDictionaryObject(COSName.N);
        if (normal instanceof COSStream stream) {
            return stream;
        }
        COSName chosen = annotation.getCOSName(COSName.AS);
        return normal instanceof COSDictionary states && chosen != null
                && states.getDictionaryObject(chosen) instanceof COSStream stream
                ? stream : null;
    }

    /**
     * Returns the matrix that puts an appearance into the rectangle of its annotation (PDF
     * 32000-1, 12.5.5), {@code null} where it has no extent.
     */
    private static double[] placed(COSDictionary annotation, COSStream appearance) {
        double[] rectangle = PageTree.box(annotation.getCOSArray(COSName.RECT));
        double[] box = PageTree.box(appearance.getCOSArray(COSName.BBOX));
        if (rectangle == null || box == null) {
            return null;
        }
        double[] matrix = matrix(appearance.getCOSArray(COSName.MATRIX));
        double[] sides = bounds(box, matrix);
        double width = sides[2] - sides[0];
        double height = sides[3] - sides[1];
        if (!(width > 0) || !(height > 0)) {
            return null;
        }
        double across = (rectangle[2] - rectangle[0]) / width;
        double up = (rectangle[3] - rectangle[1]) / height;
        return multiply(matrix, new double[] {across, 0, 0, up,
                rectangle[0] - sides[0] * across, rectangle[1] - sides[1] * up});
    }

    // ---- text ----------------------------------------------------------------------------

    private void move(double x, double y) {
        line = multiply(new double[] {1, 0, 0, 1, x, y}, line);
        text = line.clone();
    }

    /** Shows the strings among the operands, with the adjustments between them. */
    private void show() {
        int from = 0;
        double scale = state.size * state.stretch / 1000;
        double tracking = tracking() * scale;
        boolean vertical = state.font != null && state.font.vertical();
        for (int i = 0; i < operands; i++) {
            if (kinds[i] == NUMBER) {
                if (vertical) {
                    forward(0, -numbers[i] * state.size / 1000);
                } else {
                    forward(-numbers[i] * scale, 0);
                }
            } else {
                show(from, stringEnds[i], tracking);
                from = stringEnds[i];
            }
        }
    }

    /**
     * Returns by how much the adjustments of an array set every letter apart, in thousandths
     * of the size, and {@code 0} where they do not. A program that has no letter-spacing of
     * its own writes a string for each letter and the same number between them. Where it
     * leaves more, a word ends.
     */
    private double tracking() {
        if (operands < 5 || state.font == null) {
            return 0;
        }
        double least = Double.POSITIVE_INFINITY;
        double gap = 0;
        int gaps = 0;
        int from = 0;
        for (int i = 0; i < operands; i++) {
            if (kinds[i] == NUMBER) {
                gap -= numbers[i];
                continue;
            }
            int to = stringEnds[i];
            if (to == from || state.font.codeLength(strings, from, to) != to - from) {
                return 0;
            }
            if (from > 0) {
                gaps++;
                least = Math.min(least, gap);
            }
            // The slot of a string holds no number, so it can hold the gap before it.
            numbers[i] = gap;
            gap = 0;
            from = to;
        }
        if (gaps < 2 || !(least > 0)) {
            return 0;
        }
        int alike = 0;
        for (int i = 0, begin = 0; i < operands; i++) {
            if (kinds[i] == STRING) {
                alike += begin > 0 && numbers[i] <= least * 1.1 + 10 ? 1 : 0;
                begin = stringEnds[i];
            }
        }
        return alike * 2 >= gaps ? least : 0;
    }

    /**
     * Shows a string.
     *
     * @param tracking how far its last letter is set apart from the next string because all
     *                 letters are
     */
    private void show(int from, int to, double tracking) {
        PageFont font = state.font;
        double[] matrix = multiply(text, state.matrix);
        double size = state.size;
        double unit = font == null ? 1 : font.unit();
        double upX = size * unit * matrix[2];
        double upY = size * unit * matrix[3];
        double along = Math.hypot(matrix[0], matrix[1]);
        boolean inked = inked() && !hidden() && Math.hypot(upX, upY) >= smallest
                && Math.abs(size * unit * state.stretch) * along >= smallest;
        double apart = Math.max(0, state.characterSpace * state.stretch + tracking) * along;
        double x = matrix[4] + state.rise * matrix[2];
        double y = matrix[5] + state.rise * matrix[3];
        double movedAcross = 0;
        double movedUp = 0;
        for (int at = from; at < to; ) {
            budget.step();
            int length = font == null ? 1 : font.codeLength(strings, at, to);
            int code = 0;
            for (int i = 0; i < length; i++) {
                code = code << 8 | strings.at(at + i);
            }
            at += length;
            GlyphText glyph = font == null ? GlyphText.NONE : font.text(code);
            double width = font == null ? 0.5 : font.width(code);
            double space = state.characterSpace
                    + (length == 1 && code == 32 ? state.wordSpace : 0);
            boolean shows = inked && (font == null || font.draws(code));
            double across;
            double up;
            double ink;
            if (font != null && font.vertical()) {
                across = 0;
                up = space - size;
                ink = -size;
                add(glyph, x + movedUp * matrix[2], y + movedUp * matrix[3],
                        ink * matrix[2], ink * matrix[3], upX, upY, 0, shows, font);
            } else {
                ink = width * size * state.stretch;
                across = (width * size + space) * state.stretch;
                up = 0;
                if (font != null) {
                    font.met(glyph, (float) width);
                }
                add(glyph, x + movedAcross * matrix[0], y + movedAcross * matrix[1],
                        ink * matrix[0], ink * matrix[1], upX, upY, apart, shows, font);
            }
            movedAcross += across;
            movedUp += up;
        }
        forward(movedAcross, movedUp);
    }

    private void add(GlyphText glyph, double x, double y, double acrossX, double acrossY,
                     double upX, double upY, double apart, boolean shows, PageFont font) {
        if (!(Math.abs(x) < FAR && Math.abs(y) < FAR && Math.abs(acrossX) < FAR
                && Math.abs(acrossY) < FAR && Math.abs(upX) < FAR && Math.abs(upY) < FAR)) {
            // Also what is no number at all: such a glyph is nowhere.
            return;
        }
        double middleX = x + acrossX / 2 + upX * 0.3;
        double middleY = y + acrossY / 2 + upY * 0.3;
        boolean visible = shows && middleX >= clip[0] && middleX <= clip[2]
                && middleY >= clip[1] && middleY <= clip[3];
        if (visible) {
            budget.glyph();
        }
        if ((visible || budget.unseen()) && !glyphs.add(glyph, x, y, acrossX, acrossY, upX, upY,
                font == null ? 0.5f : font.narrowGap(), Math.min(FAR, apart), visible)) {
            cutOff |= visible;
        }
        if (glyph.folded().length > 0 && !glyph.isSpace()) {
            seen += visible ? 1 : 0;
            unseen += visible ? 0 : 1;
        }
    }

    /** Tells whether the text state puts anything on the page. */
    private boolean inked() {
        return switch (state.mode) {
            case 0, 4 -> state.fill > 0;
            case 1, 5 -> state.stroke > 0;
            case 2, 6 -> state.fill > 0 || state.stroke > 0;
            // Text that is a clipping path: a person sees it where something fills it.
            case 7 -> true;
            default -> false;
        };
    }

    private void forward(double across, double up) {
        text[4] += across * text[0] + up * text[2];
        text[5] += across * text[1] + up * text[3];
    }

    // ---- resources -----------------------------------------------------------------------

    private static String last(List<String> names) {
        return names.isEmpty() ? "" : names.get(names.size() - 1);
    }

    /**
     * Returns the resource the content calls by a name. The names of the content are looked
     * up among those the resources have, and never made into names of the library, which
     * keeps every one it was ever asked for.
     */
    private COSBase resource(COSDictionary resources, COSName kind, String name) {
        COSDictionary all = resources == null ? null : resources.getCOSDictionary(kind);
        if (all == null) {
            return null;
        }
        Map<String, COSName> known = keys.get(all);
        if (known == null) {
            known = new HashMap<>();
            for (COSName key : all.keySet()) {
                budget.step();
                known.put(key.getName(), key);
            }
            keys.put(all, known);
        }
        COSName key = known.get(name);
        return key == null ? null : all.getDictionaryObject(key);
    }

    private PageFont font(COSBase base) {
        if (!(base instanceof COSDictionary dictionary)) {
            return null;
        }
        PageFont font = fonts.get(dictionary);
        if (font == null) {
            if (fonts.size() == MAX_FONTS) {
                throw new PageBudget.Reached("the pages use more than " + MAX_FONTS
                        + " fonts");
            }
            font = PageFont.read(dictionary, streams, entries, budget);
            fonts.put(dictionary, font);
        }
        return font;
    }

    // ---- matrices ------------------------------------------------------------------------

    private static double[] matrix(COSArray array) {
        if (array == null || array.size() < 6) {
            return IDENTITY;
        }
        double[] matrix = new double[6];
        for (int i = 0; i < 6; i++) {
            matrix[i] = array.getObject(i) instanceof COSNumber number ? number.floatValue() : 0;
        }
        return matrix;
    }

    /** Returns the matrix that does what the first does and then what the second does. */
    private static double[] multiply(double[] first, double[] then) {
        return new double[] {
            first[0] * then[0] + first[1] * then[2],
            first[0] * then[1] + first[1] * then[3],
            first[2] * then[0] + first[3] * then[2],
            first[2] * then[1] + first[3] * then[3],
            first[4] * then[0] + first[5] * then[2] + then[4],
            first[4] * then[1] + first[5] * then[3] + then[5]
        };
    }
}

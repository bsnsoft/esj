package de.bsnsoft.esj.pdf;

import java.util.HashMap;
import java.util.Map;
import org.apache.fontbox.afm.FontMetrics;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.font.encoding.Encoding;
import org.apache.pdfbox.pdmodel.font.encoding.GlyphList;
import org.apache.pdfbox.pdmodel.font.encoding.StandardEncoding;
import org.apache.pdfbox.pdmodel.font.encoding.SymbolEncoding;
import org.apache.pdfbox.pdmodel.font.encoding.ZapfDingbatsEncoding;

/**
 * What a font says about its codes: which characters they are and how wide.
 *
 * <p>Both stand in the font dictionary — the {@code /ToUnicode} map, the {@code /Encoding}
 * with its glyph names, the {@code /Widths} — and that is all this class reads. <strong>It
 * never opens a font program.</strong> The library opens one for every font it is asked
 * about, and where a file embeds none it looks for a substitute in the font folders of the
 * machine. A font program is code and tables a stranger wrote, a substitute makes the
 * answer depend on the machine, and neither is needed: to find a number on a page one has
 * to know what the glyphs are, not what they look like.
 *
 * <p>What is lost by it is a font that says nothing about itself: no map, no encoding, and
 * the meaning of its codes only in the font program. Its codes are read as the characters
 * of the same number, as a viewer does that copies text out of such a file, and marked as
 * a guess. A value found in such text is found, because no accident spells it. A value not
 * found in it is not missing, because nobody knows what the text says.
 */
final class PageFont {

    /** The widths of a font are written in thousandths of its size. */
    private static final float THOUSAND = 1000f;

    /** The width taken for a glyph the font states none for. */
    private static final float UNKNOWN_WIDTH = 0.5f;

    /** The narrowest and the widest gap that still counts as a space between two words. */
    private static final float NARROW_FROM = 0.5f;
    private static final float NARROW_TO = 0.8f;

    /**
     * How many texts of glyphs are kept at hand for all fonts together. A document in
     * Chinese uses a few thousand characters; what comes beyond is folded once more each
     * time it is met.
     */
    private static final int MAX_CACHED = 32_768;

    private static final COSName TO_UNICODE = COSName.TO_UNICODE;
    private static final COSName TYPE_3 = COSName.getPDFName("Type3");

    private final boolean composite;
    private final Entries entries;
    private boolean vertical;
    /** The size of one unit of the font in the size of the text; {@code 1} but for Type 3. */
    private float unit = 1;
    private float space;

    /** The texts of the codes of a simple font, filled when a code is met. */
    private final GlyphText[] texts;
    /** The names the glyphs of a simple font go by, {@code null} where none is known. */
    private String[] names;
    private boolean dingbats;
    /** Which codes of a font of drawings have one, {@code null} for any other font. */
    private boolean[] described;
    private final float[] widths;

    private FontCMap toUnicode;
    private FontCMap codes;
    private Coding coding = Coding.TWO_BYTES;
    private CodeMap cidWidths;
    private float defaultWidth = 1;
    private final Map<Integer, GlyphText> cached;

    /** How the codes of a composite font are written, and what they say by themselves. */
    private enum Coding {
        /** Two bytes, and the number is a character identifier. */
        TWO_BYTES,
        /** Two bytes, and the number is the character; two such pairs beyond the plane. */
        UTF_16,
        /** The map of the font says how long a code is. */
        MAPPED,
        /** One of the older encodings: one byte below 0x80, which is ASCII, or two. */
        MIXED
    }

    private PageFont(boolean composite, Entries entries) {
        this.composite = composite;
        this.entries = entries;
        this.texts = composite ? null : new GlyphText[256];
        this.widths = composite ? null : new float[256];
        this.cached = composite ? new HashMap<>() : null;
    }

    /**
     * Reads a font dictionary.
     *
     * @param font    the dictionary
     * @param streams decodes the maps of the font
     * @param entries how many entries all maps together may still hold
     * @param budget  the budget of the check
     * @return the font
     */
    static PageFont read(COSDictionary font, PageStreams streams, Entries entries,
                         PageBudget budget) {
        boolean composite = COSName.TYPE0.equals(font.getCOSName(COSName.SUBTYPE));
        PageFont read = new PageFont(composite, entries);
        read.toUnicode = map(font.getDictionaryObject(TO_UNICODE), streams, entries, budget);
        if (read.toUnicode != null && !read.toUnicode.hasTexts()) {
            read.toUnicode = null;
        }
        if (composite) {
            read.composite(font, streams, entries, budget);
        } else {
            read.simple(font, budget);
        }
        return read;
    }

    /** What the maps of all fonts of one check may hold together. */
    static final class Entries {

        private int left;
        private int texts = MAX_CACHED;

        Entries(int most) {
            this.left = most;
        }

        int left() {
            return left;
        }

        void take(int entries) {
            left -= entries;
            if (left < 0) {
                throw new PageBudget.Reached("the fonts of the pages carry too many entries"
                        + " in their maps");
            }
        }

        /** Tells whether there is room to keep the text of one more glyph. */
        boolean keepsText() {
            return texts > 0 && texts-- > 0;
        }
    }

    private static FontCMap map(COSBase base, PageStreams streams, Entries entries,
                                PageBudget budget) {
        if (!(base instanceof COSStream stream)) {
            return null;
        }
        AttachmentContent content = streams.decode(stream, PageStreams.MAX_FONT_MAP);
        if (content == null) {
            return null;
        }
        FontCMap map = FontCMap.parse(content.array(), entries.left(), budget);
        entries.take(map.size());
        return map;
    }

    // ---- reading a string ----------------------------------------------------------------

    /**
     * Returns how many bytes the code at a position is long.
     *
     * @param string the string
     * @param from   where the code begins
     * @param to     where the string ends
     * @return the length, at least one and never past the end
     */
    int codeLength(ContentLexer.Bytes string, int from, int to) {
        int left = to - from;
        if (!composite) {
            return 1;
        }
        return Math.min(left, switch (coding) {
            case TWO_BYTES -> 2;
            case UTF_16 -> left >= 4 && (string.at(from) & 0xFC) == 0xD8 ? 4 : 2;
            case MIXED -> string.at(from) < 0x80 ? 1 : 2;
            case MAPPED -> codes.codeLength(string, from, to);
        });
    }

    /** Returns what a code says. */
    GlyphText text(int code) {
        if (!composite) {
            int at = code & 0xFF;
            GlyphText text = texts[at];
            if (text == null) {
                text = simpleText(at, names[at]);
                if (entries.keepsText()) {
                    texts[at] = text;
                }
            }
            return text;
        }
        GlyphText text = cached.get(code);
        if (text == null) {
            text = compositeText(code);
            if (entries.keepsText()) {
                cached.put(code, text);
            }
        }
        return text;
    }

    /**
     * Tells whether a code draws anything: in a font of drawings one without a description
     * moves the pen and leaves the paper white. Of any other font this class opens no
     * program, and takes every glyph for one.
     */
    boolean draws(int code) {
        return described == null || described[code & 0xFF];
    }

    /** Returns how far a code moves the pen, in the size of the text. */
    float width(int code) {
        if (!composite) {
            return widths[code & 0xFF];
        }
        int cid = coding == Coding.MAPPED ? codes.identifier(code) : code;
        int at = cidWidths == null || cid < 0 ? -1 : cidWidths.find(cid);
        return at < 0 ? defaultWidth : Float.intBitsToFloat(cidWidths.value(at));
    }

    /**
     * Notes how wide a space of a composite font is, once one is met: its dictionary does
     * not say which of its codes is one.
     */
    void met(GlyphText text, float width) {
        if (composite && text.isSpace()) {
            space = width;
        }
    }

    /** Tells whether the font writes from top to bottom. */
    boolean vertical() {
        return vertical;
    }

    /** Returns the height of a letter of this font at size one, for a font of drawings. */
    float unit() {
        return unit;
    }

    /**
     * Returns the widest gap between two glyphs, in the size of the text, that is a space
     * inside a run of words and not the distance between two columns.
     */
    float narrowGap() {
        return Math.max(NARROW_FROM, Math.min(NARROW_TO, space * 1.25f / unit));
    }

    // ---- simple fonts --------------------------------------------------------------------

    private void simple(COSDictionary font, PageBudget budget) {
        boolean type3 = TYPE_3.equals(font.getCOSName(COSName.SUBTYPE));
        COSDictionary descriptor = font.getCOSDictionary(COSName.FONT_DESC);
        boolean embedded = type3 || descriptor != null
                && (descriptor.containsKey(COSName.FONT_FILE)
                        || descriptor.containsKey(COSName.FONT_FILE2)
                        || descriptor.containsKey(COSName.FONT_FILE3));
        FontMetrics metrics = embedded || font.containsKey(COSName.WIDTHS)
                ? null : metrics(font.getNameAsString(COSName.BASE_FONT));
        names = names(font, descriptor, embedded, budget);
        dingbats = standard(font.getNameAsString(COSName.BASE_FONT))
                == Standard14Fonts.FontName.ZAPF_DINGBATS;
        float scale = 1 / THOUSAND;
        if (type3) {
            scale = type3(font);
            describe(font.getCOSDictionary(COSName.CHAR_PROCS));
        }
        widths(font, descriptor, metrics, scale);
        space = widths[' '];
    }

    private GlyphText simpleText(int code, String name) {
        String mapped = toUnicode == null ? null : toUnicode.text(code);
        if (mapped != null) {
            GlyphText text = GlyphText.of(mapped, true);
            if (text != GlyphText.NONE) {
                return text;
            }
        }
        String named = name == null ? null
                : dingbats ? GlyphList.getZapfDingbats().toUnicode(name) : character(name);
        if (named != null) {
            return GlyphText.of(named, true);
        }
        // Nothing says what the code is, so it is the character of its own number.
        return code < 0x20 || code >= 0x7F && code < 0xA0 ? GlyphText.NONE
                : GlyphText.of(String.valueOf((char) code), false);
    }

    /**
     * Returns the glyph name of every code, {@code null} where the font dictionary does not
     * say it (PDF 32000-1, 9.6.6).
     */
    private static String[] names(COSDictionary font, COSDictionary descriptor,
                                  boolean embedded, PageBudget budget) {
        String[] names = new String[256];
        COSBase encoding = font.getDictionaryObject(COSName.ENCODING);
        Encoding base = null;
        COSArray differences = null;
        if (encoding instanceof COSName name) {
            base = Encoding.getInstance(name);
        } else if (encoding instanceof COSDictionary dictionary) {
            COSName name = dictionary.getCOSName(COSName.BASE_ENCODING);
            base = name == null ? null : Encoding.getInstance(name);
            differences = dictionary.getCOSArray(COSName.DIFFERENCES);
        }
        if (base == null) {
            base = implied(font, descriptor, embedded);
        }
        if (base != null) {
            for (int code = 0; code < names.length; code++) {
                String name = base.getName(code);
                names[code] = ".notdef".equals(name) ? null : name;
            }
        }
        if (differences != null) {
            int code = 0;
            for (int i = 0; i < differences.size(); i++) {
                budget.step();
                COSBase entry = differences.getObject(i);
                if (entry instanceof COSNumber number) {
                    code = number.intValue();
                } else if (entry instanceof COSName name) {
                    if (code >= 0 && code < names.length) {
                        names[code] = name.getName();
                    }
                    code++;
                }
            }
        }
        return names;
    }

    /**
     * Returns the encoding a font has where its dictionary names none: the one of the font
     * itself, which is known for the fonts every viewer carries and for a font that is not
     * a symbol font, and unknown for the rest.
     */
    private static Encoding implied(COSDictionary font, COSDictionary descriptor,
                                    boolean embedded) {
        Standard14Fonts.FontName standard = standard(font.getNameAsString(COSName.BASE_FONT));
        if (!embedded && standard != null) {
            return switch (standard) {
                case SYMBOL -> SymbolEncoding.INSTANCE;
                case ZAPF_DINGBATS -> ZapfDingbatsEncoding.INSTANCE;
                default -> StandardEncoding.INSTANCE;
            };
        }
        int flags = descriptor == null ? 0 : descriptor.getInt(COSName.FLAGS, 0);
        boolean symbolic = (flags & 4) != 0;
        return embedded && !symbolic && (flags & 32) != 0 || !embedded
                ? StandardEncoding.INSTANCE : null;
    }

    /** Returns the characters of a glyph name, or {@code null} where the name says none. */
    private static String character(String name) {
        int suffix = name.indexOf('.');
        String plain = suffix > 0 ? name.substring(0, suffix) : name;
        if (plain.isEmpty() || plain.length() > 64) {
            return null;
        }
        if (plain.indexOf('_') > 0) {
            StringBuilder text = new StringBuilder();
            for (String part : plain.split("_")) {
                String one = one(part);
                if (one == null) {
                    return null;
                }
                text.append(one);
            }
            return text.toString();
        }
        return one(plain);
    }

    private static String one(String name) {
        int digits = name.startsWith("uni") && name.length() == 7 ? 3
                : name.startsWith("u") && name.length() >= 5 && name.length() <= 7 ? 1 : 0;
        if (digits > 0) {
            int code = 0;
            for (int i = digits; i < name.length(); i++) {
                int digit = Character.digit(name.charAt(i), 16);
                if (digit < 0) {
                    digits = 0;
                    break;
                }
                code = code << 4 | digit;
            }
            if (digits > 0) {
                return Character.isValidCodePoint(code) && (code < 0xD800 || code > 0xDFFF)
                        ? Character.toString(code) : null;
            }
        }
        if ("nbspace".equals(name)) {
            return " ";
        }
        return GlyphList.getAdobeGlyphList().toUnicode(name);
    }

    private void widths(COSDictionary font, COSDictionary descriptor, FontMetrics metrics,
                        float scale) {
        float missing = descriptor == null ? 0
                : finite(descriptor.getFloat(COSName.MISSING_WIDTH, 0)) * scale;
        COSArray stated = font.getCOSArray(COSName.WIDTHS);
        int first = font.getInt(COSName.FIRST_CHAR, 0);
        for (int code = 0; code < widths.length; code++) {
            float width = missing > 0 ? missing : UNKNOWN_WIDTH;
            int at = code - first;
            if (stated != null && at >= 0 && at < stated.size()
                    && stated.getObject(at) instanceof COSNumber number) {
                width = finite(number.floatValue()) * scale;
            } else if (metrics != null && names[code] != null) {
                width = metrics.getCharacterWidth(metricsName(names[code])) / THOUSAND;
            }
            widths[code] = width;
        }
    }

    private static String metricsName(String name) {
        return switch (name) {
            case "nbspace" -> "space";
            case "sfthyphen" -> "hyphen";
            default -> name;
        };
    }

    /**
     * Reads the scale of a font of drawings, which has a coordinate system of its own, and
     * returns what a width of it is in the size of the text.
     */
    private float type3(COSDictionary font) {
        COSArray matrix = font.getCOSArray(COSName.FONT_MATRIX);
        float across = matrix == null ? 1 / THOUSAND : number(matrix, 0);
        float up = matrix == null ? 1 / THOUSAND : Math.abs(number(matrix, 3));
        COSArray box = font.getCOSArray(COSName.FONT_BBOX);
        float top = box == null ? 0 : Math.max(number(box, 1), number(box, 3)) * up;
        float bottom = box == null ? 0 : Math.min(number(box, 1), number(box, 3)) * up;
        // A box that begins on the line is as high as a capital letter and no higher.
        float height = bottom < 0 ? top - bottom : top / PageGlyphs.RISE;
        unit = height > 0 && height < 1e6f ? height : Math.max(up * THOUSAND, 1e-6f);
        return Math.abs(across);
    }

    private void describe(COSDictionary descriptions) {
        described = new boolean[names.length];
        for (int code = 0; code < names.length; code++) {
            described[code] = descriptions != null && names[code] != null
                    && descriptions.getDictionaryObject(COSName.getPDFName(names[code]))
                            instanceof COSStream;
        }
    }

    private static float number(COSArray array, int at) {
        return at < array.size() && array.getObject(at) instanceof COSNumber number
                ? finite(number.floatValue()) : 0;
    }

    private static Standard14Fonts.FontName standard(String name) {
        return name == null ? null : Standard14Fonts.getMappedFontName(name);
    }

    /**
     * Returns the widths of one of the fourteen fonts every viewer carries, which a file may
     * use without stating them. They come out of the library, not out of the machine.
     */
    private static FontMetrics metrics(String name) {
        Standard14Fonts.FontName standard = standard(name);
        // A font that is not embedded and states no widths is shown in something like
        // Helvetica by every viewer, whatever it is called.
        return Standard14Fonts.getAFM(standard == null
                ? Standard14Fonts.FontName.HELVETICA.getName() : standard.getName());
    }

    // ---- composite fonts -----------------------------------------------------------------

    private void composite(COSDictionary font, PageStreams streams, Entries entries,
                           PageBudget budget) {
        COSBase encoding = font.getDictionaryObject(COSName.ENCODING);
        if (encoding instanceof COSName name) {
            String named = name.getName();
            vertical = named.endsWith("-V");
            if (named.contains("UCS2") || named.contains("UTF16")) {
                coding = Coding.UTF_16;
            } else if (!named.startsWith("Identity")) {
                coding = Coding.MIXED;
            }
        } else if (encoding instanceof COSStream stream) {
            vertical = stream.getInt(COSName.WMODE, 0) == 1;
            codes = map(stream, streams, entries, budget);
            if (codes != null && codes.hasCodeSpaces()) {
                coding = Coding.MAPPED;
            }
        }
        COSArray descendants = font.getCOSArray(COSName.DESCENDANT_FONTS);
        COSDictionary descendant = descendants != null && descendants.size() > 0
                && descendants.getObject(0) instanceof COSDictionary dictionary
                ? dictionary : new COSDictionary();
        defaultWidth = finite(descendant.getFloat(COSName.DW, THOUSAND)) / THOUSAND;
        COSArray stated = descendant.getCOSArray(COSName.W);
        if (stated != null) {
            cidWidths = cidWidths(stated, entries, budget);
        }
        space = 0;
    }

    /** Reads the widths of a composite font (PDF 32000-1, 9.7.4.3). */
    private static CodeMap cidWidths(COSArray stated, Entries entries, PageBudget budget) {
        CodeMap widths = new CodeMap();
        for (int i = 0; i + 1 < stated.size(); ) {
            budget.step();
            if (!(stated.getObject(i) instanceof COSNumber first)) {
                i++;
                continue;
            }
            COSBase second = stated.getObject(i + 1);
            int from = first.intValue();
            if (second instanceof COSArray list) {
                entries.take(list.size());
                for (int j = 0; j < list.size(); j++) {
                    budget.step();
                    widths.add(from + j, from + j, bits(list.getObject(j)));
                }
                i += 2;
            } else if (second instanceof COSNumber last && i + 2 < stated.size()) {
                entries.take(1);
                widths.add(from, last.intValue(), bits(stated.getObject(i + 2)));
                i += 3;
            } else {
                return widths;
            }
        }
        return widths;
    }

    private static int bits(COSBase width) {
        return Float.floatToIntBits(width instanceof COSNumber number
                ? finite(number.floatValue()) / THOUSAND : UNKNOWN_WIDTH);
    }

    private GlyphText compositeText(int code) {
        String mapped = toUnicode == null ? null : toUnicode.text(code);
        if (mapped != null) {
            return GlyphText.of(mapped, true);
        }
        if (coding == Coding.MIXED && code >= 0x20 && code < 0x7F) {
            return GlyphText.of(String.valueOf((char) code), true);
        }
        if (coding == Coding.UTF_16) {
            int high = code >>> 16;
            return GlyphText.of(high == 0 ? String.valueOf((char) code)
                    : new String(new char[] {(char) high, (char) code}), true);
        }
        return GlyphText.NONE;
    }

    /** Returns a number a computation can go on with. */
    private static float finite(float value) {
        return Float.isFinite(value) ? value : 0;
    }
}

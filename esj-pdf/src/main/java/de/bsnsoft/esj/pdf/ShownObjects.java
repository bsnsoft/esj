package de.bsnsoft.esj.pdf;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNull;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;

/**
 * Reduces the objects a page refers to, to what is needed to show it.
 *
 * <p>An object of a PDF may carry any key, and what a program does with one it knows is not
 * for this module to foresee. So this class has a list of what stays and none of what goes:
 * for every kind of object the keys a viewer reads to draw it, each with the kind of object
 * it leads to. A file that is attached to a font, an action below a pattern or the script of
 * a picture is not on the list, whatever it is called and whatever it says about itself.
 *
 * <p>What an object is follows from the way that leads to it, never from what it says it
 * is. One object may be met in two ways, and keeps what either of them needs.
 */
final class ShownObjects {

    /** What an object is to the page. */
    enum Kind {
        /** A number, a name, a string, or an array of them; no dictionary and no stream. */
        VALUE,
        /** A stream that is nothing but its bytes: a font program, a table of glyphs. */
        DATA,
        /** What a filter has to know to decode a stream. */
        PARAMETERS,
        /** What a page draws, as one stream or several, or what a glyph of a font draws. */
        CONTENTS,
        /** The dictionaries the names of a content stream lead into. */
        RESOURCES,
        /** Fonts, each under a name of its own; the others in the plural likewise. */
        FONTS, FONT, DESCRIPTOR, DESCRIPTORS, STYLE, CODES, COLLECTION, GLYPHS,
        /** Pictures and forms. */
        DRAWINGS, DRAWING, GROUP,
        /** Graphics states. */
        STATES, STATE, SOFT_MASK,
        /** Colours. */
        COLOURS, COLOUR, PROCESS, PATTERNS, PATTERN, SHADINGS, SHADING, FUNCTION,
        /** Layers. */
        LAYERS, LAYER
    }

    private static final Kind[] KINDS = Kind.values();

    private static final COSName LAYER_GROUP = COSName.getPDFName("OCG");
    private static final COSName LAYER_MEMBERSHIP = COSName.getPDFName("OCMD");

    /** The kinds whose keys are names the file chose, and what each of them leads to. */
    private static final Map<Kind, Kind> NAMED = Map.of(Kind.FONTS, Kind.FONT,
            Kind.DESCRIPTORS, Kind.DESCRIPTOR, Kind.GLYPHS, Kind.CONTENTS,
            Kind.DRAWINGS, Kind.DRAWING, Kind.STATES, Kind.STATE, Kind.COLOURS, Kind.COLOUR,
            Kind.PATTERNS, Kind.PATTERN, Kind.SHADINGS, Kind.SHADING, Kind.LAYERS, Kind.LAYER);

    /** The keys that stay, for every other kind (PDF 32000-1). */
    private static final Map<Kind, Map<COSName, Kind>> KEPT = kept();

    private final PageBudget budget;
    private final int maxObjects;
    private final Runnable tooMany;

    /** The kinds every object was met as, a bit for each. */
    private final Map<COSBase, Integer> met = new IdentityHashMap<>();
    private final Deque<Step> pending = new ArrayDeque<>();
    private int steps;

    private record Step(COSBase base, Kind kind) {
    }

    /**
     * Creates a reduction.
     *
     * @param budget     the clock of the copy
     * @param maxObjects how many objects may be met
     * @param tooMany    what to do when there are more; it throws
     */
    ShownObjects(PageBudget budget, int maxObjects, Runnable tooMany) {
        this.budget = budget;
        this.maxObjects = maxObjects;
        this.tooMany = tooMany;
    }

    private static Map<Kind, Map<COSName, Kind>> kept() {
        Map<Kind, Map<COSName, Kind>> kept = new EnumMap<>(Kind.class);
        for (Kind kind : KINDS) {
            kept.put(kind, new LinkedHashMap<>());
        }
        add(kept, Kind.PARAMETERS, "Predictor Colors BitsPerComponent Columns EarlyChange K"
                + " EndOfLine EncodedByteAlign Rows EndOfBlock BlackIs1"
                + " DamagedRowsBeforeError ColorTransform JBIG2Globals:DATA");
        String stream = "Length Filter DecodeParms:PARAMETERS ";
        add(kept, Kind.DATA, stream + "Subtype Length1 Length2 Length3");
        add(kept, Kind.CONTENTS, stream + "Resources:RESOURCES");
        add(kept, Kind.RESOURCES, "ProcSet Font:FONTS XObject:DRAWINGS ExtGState:STATES"
                + " ColorSpace:COLOURS Pattern:PATTERNS Shading:SHADINGS Properties:LAYERS");
        add(kept, Kind.FONT, "Type Subtype BaseFont Name FirstChar LastChar Widths DW W DW2 W2"
                + " FontBBox FontMatrix FontDescriptor:DESCRIPTOR Encoding:CODES"
                + " ToUnicode:CODES DescendantFonts:FONT CIDSystemInfo:COLLECTION"
                + " CIDToGIDMap:DATA CharProcs:GLYPHS Resources:RESOURCES");
        add(kept, Kind.DESCRIPTOR, "Type FontName FontFamily FontStretch FontWeight Flags"
                + " FontBBox ItalicAngle Ascent Descent Leading CapHeight XHeight StemV StemH"
                + " AvgWidth MaxWidth MissingWidth CharSet Lang CIDSet:DATA FontFile:DATA"
                + " FontFile2:DATA FontFile3:DATA Style:STYLE FD:DESCRIPTORS");
        add(kept, Kind.STYLE, "Panose");
        add(kept, Kind.CODES, stream + "Type BaseEncoding Differences CMapName WMode"
                + " CIDSystemInfo:COLLECTION UseCMap:CODES");
        add(kept, Kind.COLLECTION, "Registry Ordering Supplement");
        add(kept, Kind.DRAWING, stream + "Subtype FormType BBox Matrix Resources:RESOURCES"
                + " Group:GROUP OC:LAYER Name Width Height ColorSpace:COLOUR BitsPerComponent"
                + " Intent ImageMask Mask:DRAWING Decode Interpolate SMask:DRAWING SMaskInData"
                + " Matte");
        add(kept, Kind.GROUP, "S I K CS:COLOUR");
        add(kept, Kind.STATE, "LW LC LJ ML D RI OP op OPM Font:FONT BG:FUNCTION BG2:FUNCTION"
                + " UCR:FUNCTION UCR2:FUNCTION TR:FUNCTION TR2:FUNCTION FL SM SA BM"
                + " SMask:SOFT_MASK CA ca AIS TK UseBlackPtComp");
        add(kept, Kind.SOFT_MASK, "S G:DRAWING BC TR:FUNCTION");
        String function = "FunctionType Domain Range Size BitsPerSample Order Encode Decode C0"
                + " C1 N Bounds Functions:FUNCTION ";
        add(kept, Kind.FUNCTION, stream + function);
        // A colour space is an array whose places hold a profile, a table, a function, the
        // white point of a device or the spaces of its colorants.
        add(kept, Kind.COLOUR, stream + function + "Alternate:COLOUR WhitePoint BlackPoint"
                + " Gamma Matrix Subtype Colorants:COLOURS Process:PROCESS");
        add(kept, Kind.PROCESS, "ColorSpace:COLOUR Components");
        add(kept, Kind.PATTERN, stream + "PatternType PaintType TilingType BBox XStep YStep"
                + " Matrix Resources:RESOURCES Shading:SHADING ExtGState:STATE");
        add(kept, Kind.SHADING, stream + "ShadingType ColorSpace:COLOUR Background BBox"
                + " AntiAlias Coords Domain Extend Matrix BitsPerCoordinate BitsPerComponent"
                + " BitsPerFlag Decode VerticesPerRow Function:FUNCTION");
        add(kept, Kind.LAYER, "Type Name Intent OCGs:LAYER P VE:LAYER");
        return kept;
    }

    /** Adds keys, each with the kind it leads to behind a colon, or without for a value. */
    private static void add(Map<Kind, Map<COSName, Kind>> kept, Kind kind, String keys) {
        for (String key : keys.trim().split(" +")) {
            int colon = key.indexOf(':');
            kept.get(kind).put(COSName.getPDFName(colon < 0 ? key : key.substring(0, colon)),
                    colon < 0 ? Kind.VALUE : Kind.valueOf(key.substring(colon + 1)));
        }
    }

    /** Notes an object the page shows, and all it refers to in turn. */
    void add(COSBase base, Kind kind) {
        push(base, kind);
        while (!pending.isEmpty()) {
            Step step = pending.pop();
            if (++steps > maxObjects) {
                tooMany.run();
            }
            if (step.base() instanceof COSArray array) {
                for (int i = 0; i < array.size(); i++) {
                    budget.step();
                    push(array.getObject(i), step.kind());
                }
            } else {
                follow((COSDictionary) step.base(), step.kind());
            }
        }
    }

    private void follow(COSDictionary dictionary, Kind kind) {
        budget.step();
        Kind named = NAMED.get(kind);
        if (named != null) {
            for (COSName key : new ArrayList<>(dictionary.keySet())) {
                budget.step();
                COSBase value = dictionary.getDictionaryObject(key);
                if (stays(value, named, true)) {
                    push(value, named);
                }
            }
            return;
        }
        KEPT.get(kind).forEach((key, leadsTo) -> {
            COSBase value = dictionary.getDictionaryObject(key);
            if (stays(value, leadsTo, false)) {
                push(value, leadsTo);
            }
        });
    }

    private void push(COSBase value, Kind kind) {
        COSBase base = value instanceof COSObject object ? object.getObject() : value;
        if (!(base instanceof COSDictionary) && !(base instanceof COSArray)
                || !stays(base, kind, false)) {
            return;
        }
        int bit = 1 << kind.ordinal();
        int before = met.getOrDefault(base, 0);
        if ((before & bit) == 0) {
            met.put(base, before | bit);
            pending.push(new Step(base, kind));
        }
    }

    /**
     * Tells whether a value may be what the way to it says.
     *
     * @param named whether the way is a name the file chose; what lies there is not looked
     *              for by anybody unless the content calls it, so it has to be of its kind
     */
    private static boolean stays(COSBase value, Kind kind, boolean named) {
        if (!(value instanceof COSDictionary dictionary)) {
            return value != null;
        }
        boolean stream = value instanceof COSStream;
        return switch (kind) {
            case VALUE -> false;
            case DATA, CONTENTS -> stream;
            case LAYER -> isLayer(dictionary);
            case DRAWING -> {
                COSName subtype = dictionary.getCOSName(COSName.SUBTYPE);
                yield stream && (!named || COSName.FORM.equals(subtype)
                        || COSName.IMAGE.equals(subtype));
            }
            case PATTERN -> dictionary.containsKey(COSName.PATTERN_TYPE);
            case SHADING -> dictionary.containsKey(COSName.SHADING_TYPE);
            case FUNCTION -> dictionary.containsKey(COSName.FUNCTION_TYPE);
            // By a name a colour space is a name or an array, and its table a plain stream.
            case COLOUR -> !named;
            case CODES -> true;
            default -> !stream;
        };
    }

    /** Tells whether an object is a layer or a group of layers. */
    static boolean isLayer(COSBase base) {
        COSName type = base instanceof COSDictionary dictionary
                ? dictionary.getCOSName(COSName.TYPE) : null;
        return LAYER_GROUP.equals(type) || LAYER_MEMBERSHIP.equals(type);
    }

    /** Returns how many objects were met. */
    int size() {
        return met.size();
    }

    /**
     * Takes out of every object that was met what none of its kinds needs. What is not
     * reachable afterwards is not written.
     */
    void strip() {
        met.forEach((base, kinds) -> {
            if (base instanceof COSArray array) {
                for (int i = 0; i < array.size(); i++) {
                    budget.step();
                    if (!stays(array.getObject(i), kinds)) {
                        array.set(i, COSNull.NULL);
                    }
                }
            } else {
                strip((COSDictionary) base, kinds);
            }
        });
    }

    /** Tells whether an item of an array stays; one that is nothing already does. */
    private static boolean stays(COSBase item, int kinds) {
        for (Kind kind : KINDS) {
            if ((kinds & 1 << kind.ordinal()) != 0
                    && (item == null || stays(item, kind, false))) {
                return true;
            }
        }
        return false;
    }

    private void strip(COSDictionary dictionary, int kinds) {
        for (COSName key : new ArrayList<>(dictionary.keySet())) {
            budget.step();
            COSBase value = null;
            boolean stays = false;
            for (Kind kind : KINDS) {
                if ((kinds & 1 << kind.ordinal()) == 0) {
                    continue;
                }
                Kind named = NAMED.get(kind);
                Kind leadsTo = named != null ? named : KEPT.get(kind).get(key);
                if (leadsTo != null) {
                    value = value != null ? value : dictionary.getDictionaryObject(key);
                    stays |= stays(value, leadsTo, named != null);
                }
            }
            if (!stays) {
                dictionary.removeItem(key);
            }
        }
    }
}

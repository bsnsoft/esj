package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.EsjLimitException.Bound;
import de.bsnsoft.esj.Preview;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSBoolean;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Writes a copy of the pages of a hybrid invoice with a green box around every value a page
 * check found on them.
 *
 * <p>The copy is for a person to look at, and it is made so that nobody can take it for the
 * invoice. It holds the pages and nothing else of the file: no attachment, so no program
 * finds an invoice in it; no XMP packet, so it claims to be neither a Factur-X document nor
 * PDF/A; no script, no link, no form field and no signature. Its title says what it is.
 *
 * <p>The content of the pages is not touched. A box is an annotation of its own beside it,
 * which is right on a page that is turned or cut, and does not depend on how the content
 * leaves the graphics state behind. What the annotations of the file show — a stamp, the
 * text of a form field — stays as a picture of itself.
 *
 * <p>The same file and the same report give the same bytes.
 */
@Preview
public final class MarkedCopy {

    /** The title a copy carries unless the caller gives another. */
    public static final String TITLE = "Marked copy, not the invoice";

    /** How far a box stands off the text, and how thick its line is, in points. */
    private static final double DISTANCE = 1.2;
    private static final double LINE = 0.9;

    /** A dark green, which stands out on white paper and on a coloured one. */
    private static final float[] GREEN = {0.05f, 0.55f, 0.24f};

    /** The most boxes one copy carries. */
    private static final int MAX_BOXES = 5000;

    /**
     * The most objects one copy holds. The pages of an invoice come to a few hundred; the
     * writer of the library looks every object up among those before it, so the bound is on
     * the square of the number.
     */
    private static final int MAX_OBJECTS = 100_000;

    /** How long the pages may take until they are ready to be written. */
    private static final Duration MAX_DURATION = Duration.ofSeconds(20);

    /** A fixed number in the place of the time the library would take. */
    private static final long FIXED_DOCUMENT_ID = 0L;

    private static final int PRINT = 4;
    private static final int NO_ZOOM_NO_ROTATE = 8 | 16;
    private static final int READ_ONLY = 64;
    private static final int LOCKED = 128;

    private static final COSName LAYER = COSName.getPDFName("OCG");
    private static final COSName LAYERS = COSName.getPDFName("OCMD");
    private static final COSName LAYER_LIST = COSName.getPDFName("OCGs");
    private static final COSName EMBEDDED_FILE = COSName.getPDFName("EmbeddedFile");
    private static final COSName STAMP = COSName.getPDFName("Stamp");
    private static final COSName SQUARE = COSName.getPDFName("Square");
    private static final COSName CHAR_PROCS = COSName.CHAR_PROCS;
    private static final COSName USER_UNIT = COSName.getPDFName("UserUnit");
    private static final COSName DISPLAY_TITLE = COSName.getPDFName("DisplayDocTitle");

    /** The dictionaries of the resources, whose keys are names the content chose. */
    private static final Set<COSName> RESOURCE_KINDS = Set.of(COSName.FONT, COSName.XOBJECT,
            COSName.EXT_G_STATE, COSName.COLORSPACE, COSName.PATTERN, COSName.SHADING,
            COSName.PROPERTIES);

    /**
     * What a dictionary of a page, a font or a picture may refer to that is not needed to
     * show it: files, descriptions, the logical structure, what lies outside the file.
     */
    private static final Set<COSName> LEFT_OUT = Set.of(COSName.getPDFName("AF"),
            COSName.AA, COSName.METADATA, COSName.getPDFName("PieceInfo"),
            COSName.getPDFName("OPI"), COSName.getPDFName("Ref"),
            COSName.getPDFName("Alternates"), COSName.STRUCT_PARENT, COSName.STRUCT_PARENTS,
            COSName.getPDFName("Measure"), COSName.getPDFName("PtData"), COSName.EF);

    /** The kinds of object no page needs, wherever a dictionary refers to one. */
    private static final Set<COSName> KINDS_LEFT_OUT = Set.of(EMBEDDED_FILE,
            COSName.getPDFName("Filespec"), COSName.getPDFName("F"),
            COSName.getPDFName("Action"), COSName.getPDFName("Sig"), COSName.ANNOT,
            COSName.PAGE, COSName.PAGES, COSName.CATALOG, COSName.METADATA,
            COSName.getPDFName("StructElem"), COSName.getPDFName("StructTreeRoot"));

    private MarkedCopy() {
        throw new AssertionError("no instances");
    }

    /**
     * Writes a marked copy, with the default title and the default limits.
     *
     * @param pdf    the bytes of the file that was checked
     * @param report what the check came to
     * @param out    where the copy goes; it is not closed
     * @throws IOException          if the copy could not be written
     * @throws EsjLimitException    if a bound was reached
     * @throws PdfException         if the file cannot be read
     * @throws NullPointerException if an argument is {@code null}
     */
    public static void write(byte[] pdf, PageCheckReport report, OutputStream out)
            throws IOException {
        write(pdf, report, TITLE, PdfLimits.defaults(), out);
    }

    /**
     * Writes a marked copy.
     *
     * @param pdf    the bytes of the file that was checked
     * @param report what the check came to
     * @param title  the title of the copy, which a viewer shows in the place of its name; it
     *               has to say that the copy is one
     * @param limits what to spend on opening the file
     * @param out    where the copy goes; it is not closed
     * @throws IOException          if the copy could not be written
     * @throws EsjLimitException    if a bound was reached
     * @throws PdfException         if the file cannot be read
     * @throws NullPointerException if an argument is {@code null}
     */
    public static void write(byte[] pdf, PageCheckReport report, String title,
                             PdfLimits limits, OutputStream out) throws IOException {
        Objects.requireNonNull(pdf, "pdf");
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(out, "out");
        if (pdf.length > limits.maxPdfBytes()) {
            throw new EsjLimitException("the file is " + pdf.length + " bytes long, and this"
                    + " reader opens a PDF of at most " + limits.maxPdfBytes(),
                    new Bound("maxPdfBytes", limits.maxPdfBytes(), "bytes"));
        }
        DecodeBudget budget = new DecodeBudget(limits.maxDecodedBytes(),
                limits.maxObjectStreamObjects());
        try (PDDocument document = open(pdf, budget)) {
            // The document was opened for this copy and is turned into it, so the streams go
            // from the file to the copy without lying in memory in between.
            new Copy(document).build(boxes(report), title, digest(pdf, report));
            ContainerWriter.save(document, budget, pdf.length, out);
        } catch (PageBudget.Reached e) {
            throw new EsjLimitException("the pages of the file could not be copied: "
                    + e.getMessage());
        } catch (RuntimeException e) {
            if (e instanceof PdfException || e instanceof EsjLimitException) {
                throw e;
            }
            throw new PdfFormatException("the pages of the file could not be copied", e);
        } catch (StackOverflowError e) {
            throw new PdfFormatException("the pages of the file could not be copied");
        }
    }

    private static PDDocument open(byte[] pdf, DecodeBudget budget) {
        try {
            return BoundedPdfParser.load(new RandomAccessReadBuffer(pdf), budget);
        } catch (IOException e) {
            throw new PdfFormatException("the file could not be read as a PDF", e);
        }
    }

    /** Returns the boxes of every page, each of them once: two values may share a place. */
    private static Map<Integer, Set<PageBox>> boxes(PageCheckReport report) {
        Map<Integer, Set<PageBox>> boxes = new HashMap<>();
        int count = 0;
        for (PageCheck value : report.values()) {
            for (PageOccurrence occurrence : value.occurrences()) {
                for (PageBox box : occurrence.boxes()) {
                    if (count < MAX_BOXES && boxes.computeIfAbsent(occurrence.page(),
                            page -> new LinkedHashSet<>()).add(box)) {
                        count++;
                    }
                }
            }
        }
        return boxes;
    }

    /** Returns an identifier for the copy: of this file and these boxes, and no other. */
    private static byte[] digest(byte[] pdf, PageCheckReport report) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(pdf);
            for (PageCheck value : report.values()) {
                digest.update(value.occurrences().toString().getBytes(StandardCharsets.UTF_8));
            }
            return digest.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java runtime has SHA-256", e);
        }
    }

    /** The document while it is turned into the copy. */
    private static final class Copy {

        private final PDDocument document;
        private final PageBudget budget;

        Copy(PDDocument document) {
            this.document = document;
            this.budget = new PageBudget(PageCheckOptions.defaults()
                    .withMaxDuration(MAX_DURATION));
        }

        void build(Map<Integer, Set<PageBox>> boxes, String title, byte[] identifier) {
            COSDictionary before = document.getDocumentCatalog().getCOSObject();
            PageTree tree = PageTree.of(before, MAX_OBJECTS, MAX_OBJECTS, budget);
            if (!tree.complete()) {
                throw limit();
            }
            COSDictionary pages = new COSDictionary();
            pages.setItem(COSName.TYPE, COSName.PAGES);
            COSArray kids = new COSArray();
            for (PageTree.Page page : tree.pages()) {
                kids.add(page(page, pages, boxes.getOrDefault(page.number(), Set.of())));
            }
            pages.setItem(COSName.KIDS, kids);
            pages.setInt(COSName.COUNT, kids.size());

            COSDictionary catalog = new COSDictionary();
            catalog.setItem(COSName.TYPE, COSName.CATALOG);
            catalog.setItem(COSName.PAGES, pages);
            COSDictionary preferences = new COSDictionary();
            preferences.setItem(DISPLAY_TITLE, COSBoolean.TRUE);
            catalog.setItem(COSName.VIEWER_PREFERENCES, preferences);
            layers(before, catalog);

            COSDictionary information = new COSDictionary();
            information.setString(COSName.TITLE, title);
            COSArray identifiers = new COSArray();
            identifiers.add(new COSString(identifier));
            identifiers.add(new COSString(identifier));
            COSDictionary trailer = new COSDictionary();
            trailer.setItem(COSName.ROOT, catalog);
            trailer.setItem(COSName.INFO, information);
            trailer.setItem(COSName.ID, identifiers);
            strip(catalog);
            document.getDocument().setTrailer(trailer);
            document.getDocument().setVersion(Math.max(1.7f,
                    document.getDocument().getVersion()));
            document.setDocumentId(FIXED_DOCUMENT_ID);
        }

        private static EsjLimitException limit() {
            return new EsjLimitException("the pages of this file and what they refer to come to"
                    + " more than " + MAX_OBJECTS + " objects, the number of objects a marked"
                    + " copy holds", new Bound("maxObjects", MAX_OBJECTS, "objects"));
        }

        private COSDictionary page(PageTree.Page page, COSDictionary parent,
                                   Set<PageBox> boxes) {
            COSDictionary source = page.dictionary();
            COSDictionary copy = new COSDictionary();
            copy.setItem(COSName.TYPE, COSName.PAGE);
            copy.setItem(COSName.PARENT, parent);
            copy.setItem(COSName.MEDIA_BOX, rectangle(page.media()));
            copy.setItem(COSName.CROP_BOX, rectangle(page.crop()));
            if (page.rotation() != 0) {
                copy.setInt(COSName.ROTATE, page.rotation());
            }
            copy.setItem(COSName.RESOURCES,
                    page.resources() == null ? new COSDictionary() : page.resources());
            for (COSName key : List.of(COSName.CONTENTS, COSName.GROUP, USER_UNIT)) {
                if (source.getItem(key) != null) {
                    copy.setItem(key, source.getItem(key));
                }
            }
            COSArray annotations = new COSArray();
            COSArray shown = source.getCOSArray(COSName.ANNOTS);
            for (int i = 0; shown != null && i < shown.size(); i++) {
                if (shown.getObject(i) instanceof COSDictionary annotation) {
                    COSStream appearance = PageReader.appearance(annotation);
                    double[] place = PageTree.box(annotation.getCOSArray(COSName.RECT));
                    if (appearance != null && place != null) {
                        annotations.add(picture(annotation, appearance, place));
                    }
                }
            }
            for (PageBox box : boxes) {
                annotations.add(mark(box));
            }
            if (annotations.size() > 0) {
                copy.setItem(COSName.ANNOTS, annotations);
            }
            return copy;
        }

        /** Returns what an annotation shows, without anything it does. */
        private static COSDictionary picture(COSDictionary annotation, COSStream appearance,
                                             double[] place) {
            COSDictionary picture = annotation(STAMP, place, appearance,
                    annotation.getInt(COSName.F, 0) & (PRINT | NO_ZOOM_NO_ROTATE));
            COSBase layer = annotation.getDictionaryObject(COSName.OC);
            if (isLayer(layer)) {
                picture.setItem(COSName.OC, layer);
            }
            return picture;
        }

        private static COSDictionary annotation(COSName subtype, double[] place,
                                                COSStream appearance, int flags) {
            COSDictionary annotation = new COSDictionary();
            annotation.setItem(COSName.TYPE, COSName.ANNOT);
            annotation.setItem(COSName.SUBTYPE, subtype);
            annotation.setItem(COSName.RECT, rectangle(place));
            annotation.setInt(COSName.F, flags | READ_ONLY | LOCKED);
            COSDictionary appearances = new COSDictionary();
            appearances.setItem(COSName.N, appearance);
            annotation.setItem(COSName.AP, appearances);
            return annotation;
        }

        /** Returns the box around a value. */
        private COSDictionary mark(PageBox box) {
            double off = DISTANCE + LINE / 2;
            double[] place = {box.left() - off, box.bottom() - off, box.right() + off,
                box.top() + off};
            COSStream drawing = document.getDocument().createCOSStream();
            drawing.setItem(COSName.TYPE, COSName.XOBJECT);
            drawing.setItem(COSName.SUBTYPE, COSName.FORM);
            drawing.setItem(COSName.BBOX, rectangle(place));
            drawing.setItem(COSName.RESOURCES, new COSDictionary());
            String content = String.format(Locale.ROOT,
                    "%.2f %.2f %.2f RG %.2f w %.2f %.2f %.2f %.2f re S\n",
                    GREEN[0], GREEN[1], GREEN[2], LINE, place[0] + LINE / 2,
                    place[1] + LINE / 2, place[2] - place[0] - LINE,
                    place[3] - place[1] - LINE);
            try (OutputStream stream = drawing.createRawOutputStream()) {
                stream.write(content.getBytes(StandardCharsets.US_ASCII));
            } catch (IOException e) {
                throw new PdfFormatException("a box could not be drawn", e);
            }
            COSDictionary mark = annotation(SQUARE, place, drawing, PRINT);
            COSArray colour = new COSArray();
            for (float part : GREEN) {
                colour.add(new COSFloat(part));
            }
            mark.setItem(COSName.C, colour);
            return mark;
        }

        private static COSArray rectangle(double[] sides) {
            COSArray rectangle = new COSArray();
            for (double side : sides) {
                rectangle.add(new COSFloat((float) side));
            }
            return rectangle;
        }

        // ---- what the pages refer to -----------------------------------------------------

        /** Keeps which layers a viewer shows, so that what is hidden stays hidden. */
        private static void layers(COSDictionary before, COSDictionary catalog) {
            COSDictionary properties = before.getCOSDictionary(COSName.OCPROPERTIES);
            COSArray groups = properties == null ? null : properties.getCOSArray(LAYER_LIST);
            COSDictionary state = properties == null ? null
                    : properties.getCOSDictionary(COSName.D);
            if (groups == null || state == null) {
                return;
            }
            COSDictionary kept = new COSDictionary();
            for (COSName key : List.of(COSName.getPDFName("BaseState"), COSName.ON,
                    COSName.OFF)) {
                if (state.getItem(key) != null) {
                    kept.setItem(key, state.getItem(key));
                }
            }
            COSDictionary copy = new COSDictionary();
            copy.setItem(LAYER_LIST, properties.getItem(LAYER_LIST));
            copy.setItem(COSName.D, kept);
            catalog.setItem(COSName.OCPROPERTIES, copy);
        }

        private static boolean isLayer(COSBase base) {
            return base instanceof COSDictionary dictionary
                    && (LAYER.equals(dictionary.getCOSName(COSName.TYPE))
                            || LAYERS.equals(dictionary.getCOSName(COSName.TYPE)));
        }

        /** A dictionary or an array that is still to be looked at. */
        private record Step(COSBase base, COSName under) {
        }

        /**
         * Takes everything out of the reachable objects that is not needed to show the
         * pages. What is not reachable afterwards is not written.
         */
        private void strip(COSDictionary catalog) {
            Set<COSBase> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            Deque<Step> pending = new ArrayDeque<>();
            pending.push(new Step(catalog, null));
            seen.add(catalog);
            int objects = 0;
            while (!pending.isEmpty()) {
                Step step = pending.pop();
                budget.step();
                if (++objects > MAX_OBJECTS) {
                    throw limit();
                }
                if (step.base() instanceof COSArray array) {
                    for (int i = 0; i < array.size(); i++) {
                        budget.step();
                        COSBase item = array.getObject(i);
                        if (isLeftOut(item, null) && !COSName.KIDS.equals(step.under())
                                && !COSName.ANNOTS.equals(step.under())) {
                            array.set(i, COSInteger.ZERO);
                        } else {
                            push(item, step.under(), seen, pending);
                        }
                    }
                } else if (step.base() instanceof COSDictionary dictionary) {
                    strip(dictionary, step.under(), seen, pending);
                }
            }
        }

        private static void strip(COSDictionary dictionary, COSName under, Set<COSBase> seen,
                                  Deque<Step> pending) {
            // In a dictionary of resources a key is a name, and /AF is a font like any other.
            boolean named = under != null
                    && (RESOURCE_KINDS.contains(under) || CHAR_PROCS.equals(under));
            COSName type = dictionary.getCOSName(COSName.TYPE);
            boolean own = COSName.CATALOG.equals(type) || COSName.PAGES.equals(type);
            for (COSName key : new ArrayList<>(dictionary.keySet())) {
                COSBase value = dictionary.getDictionaryObject(key);
                if (own) {
                    push(value, key, seen, pending);
                } else if (named ? isLeftOut(value, under)
                        : LEFT_OUT.contains(key) || isElsewhere(dictionary, key, value)
                                || isLeftOut(value, null) && !(COSName.PAGE.equals(type)
                                        && COSName.PARENT.equals(key))) {
                    dictionary.removeItem(key);
                } else {
                    push(value, named ? null : key, seen, pending);
                }
            }
        }

        /** Tells whether an entry puts the content of a stream into another file. */
        private static boolean isElsewhere(COSDictionary dictionary, COSName key,
                                           COSBase value) {
            return dictionary instanceof COSStream && COSName.F.equals(key)
                    && (value instanceof COSString || value instanceof COSDictionary);
        }

        private static boolean isLeftOut(COSBase value, COSName kind) {
            if (!(value instanceof COSDictionary dictionary)) {
                return false;
            }
            if (COSName.PROPERTIES.equals(kind)) {
                return !isLayer(value);
            }
            if (COSName.XOBJECT.equals(kind)) {
                COSName subtype = dictionary.getCOSName(COSName.SUBTYPE);
                return !COSName.FORM.equals(subtype) && !COSName.IMAGE.equals(subtype);
            }
            COSName type = dictionary.getCOSName(COSName.TYPE);
            return dictionary.containsKey(COSName.EF) || dictionary.containsKey(COSName.JS)
                    || type != null && KINDS_LEFT_OUT.contains(type);
        }

        private static void push(COSBase value, COSName under, Set<COSBase> seen,
                                 Deque<Step> pending) {
            COSBase base = value instanceof COSObject object ? object.getObject() : value;
            if ((base instanceof COSDictionary || base instanceof COSArray) && seen.add(base)) {
                pending.push(new Step(base, under));
            }
        }
    }
}

package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.EsjLimitException.Bound;
import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.internal.HeapRoom;
import de.bsnsoft.esj.pdf.ShownObjects.Kind;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashMap;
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
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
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
 * text of a form field — stays as a picture of itself; where the file leaves it to the viewer
 * to draw them, no copy is written, because it would show something else than the file. Of the
 * objects the pages refer to the copy holds the entries a viewer needs to draw them, and drops
 * every other one.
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

    /** How long the copy may take from the opened file to its last byte. */
    private static final Duration MAX_DURATION = Duration.ofSeconds(10);

    /**
     * What a copy may have beyond twice the length of the file: room for the boxes, and for
     * a small file whose objects take more space apart than packed together.
     */
    private static final long SLACK = 16L * 1024 * 1024;

    /** What an object of the copy takes on the heap at most, made and written. */
    private static final long WRITTEN = 2048;

    /** How many objects are made between two looks at the heap. */
    private static final int MADE_PER_LOOK = 1000;

    /** A fixed number in the place of the time the library would take. */
    private static final long FIXED_DOCUMENT_ID = 0L;

    private static final int PRINT = 4;
    private static final int NO_ZOOM_NO_ROTATE = 8 | 16;
    private static final int READ_ONLY = 64;
    private static final int LOCKED = 128;

    private static final COSName LAYER_LIST = COSName.getPDFName("OCGs");
    private static final COSName BASE_STATE = COSName.getPDFName("BaseState");
    private static final COSName USES = COSName.AS;
    private static final COSName STAMP = COSName.getPDFName("Stamp");
    private static final COSName SQUARE = COSName.getPDFName("Square");
    private static final COSName USER_UNIT = COSName.getPDFName("UserUnit");
    private static final COSName DISPLAY_TITLE = COSName.getPDFName("DisplayDocTitle");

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
        write(pdf, boxes(report), false, title, limits, out, digest(pdf, report));
    }

    /**
     * Writes a clean copy of the pages: the same copy as a marked one, without a box.
     *
     * <p>It is what a person may be shown in the place of the file itself. What the file
     * would do in a viewer is not in it: no action, no script, no link, no attachment, no
     * form. A form field and a note stay as the picture the file draws of them. Where the
     * file leaves it to the viewer to draw the value of one, the copy cannot show that value,
     * leaves it out and says so in what it returns; a marked copy refuses such a file.
     *
     * @param pdf    the bytes of the file
     * @param title  the title of the copy, which a viewer shows in the place of its name; it
     *               has to say that the copy is one
     * @param limits what to spend on opening the file
     * @param out    where the copy goes; it is not closed
     * @return what the copy leaves out of what the pages show
     * @throws IOException          if the copy could not be written
     * @throws EsjLimitException    if a bound was reached
     * @throws PdfException         if the file cannot be read
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Clean clean(byte[] pdf, String title, PdfLimits limits, OutputStream out)
            throws IOException {
        Objects.requireNonNull(pdf, "pdf");
        byte[] identifier = digest(pdf, null);
        int left = write(pdf, Map.of(), true, title, limits, out, identifier);
        return new Clean(left);
    }

    /**
     * What a clean copy leaves out of what the pages of the file show.
     *
     * @param valuesNotDrawn how many form fields and notes have a value that the file leaves to
     *                       the viewer to draw, and that the copy does not show
     */
    public record Clean(int valuesNotDrawn) {
    }

    /**
     * Writes a copy.
     *
     * @param lenient whether a value the file leaves to the viewer is left out, where a marked
     *                copy is refused
     * @return how many values were left out
     */
    private static int write(byte[] pdf, Map<Integer, Set<PageBox>> boxes, boolean lenient,
                             String title, PdfLimits limits, OutputStream out,
                             byte[] identifier) throws IOException {
        Objects.requireNonNull(pdf, "pdf");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(out, "out");
        if (pdf.length > limits.maxPdfBytes()) {
            throw new EsjLimitException("the file is " + pdf.length + " bytes long, and this"
                    + " reader opens a PDF of at most " + limits.maxPdfBytes(),
                    new Bound("maxPdfBytes", limits.maxPdfBytes(), "bytes"));
        }
        HeapRoom heap = new HeapRoom("a copy of the pages");
        DecodeBudget budget = new DecodeBudget(limits.maxDecodedBytes(),
                limits.maxObjectStreamObjects(), heap);
        PageBudget clock = new PageBudget(PageCheckOptions.defaults()
                .withMaxDuration(MAX_DURATION), heap);
        try (PDDocument document = open(pdf, budget)) {
            // The document was opened for this copy and is turned into it, so the streams go
            // from the file to the copy without lying in memory in between.
            Copy copy = new Copy(document, clock, heap, lenient);
            copy.build(boxes, title, identifier);
            heap.require(copy.size() * WRITTEN + WriterWalk.steps(document)
                    * WriterWalk.STEP_BYTES);
            ContainerWriter.save(document, budget, pdf.length,
                    new Bounded(out, clock, 2L * pdf.length + SLACK));
            return copy.left;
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
            if (report == null) {
                // A clean copy differs from the marked copy of a file where nothing was found.
                digest.update("clean".getBytes(StandardCharsets.US_ASCII));
                return digest.digest();
            }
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
        private final HeapRoom heap;
        private final PageLayers layers;
        private final ShownObjects shown;
        private final boolean lenient;
        private boolean redrawn;
        private int made;
        private int left;

        Copy(PDDocument document, PageBudget budget, HeapRoom heap, boolean lenient) {
            this.document = document;
            this.budget = budget;
            this.heap = heap;
            this.lenient = lenient;
            this.layers = PageLayers.of(document.getDocumentCatalog().getCOSObject());
            this.shown = new ShownObjects(layers, budget, MAX_OBJECTS, () -> {
                throw limit();
            });
        }

        /** Counts an object that is made for the copy. */
        private void make() {
            budget.step();
            if (++made > MAX_OBJECTS) {
                throw limit();
            }
            if (made % MADE_PER_LOOK == 0) {
                heap.require(MADE_PER_LOOK * WRITTEN);
            }
        }

        /** Returns how many objects the copy has, those of the file and those made for it. */
        long size() {
            return made + shown.size();
        }

        void build(Map<Integer, Set<PageBox>> boxes, String title, byte[] identifier) {
            COSDictionary before = document.getDocumentCatalog().getCOSObject();
            PageTree tree = PageTree.of(before, MAX_OBJECTS, MAX_OBJECTS, budget);
            if (!tree.complete()) {
                throw limit();
            }
            COSDictionary form = before.getCOSDictionary(COSName.ACRO_FORM);
            redrawn = form != null && form.getBoolean(COSName.NEED_APPEARANCES, false);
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
            shown.strip();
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
            make();
            COSDictionary resources = page.resources();
            if (resources == null) {
                resources = new COSDictionary();
            }
            // An object of its own, once: the resources of a node above are those of all
            // pages below it, and written into each of them they are as many copies.
            resources.setDirect(false);
            shown.add(resources, Kind.RESOURCES);
            copy.setItem(COSName.RESOURCES, resources);
            COSBase contents = source.getDictionaryObject(COSName.CONTENTS);
            if (contents instanceof COSStream || contents instanceof COSArray) {
                shown.add(contents, Kind.CONTENTS);
                copy.setItem(COSName.CONTENTS, source.getItem(COSName.CONTENTS));
            }
            if (source.getCOSDictionary(COSName.GROUP) != null) {
                shown.add(source.getCOSDictionary(COSName.GROUP), Kind.GROUP);
                copy.setItem(COSName.GROUP, source.getItem(COSName.GROUP));
            }
            if (source.getDictionaryObject(USER_UNIT) instanceof COSNumber unit) {
                copy.setItem(USER_UNIT, unit);
            }
            COSArray annotations = new COSArray();
            COSArray own = source.getCOSArray(COSName.ANNOTS);
            for (int i = 0; own != null && i < own.size(); i++) {
                make();
                if (own.getObject(i) instanceof COSDictionary annotation) {
                    COSStream appearance = PageReader.appearance(annotation);
                    double[] place = PageTree.box(annotation.getCOSArray(COSName.RECT));
                    if (PageReader.leftToViewer(annotation, appearance != null, redrawn)) {
                        if (lenient) {
                            left++;
                            continue;
                        }
                        throw new PdfFormatException("page " + page.number() + " has form"
                                + " fields or notes that a viewer draws and not the file, so a"
                                + " copy would not show them");
                    }
                    // A field without a value that the viewer draws anew shows nothing.
                    if (appearance != null && place != null
                            && !(redrawn && PageReader.isTextField(annotation))) {
                        annotations.add(picture(annotation, appearance, place));
                    }
                }
            }
            for (PageBox box : boxes) {
                make();
                annotations.add(mark(box));
            }
            if (annotations.size() > 0) {
                copy.setItem(COSName.ANNOTS, annotations);
            }
            return copy;
        }

        /** Returns what an annotation shows, without anything it does. */
        private COSDictionary picture(COSDictionary annotation, COSStream appearance,
                                      double[] place) {
            shown.add(appearance, Kind.DRAWING);
            COSDictionary picture = annotation(STAMP, place, appearance,
                    annotation.getInt(COSName.F, 0) & (PRINT | NO_ZOOM_NO_ROTATE));
            COSBase layer = annotation.getDictionaryObject(COSName.OC);
            if (layers.isLayer(layer)) {
                shown.add(layer, Kind.LAYER);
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

        /**
         * Keeps which layers a viewer shows, on the screen and in print, so that what is
         * hidden stays hidden.
         *
         * @param before  the catalog of the file
         * @param catalog the catalog of the copy
         */
        private void layers(COSDictionary before, COSDictionary catalog) {
            COSDictionary properties = before.getCOSDictionary(COSName.OCPROPERTIES);
            COSArray groups = properties == null ? null : properties.getCOSArray(LAYER_LIST);
            COSDictionary state = properties == null ? null
                    : properties.getCOSDictionary(COSName.D);
            if (groups == null || state == null) {
                return;
            }
            COSDictionary kept = new COSDictionary();
            if (state.getCOSName(BASE_STATE) != null) {
                kept.setItem(BASE_STATE, state.getCOSName(BASE_STATE));
            }
            for (COSName key : List.of(COSName.ON, COSName.OFF)) {
                if (state.getCOSArray(key) != null) {
                    shown.add(state.getCOSArray(key), Kind.LAYER);
                    kept.setItem(key, state.getItem(key));
                }
            }
            if (state.getCOSArray(USES) != null) {
                shown.add(state.getCOSArray(USES), Kind.EVENT);
                kept.setItem(USES, state.getItem(USES));
            }
            COSDictionary copy = new COSDictionary();
            shown.add(groups, Kind.LAYER);
            copy.setItem(LAYER_LIST, properties.getItem(LAYER_LIST));
            copy.setItem(COSName.D, kept);
            catalog.setItem(COSName.OCPROPERTIES, copy);
        }
    }

    /** Hands the copy on and stops it where it gets longer or slower than it may. */
    static final class Bounded extends FilterOutputStream {

        private final PageBudget budget;
        private final long most;
        private long written;

        Bounded(OutputStream out, PageBudget budget, long most) {
            super(out);
            this.budget = budget;
            this.most = most;
        }

        @Override
        public void write(int b) throws IOException {
            count(1);
            out.write(b);
        }

        @Override
        public void write(byte[] bytes, int from, int length) throws IOException {
            count(length);
            out.write(bytes, from, length);
        }

        private void count(int length) {
            budget.step();
            written += length;
            if (written > most) {
                throw new EsjLimitException("the marked copy of this file would be longer than "
                        + most + " bytes, twice the file and " + SLACK + " more",
                        new Bound("maxCopyBytes", most, "bytes"));
            }
        }
    }
}

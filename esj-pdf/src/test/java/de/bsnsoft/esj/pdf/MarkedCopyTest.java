package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.EsjException;
import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.internal.HeapRoom;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.apache.pdfbox.Loader;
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
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What a marked copy holds, what it does not, and where its boxes are. */
class MarkedCopyTest {

    private static final COSName PRINT = COSName.getPDFName("Print");

    private static final SemanticDocument INVOICE =
            PageFiles.invoice("/BT-1", "R-17", "/BG-22/BT-112", "119.00");

    private static byte[] marked(byte[] pdf) {
        PageCheckReport report = PageChecks.run(pdf, INVOICE);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            MarkedCopy.write(pdf, report, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** Returns everything the file holds as one text, its streams decoded. */
    private static String everything(byte[] pdf) throws IOException {
        StringBuilder all = new StringBuilder();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            document.setAllSecurityToBeRemoved(true);
            ByteArrayOutputStream plain = new ByteArrayOutputStream();
            document.save(plain, CompressParameters.NO_COMPRESSION);
            all.append(plain.toString(StandardCharsets.ISO_8859_1));
        }
        try (PDDocument document = Loader.loadPDF(pdf)) {
            for (var key : document.getDocument().getXrefTable().keySet()) {
                COSBase object = document.getDocument().getObjectFromPool(key).getObject();
                if (object instanceof COSStream stream) {
                    try (InputStream in = stream.createInputStream()) {
                        all.append(new String(in.readAllBytes(), StandardCharsets.ISO_8859_1));
                    }
                }
            }
        }
        return all.toString();
    }

    @Test
    void theCopyHoldsThePagesAndNothingElseOfTheFile() throws IOException {
        byte[] hybrid = Pdfs.facturX("<rsm:CrossIndustryInvoice xmlns:rsm=\"urn:un:unece:uncefact"
                .concat(":data:standard:CrossIndustryInvoice:100\">SECRET</rsm:"
                        + "CrossIndustryInvoice>").getBytes(StandardCharsets.UTF_8));
        byte[] pdf;
        try (PDDocument document = Loader.loadPDF(hybrid)) {
            PageFiles page = PageFiles.page().text(50, 700, "R-17 119,00 EUR");
            COSDictionary source = document.getPage(0).getCOSObject();
            source.setItem(COSName.RESOURCES, resources());
            source.setItem(COSName.CONTENTS, page.stream(
                    PageFiles.line(50, 700, 10, "R-17 119,00 EUR") + " /P <</MCID 0>> BDC EMC"
                            + " /AF /Files BDC EMC /Pic Do"));
            source.setItem(COSName.getPDFName("AF"), files(document, page));
            source.setItem(COSName.AA, action("Named"));
            source.setItem(COSName.METADATA, page.stream("SECRET metadata"));
            // An attachment, a script and a signature in every corner a page has.
            COSDictionary properties = new COSDictionary();
            properties.setItem(COSName.getPDFName("Files"), files(document, page));
            source.getCOSDictionary(COSName.RESOURCES).setItem(COSName.PROPERTIES, properties);
            COSStream picture = page.form("0 0 1 1 re f");
            picture.setItem(COSName.getPDFName("AF"), files(document, page));
            picture.setItem(COSName.METADATA, page.stream("SECRET metadata"));
            picture.setItem(COSName.getPDFName("PieceInfo"), files(document, page));
            COSDictionary pictures = new COSDictionary();
            pictures.setItem(COSName.getPDFName("Pic"), picture);
            COSStream hidden = page.stream("SECRET attachment");
            hidden.setItem(COSName.TYPE, COSName.getPDFName("EmbeddedFile"));
            pictures.setItem(COSName.getPDFName("AF"), hidden);
            source.getCOSDictionary(COSName.RESOURCES).setItem(COSName.XOBJECT, pictures);
            COSArray annotations = new COSArray();
            COSDictionary link = annotation(page, "Link", null);
            link.setItem(COSName.A, action("URI"));
            annotations.add(link);
            COSDictionary button = annotation(page, "Widget", "Press me");
            button.setItem(COSName.A, action("JavaScript"));
            button.setItem(COSName.FT, COSName.getPDFName("Btn"));
            annotations.add(button);
            COSDictionary signature = annotation(page, "Widget", "Signed by me");
            signature.setItem(COSName.FT, COSName.getPDFName("Sig"));
            signature.setItem(COSName.V, action("Sig"));
            annotations.add(signature);
            source.setItem(COSName.ANNOTS, annotations);
            COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
            catalog.setItem(COSName.OPEN_ACTION, action("JavaScript"));
            COSDictionary form = new COSDictionary();
            form.setItem(COSName.FIELDS, annotations);
            catalog.setItem(COSName.ACRO_FORM, form);
            document.getDocumentInformation().setAuthor("SECRET author");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            pdf = out.toByteArray();
        }
        assertTrue(everything(pdf).contains("SECRET"), "the file has what the copy leaves out");

        byte[] copy = marked(pdf);

        try (PdfContainer container = PdfContainer.open(copy)) {
            assertTrue(container.embeddedFiles().isEmpty());
            assertTrue(container.xmpPacket().isEmpty());
            assertTrue(container.facturX().isEmpty());
            assertTrue(container.pdfaIdentification().isEmpty());
        }
        String all = everything(copy);
        for (String gone : List.of("SECRET", "EmbeddedFile", "Filespec", "JavaScript", "/URI",
                "AcroForm", "OpenAction", "/AA", "/Metadata", "CrossIndustry", "/Sig", "/FT",
                "PieceInfo")) {
            assertFalse(all.contains(gone), gone);
        }
        assertTrue(all.contains("(Marked copy, not the invoice)"));
        try (PDDocument document = Loader.loadPDF(copy)) {
            assertEquals(MarkedCopy.TITLE, document.getDocumentInformation().getTitle());
            assertTrue(document.getDocumentCatalog().getViewerPreferences().displayDocTitle());
            assertNull(document.getDocumentCatalog().getMetadata());
            List<String> shown = new ArrayList<>();
            for (PDAnnotation annotation : document.getPage(0).getAnnotations()) {
                shown.add(annotation.getSubtype());
                assertTrue(annotation.isReadOnly() && annotation.isLocked());
            }
            // What the two fields showed, and the boxes around the number and the amount.
            assertEquals(List.of("Stamp", "Stamp", "Square", "Square"), shown);
        }
    }

    /**
     * Returns a page with every kind of object a page may refer to: fonts of three kinds,
     * pictures with masks and tables of colours, a pattern, two gradients, a state with a
     * soft mask and a form that is a group.
     */
    private static PageFiles richPage() {
        PageFiles page = PageFiles.page().text(50, 700, "R-17 119,00 EUR");
        COSDictionary function = dictionary("FunctionType", COSInteger.get(2),
                "Domain", PageFiles.box(0, 1), "C0", PageFiles.box(1, 0.2, 0),
                "C1", PageFiles.box(0, 0.3, 1), "N", COSInteger.ONE);
        COSStream table = page.stream("{ 0.5 mul dup dup }");
        fill(table, "FunctionType", COSInteger.get(4), "Domain", PageFiles.box(0, 1), "Range",
                PageFiles.box(0, 1, 0, 1, 0, 1));
        COSArray spot = array(COSName.getPDFName("Separation"), COSName.getPDFName("Spot"),
                COSName.DEVICERGB, new COSObject(table));
        page.resource(COSName.COLORSPACE, "Spot", spot);
        page.draw("/Spot cs 0.9 scn 50 600 60 60 re f 0 g");
        COSArray indexed = array(COSName.getPDFName("Indexed"), COSName.DEVICERGB,
                COSInteger.ONE, new COSObject(page.stream("\u00ff\u0000\u0000\u0000\u0000\u00ff")));
        COSStream mask = image(page, "\u0040\u00ff", 2, 8, COSName.DEVICEGRAY);
        COSStream picture = image(page, "\u0040", 2, 1, indexed);
        picture.setItem(COSName.SMASK, new COSObject(mask));
        page.resource(COSName.XOBJECT, "Pic", new COSObject(picture));
        page.draw("q 60 0 0 60 150 600 cm /Pic Do Q");
        COSStream filtered = image(page, "", 2, 8, COSName.DEVICEGRAY);
        filtered = predicted(page, filtered);
        page.resource(COSName.XOBJECT, "Filtered", new COSObject(filtered));
        page.draw("q 60 0 0 60 250 600 cm /Filtered Do Q");
        page.resource(COSName.SHADING, "Fade", dictionary("ShadingType", COSInteger.get(2),
                "ColorSpace", COSName.DEVICERGB, "Coords", PageFiles.box(50, 0, 110, 0),
                "Function", new COSObject(function), "Extend", array(COSBoolean.TRUE,
                        COSBoolean.TRUE)));
        page.draw("q 50 500 60 60 re W n /Fade sh Q");
        COSStream tile = page.stream("0 0.6 0 rg 0 0 3 3 re f");
        fill(tile, "PatternType", COSInteger.ONE, "PaintType", COSInteger.ONE, "TilingType",
                COSInteger.ONE, "BBox", PageFiles.box(0, 0, 6, 6), "XStep", COSInteger.get(6),
                "YStep", COSInteger.get(6), "Resources", new COSDictionary());
        page.resource(COSName.PATTERN, "Tile", new COSObject(tile));
        page.draw("/Pattern cs /Tile scn 150 500 60 60 re f 0 g");
        COSDictionary fade = dictionary("PatternType", COSInteger.get(2), "Shading",
                dictionary("ShadingType", COSInteger.get(3), "ColorSpace", COSName.DEVICERGB,
                        "Coords", PageFiles.box(280, 530, 0, 280, 530, 30), "Function",
                        new COSObject(function)));
        page.resource(COSName.PATTERN, "Fade", fade);
        page.draw("/Pattern cs /Fade scn 250 500 60 60 re f 0 g");
        COSStream veil = page.form("1 g 50 400 30 60 re f 0.4 g 80 400 30 60 re f");
        veil.setItem(COSName.GROUP, dictionary("S", COSName.getPDFName("Transparency"), "CS",
                COSName.DEVICEGRAY));
        page.resource(COSName.EXT_G_STATE, "Veil", dictionary("SMask", dictionary("S",
                COSName.getPDFName("Luminosity"), "G", new COSObject(veil)), "ca",
                new COSFloat(0.8f), "BM", COSName.getPDFName("Multiply")));
        page.draw("q /Veil gs 0.8 0 0.2 rg 50 400 60 60 re f Q");
        COSStream group = page.form("0 0 1 rg 150 400 40 60 re f 1 0 0 rg 170 400 40 60 re f");
        group.setItem(COSName.GROUP, dictionary("S", COSName.getPDFName("Transparency"), "I",
                COSBoolean.TRUE, "K", COSBoolean.TRUE));
        page.resource(COSName.EXT_G_STATE, "Half", dictionary("ca", new COSFloat(0.5f)));
        page.resource(COSName.XOBJECT, "Group", new COSObject(group));
        page.draw("q /Half gs /Group Do Q");
        COSDictionary drawings = PageFiles.helvetica();
        fill(drawings, "Subtype", COSName.getPDFName("Type3"), "FontMatrix",
                PageFiles.box(0.001, 0, 0, 0.001, 0, 0), "FontBBox",
                PageFiles.box(0, 0, 700, 700), "FirstChar", COSInteger.get(65), "LastChar",
                COSInteger.get(65), "Widths", array(COSInteger.get(700)), "CharProcs",
                page.drawings("700 0 0 0 700 700 d1 0 0 700 700 re f", "A"), "Encoding",
                dictionary("Type", COSName.ENCODING, "Differences",
                        array(COSInteger.get(65), COSName.getPDFName("A"))));
        page.font("Drawn", drawings);
        page.draw("BT /Drawn 40 Tf 250 400 Td (AA) Tj ET");
        COSDictionary mapped = PageFiles.helvetica();
        mapped.setItem(COSName.TO_UNICODE, page.stream("begincmap endcmap"));
        mapped.setItem(COSName.FONT_DESC, dictionary("Type", COSName.FONT_DESC, "FontName",
                COSName.getPDFName("Helvetica"), "Flags", COSInteger.get(32), "FontBBox",
                PageFiles.box(-100, -200, 1000, 900), "Style", dictionary("Panose",
                        new COSString("abc"))));
        page.font("Mapped", mapped);
        return page.draw("BT /Mapped 20 Tf 50 340 Td (Mapped) Tj ET");
    }

    private static COSStream predicted(PageFiles page, COSStream like) {
        // Two rows of a picture whose second is written as the difference to the first.
        COSStream stream = page.stream("\u0002\u0010\u0080\u0002\u0060\u0020");
        like.entrySet().stream().filter(entry -> !COSName.LENGTH.equals(entry.getKey()))
                .forEach(entry -> stream.setItem(entry.getKey(), entry.getValue()));
        stream.setItem(COSName.DECODE_PARMS, dictionary("Predictor", COSInteger.get(12),
                "Columns", COSInteger.TWO));
        return stream;
    }

    private static COSStream image(PageFiles page, String samples, int side, int bits,
                                   COSBase colours) {
        COSStream image = page.stream(samples);
        fill(image, "Type", COSName.XOBJECT, "Subtype", COSName.IMAGE, "Width",
                COSInteger.get(side), "Height", COSInteger.get(samples.length() == 2 ? 1
                        : samples.length() == 1 ? 1 : 2), "BitsPerComponent",
                COSInteger.get(bits), "ColorSpace", colours);
        return image;
    }

    private static COSArray array(COSBase... items) {
        COSArray array = new COSArray();
        for (COSBase item : items) {
            array.add(item);
        }
        return array;
    }

    private static COSDictionary dictionary(Object... entries) {
        return fill(new COSDictionary(), entries);
    }

    private static COSDictionary fill(COSDictionary dictionary, Object... entries) {
        for (int i = 0; i < entries.length; i += 2) {
            dictionary.setItem(COSName.getPDFName((String) entries[i]), (COSBase) entries[i + 1]);
        }
        return dictionary;
    }

    /** Calls something for every dictionary the page refers to, the page first. */
    private static void everywhere(COSBase base, Set<COSBase> seen,
                                   Consumer<COSDictionary> visitor) {
        COSBase object = base instanceof COSObject reference ? reference.getObject() : base;
        if (object == null || !seen.add(object)) {
            return;
        }
        if (object instanceof COSArray array) {
            for (int i = 0; i < array.size(); i++) {
                everywhere(array.get(i), seen, visitor);
            }
        } else if (object instanceof COSDictionary dictionary) {
            for (COSName key : List.copyOf(dictionary.keySet())) {
                if (!COSName.PARENT.equals(key)) {
                    everywhere(dictionary.getItem(key), seen, visitor);
                }
            }
            visitor.accept(dictionary);
        }
    }

    /** The boxes aside, the copy of a page is the page, dot by dot. */
    @Test
    void theCopyShowsWhatTheFileShows() throws IOException {
        byte[] pdf = richPage().save();
        BufferedImage file = render(pdf);
        BufferedImage copy = render(marked(pdf));
        int coloured = 0;
        // The two values stand above the rest, and only their boxes may differ.
        for (int y = 2 * (842 - 680); y < file.getHeight(); y++) {
            for (int x = 0; x < file.getWidth(); x++) {
                assertEquals(file.getRGB(x, y), copy.getRGB(x, y), x + "," + y);
                coloured += file.getRGB(x, y) != -1 ? 1 : 0;
            }
        }
        assertTrue(coloured > 9 * 100 * 100, "nine squares are drawn, dots: " + coloured);
    }

    /**
     * Every object of the page refers to an attachment, under a key nobody has heard of and
     * once more below something that calls itself a part of the document.
     */
    @Test
    void whatIsNotNeededToShowThePageIsNotInTheCopy() throws IOException {
        BufferedImage plain = render(richPage().save());
        for (String disguise : List.of("Catalog", "Pages", "Page", "Annot", "Font")) {
            // The second page only ends the first, whose content is written then.
            PageFiles page = richPage().next();
            COSStream secret = page.stream("SECRET attachment");
            secret.setItem(COSName.TYPE, COSName.getPDFName("EmbeddedFile"));
            COSObject reference = new COSObject(secret);
            COSDictionary source = page.document().getPage(0).getCOSObject();
            COSDictionary descriptions = source.getCOSDictionary(COSName.RESOURCES)
                    .getCOSDictionary(COSName.FONT).getCOSDictionary(COSName.getPDFName("Drawn"))
                    .getCOSDictionary(COSName.CHAR_PROCS);
            int[] places = new int[1];
            everywhere(source, Collections.newSetFromMap(new IdentityHashMap<>()), object -> {
                // Below this one a stream is what a letter looks like, and nothing else.
                if (object != descriptions) {
                    places[0]++;
                    fill(object, "Hidden", reference, "Wrapped", dictionary("Type",
                            COSName.getPDFName(disguise), "Kids", array(reference), "Parent",
                            dictionary("EF", dictionary("F", reference)), "Note",
                            new COSString("SECRET note")));
                }
            });
            assertTrue(places[0] > 30, "objects of the page: " + places[0]);
            byte[] pdf = page.save();
            assertTrue(everything(pdf).contains("SECRET"));
            byte[] copy = marked(pdf);
            String all = everything(copy);
            assertFalse(all.contains("SECRET"), disguise);
            assertFalse(all.contains("EmbeddedFile"), disguise);
            BufferedImage shown = render(copy);
            assertEquals(plain.getRGB(110, 440), shown.getRGB(110, 440));
            assertTrue(same(plain, shown), disguise);
        }
    }

    /** The content of a page is its content, whatever it says it is. */
    @Test
    void aPageShowsAllOfItsContent() throws IOException {
        for (String type : List.of("Metadata", "EmbeddedFile", "Filespec", "Action")) {
            PageFiles page = PageFiles.page().text(50, 700, "R-17 119,00").next();
            COSStream over = page.stream("0 0 1 rg 100 100 300 300 re f");
            over.setItem(COSName.TYPE, COSName.getPDFName(type));
            COSDictionary source = page.document().getPage(0).getCOSObject();
            source.setItem(COSName.CONTENTS, array(source.getItem(COSName.CONTENTS),
                    new COSObject(over)));
            byte[] pdf = page.save();
            assertTrue(same(render(pdf), render(marked(pdf))), type);
        }
    }

    /** Tells whether two pages look alike below the line of the values. */
    private static boolean same(BufferedImage one, BufferedImage other) {
        for (int y = 2 * (842 - 680); y < one.getHeight(); y++) {
            for (int x = 0; x < one.getWidth(); x++) {
                if (one.getRGB(x, y) != other.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** What stands once in the file above all its pages stands once in the copy. */
    @Test
    void resourcesOfManyPagesAreWrittenOnce() throws IOException {
        PageFiles page = PageFiles.page().text(50, 700, "R-17 119,00");
        for (int i = 0; i < 300; i++) {
            page.next();
        }
        COSDictionary root = page.document().getDocumentCatalog().getCOSObject()
                .getCOSDictionary(COSName.PAGES);
        COSArray widths = new COSArray();
        for (int i = 0; i < 4000; i++) {
            widths.add(new COSFloat((i * 7919 % 10_007) / 10f));
        }
        COSDictionary font = fill(PageFiles.helvetica(), "Widths", widths);
        COSDictionary resources = dictionary("Font", dictionary("F1", font));
        for (COSDictionary direct : List.of(font, resources,
                resources.getCOSDictionary(COSName.FONT))) {
            direct.setDirect(true);
        }
        root.setItem(COSName.RESOURCES, resources);
        for (PDPage one : page.document().getPages()) {
            one.getCOSObject().removeItem(COSName.RESOURCES);
        }
        byte[] pdf = page.save();
        byte[] copy = marked(pdf);
        assertTrue(copy.length < 2 * pdf.length, copy.length + " of " + pdf.length);
        try (PDDocument document = Loader.loadPDF(copy)) {
            assertEquals(301, document.getNumberOfPages());
            assertNotNull(document.getPage(300).getResources().getFont(COSName.getPDFName("F1")));
        }
    }

    @Test
    void aCopyStopsWhereItGetsTooLong() throws IOException {
        HeapRoom heap = new HeapRoom("a copy of the pages");
        PageBudget clock = new PageBudget(PageCheckOptions.defaults(), heap);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MarkedCopy.Bounded bounded = new MarkedCopy.Bounded(out, clock, 10);
        bounded.write(new byte[9]);
        bounded.write(1);
        EsjLimitException stopped = assertThrows(EsjLimitException.class,
                () -> bounded.write(1));
        assertEquals(10, stopped.bound().orElseThrow().value());
        assertEquals(10, out.size());
        PageBudget over = new PageBudget(PageCheckOptions.defaults()
                .withMaxDuration(Duration.ofMillis(1)), heap);
        MarkedCopy.Bounded late = new MarkedCopy.Bounded(OutputStream.nullOutputStream(), over,
                Long.MAX_VALUE);
        assertTimeout(Duration.ofSeconds(5), () -> assertThrows(PageBudget.Reached.class, () -> {
            while (true) {
                late.write(1);
            }
        }));
    }

    /** Every page lists the same hundred stamps, so a small file asks for many objects. */
    @Test
    void annotationsSharedByManyPagesAreCounted() {
        PageFiles page = PageFiles.page().text(50, 700, "R-17");
        for (int i = 0; i < 100; i++) {
            page.annotation("Stamp", 50, 500, "X", 4);
        }
        COSObject shared = new COSObject(page.document().getPage(0).getCOSObject()
                .getCOSArray(COSName.ANNOTS));
        for (int i = 0; i < 1500; i++) {
            page.next().entry(COSName.ANNOTS, shared);
        }
        byte[] pdf = page.save();
        PageCheckReport report = PageChecks.run(pdf, INVOICE);
        assertThrows(EsjLimitException.class,
                () -> MarkedCopy.write(pdf, report, new ByteArrayOutputStream()));
    }

    private static COSDictionary resources() {
        COSDictionary fonts = new COSDictionary();
        fonts.setItem(COSName.getPDFName("F1"), PageFiles.helvetica());
        COSDictionary resources = new COSDictionary();
        resources.setItem(COSName.FONT, fonts);
        return resources;
    }

    private static COSArray files(PDDocument document, PageFiles page) {
        COSDictionary embedded = new COSDictionary();
        COSStream content = page.stream("SECRET attachment");
        embedded.setItem(COSName.F, content);
        COSDictionary specification = new COSDictionary();
        specification.setItem(COSName.EF, embedded);
        specification.setString(COSName.F, "SECRET.xml");
        COSArray files = new COSArray();
        files.add(specification);
        return files;
    }

    private static COSDictionary action(String kind) {
        COSDictionary action = new COSDictionary();
        action.setItem(COSName.S, COSName.getPDFName(kind));
        action.setString(COSName.JS, "SECRET script");
        action.setString(COSName.URI, "https://example.com/SECRET");
        return action;
    }

    private static COSDictionary annotation(PageFiles page, String subtype, String text) {
        COSDictionary annotation = new COSDictionary();
        annotation.setItem(COSName.TYPE, COSName.ANNOT);
        annotation.setItem(COSName.SUBTYPE, COSName.getPDFName(subtype));
        annotation.setItem(COSName.RECT, PageFiles.box(300, 100, 400, 114));
        if (text != null) {
            COSStream appearance = page.form(PageFiles.line(2, 4, 10, text));
            appearance.setItem(COSName.RESOURCES, resources());
            COSDictionary appearances = new COSDictionary();
            appearances.setItem(COSName.N, appearance);
            annotation.setItem(COSName.AP, appearances);
        }
        return annotation;
    }

    @Test
    void theSameFileGivesTheSameBytes() {
        byte[] pdf = PageFiles.page().text(50, 700, "R-17 119,00 EUR").save();
        assertArrayEquals(marked(pdf), marked(pdf));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 90, 180, 270})
    void theBoxesAreAroundTheTextOnTurnedAndCutPages(int rotation) throws IOException {
        byte[] pdf = PageFiles.page().entry(COSName.ROTATE, COSInteger.get(rotation))
                .entry(COSName.CROP_BOX, PageFiles.box(40, 600, 340, 800))
                .draw(PageFiles.line(100, 700, 20, "119,00")).save();
        BufferedImage plain = render(pdf);
        BufferedImage marked = render(marked(pdf));
        assertEquals(plain.getWidth(), marked.getWidth());
        assertEquals(plain.getHeight(), marked.getHeight());
        // The ink of the text, and the green around it.
        int[] text = extent(plain, false);
        int[] green = extent(marked, true);
        assertNotNull(text);
        assertNotNull(green);
        for (int side = 0; side < 2; side++) {
            assertTrue(green[side] < text[side] && green[side] > text[side] - 24,
                    "the box begins just before the text");
            assertTrue(green[side + 2] > text[side + 2] && green[side + 2] < text[side + 2] + 24,
                    "the box ends just behind the text");
        }
    }

    private static BufferedImage render(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFRenderer(document).renderImageWithDPI(0, 144);
        }
    }

    /** Returns the rectangle of the green, or of the dark, pixels of a picture. */
    private static int[] extent(BufferedImage image, boolean green) {
        int[] extent = null;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                int r = rgb >> 16 & 0xFF;
                int g = rgb >> 8 & 0xFF;
                boolean hit = green ? g > r + 60 : r < 100 && g < 100;
                if (hit) {
                    extent = extent == null ? new int[] {x, y, x, y}
                            : new int[] {Math.min(extent[0], x), Math.min(extent[1], y),
                                Math.max(extent[2], x), Math.max(extent[3], y)};
                }
            }
        }
        return extent;
    }

    @Test
    void aLayerThatIsHiddenStaysHidden() throws IOException {
        PageFiles page = PageFiles.page().text(50, 700, "119,00")
                .draw("/OC /L BDC " + PageFiles.line(50, 600, 10, "Hidden") + " EMC");
        COSDictionary layer = new COSDictionary();
        layer.setItem(COSName.TYPE, COSName.getPDFName("OCG"));
        layer.setString(COSName.NAME, "L");
        COSObject reference = new COSObject(layer);
        page.resource(COSName.PROPERTIES, "L", reference);
        COSArray one = new COSArray();
        one.add(reference);
        COSDictionary state = new COSDictionary();
        state.setItem(COSName.OFF, one);
        COSDictionary properties = new COSDictionary();
        properties.setItem(COSName.getPDFName("OCGs"), one);
        properties.setItem(COSName.D, state);
        page.document().getDocumentCatalog().getCOSObject()
                .setItem(COSName.OCPROPERTIES, properties);
        BufferedImage image = render(marked(page.save()));
        assertTrue(extent(image, false)[3] < 2 * (842 - 650), "nothing dark below the amount");
    }

    @Test
    void everyPageIsThereAlsoTheOnesThatWereNotRead() throws IOException {
        PageFiles file = PageFiles.page().text(50, 700, "R-17");
        for (int i = 0; i < 9; i++) {
            file.next().text(50, 700, "Page");
        }
        byte[] pdf = file.save();
        PageCheckReport report = PageChecks.run(pdf, INVOICE,
                PageCheckOptions.defaults().withMaxPages(2));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MarkedCopy.write(pdf, report, "Markierte Kopie", PdfLimits.defaults(), out);
        try (PDDocument document = Loader.loadPDF(out.toByteArray())) {
            assertEquals(10, document.getNumberOfPages());
            assertEquals("Markierte Kopie", document.getDocumentInformation().getTitle());
            for (PDPage page : document.getPages()) {
                assertEquals(595, page.getMediaBox().getWidth());
            }
        }
    }

    @Test
    void whatCannotBeCopiedIsRefused() {
        PageCheckReport report = PageChecks.run(new byte[0], INVOICE);
        assertThrows(PdfException.class, () -> MarkedCopy.write(new byte[] {1}, report,
                new ByteArrayOutputStream()));
        byte[] pdf = PageFiles.page().text(50, 700, "R-17").save();
        assertThrows(EsjLimitException.class, () -> MarkedCopy.write(pdf, report,
                MarkedCopy.TITLE, PdfLimits.defaults().withMaxPdfBytes(10),
                new ByteArrayOutputStream()));
    }

    /** A copy without the words of a field shows another page, so there is none. */
    @Test
    void aFieldTheFileDoesNotDrawLeavesNoCopy() {
        PageFiles page = PageFiles.page().text(50, 700, "R-17").annotation("Widget", 50, 500,
                "119,00", 4);
        COSDictionary field = (COSDictionary) page.document().getPage(0).getCOSObject()
                .getCOSArray(COSName.ANNOTS).getObject(0);
        fill(field, "FT", COSName.getPDFName("Tx"), "V", new COSString("119,00"));
        field.removeItem(COSName.AP);
        byte[] pdf = page.save();
        PageCheckReport report = PageChecks.run(pdf, INVOICE);
        PdfFormatException refused = assertThrows(PdfFormatException.class,
                () -> MarkedCopy.write(pdf, report, new ByteArrayOutputStream()));
        assertTrue(refused.getMessage().startsWith("page 1 has form fields or notes"),
                refused.getMessage());
    }

    /** The viewer draws the words of such a field, whatever picture of them the file has. */
    @Test
    void aFieldTheViewerDrawsAnewLeavesNoCopy() throws IOException {
        for (String value : List.of("118,00", "")) {
            PageFiles page = PageFiles.page().text(50, 700, "R-17").annotation("Widget", 50, 500,
                    "Old text", 4);
            fill((COSDictionary) page.document().getPage(0).getCOSObject()
                    .getCOSArray(COSName.ANNOTS).getObject(0), "FT", COSName.getPDFName("Tx"),
                    "V", new COSString(value));
            page.document().getDocumentCatalog().getCOSObject().setItem(COSName.ACRO_FORM,
                    dictionary("NeedAppearances", COSBoolean.TRUE));
            byte[] pdf = page.save();
            if (value.isEmpty()) {
                // Nothing is lost: the field is empty, and the viewer shows it so.
                assertFalse(everything(marked(pdf)).contains(PageFiles.literal("Old text")));
            } else {
                assertThrows(PdfFormatException.class, () -> marked(pdf));
            }
        }
    }

    @Test
    void aButtonTheViewerDrawsAnewLeavesNoCopy() throws IOException {
        for (String caption : List.of("118,00", "4")) {
            PageFiles page = PageFiles.page().text(50, 700, "R-17").annotation("Widget", 50, 500,
                    "Old text", 4);
            fill((COSDictionary) page.document().getPage(0).getCOSObject()
                    .getCOSArray(COSName.ANNOTS).getObject(0), "FT", COSName.getPDFName("Btn"),
                    "MK", dictionary("CA", new COSString(caption)));
            page.document().getDocumentCatalog().getCOSObject().setItem(COSName.ACRO_FORM,
                    dictionary("NeedAppearances", COSBoolean.TRUE));
            byte[] pdf = page.save();
            if (caption.length() == 1) {
                // A box to tick, which the copy shows as the file does.
                assertTrue(everything(marked(pdf)).contains(PageFiles.literal("Old text")));
            } else {
                assertThrows(PdfFormatException.class, () -> marked(pdf));
            }
        }
    }

    /**
     * Which use a layer is meant for decides whether a viewer shows it on the screen or in
     * print, so the copy keeps that, and nothing else of what a layer says about itself.
     */
    @Test
    void aLayerKeepsTheUseItIsMeantFor() throws IOException {
        PageFiles page = PageFiles.page().text(50, 700, "R-17")
                .draw("/OC /L BDC " + PageFiles.line(50, 600, 10, "Draft") + " EMC");
        // The document lists the layer, and the layer does not say that it is one.
        COSObject layer = new COSObject(dictionary("Name", new COSString("L"), "Usage", dictionary(
                "Print", dictionary("PrintState", COSName.OFF, "Subtype",
                        COSName.getPDFName("Secret")),
                "View", dictionary("ViewState", COSName.ON), "Export",
                dictionary("ExportState", COSName.OFF), "CreatorInfo",
                dictionary("Creator", new COSString("Secret"))),
                "Secret", COSInteger.ONE));
        page.resource(COSName.PROPERTIES, "L", layer);
        COSArray events = array(dictionary("Event", PRINT, "Category",
                array(PRINT), "OCGs", array(layer), "Secret", COSInteger.ONE));
        page.document().getDocumentCatalog().getCOSObject().setItem(COSName.OCPROPERTIES,
                dictionary("OCGs", array(layer), "D", dictionary("ON", array(layer), "AS",
                        events, "Name", new COSString("Secret"))));
        byte[] copy = marked(page.save());
        assertFalse(everything(copy).contains("Secret"));
        try (PDDocument document = Loader.loadPDF(copy)) {
            COSDictionary properties = document.getDocumentCatalog().getCOSObject()
                    .getCOSDictionary(COSName.OCPROPERTIES);
            COSDictionary state = properties.getCOSDictionary(COSName.D);
            COSDictionary event = (COSDictionary) state.getCOSArray(COSName.AS).getObject(0);
            assertEquals(PRINT, event.getCOSName(COSName.getPDFName("Event")));
            COSDictionary kept = (COSDictionary) event.getCOSArray(COSName.getPDFName("OCGs"))
                    .getObject(0);
            assertSame(kept, properties.getCOSArray(COSName.getPDFName("OCGs")).getObject(0));
            assertSame(kept, document.getPage(0).getResources().getCOSObject()
                    .getCOSDictionary(COSName.PROPERTIES).getDictionaryObject("L"));
            COSDictionary use = kept.getCOSDictionary(COSName.getPDFName("Usage"));
            assertEquals(COSName.OFF, use.getCOSDictionary(PRINT)
                    .getCOSName(COSName.getPDFName("PrintState")));
            assertEquals(3, use.size());
        }
    }

    @Test
    void aFileOfObjectsWithoutEndIsRefusedInTime() {
        PageFiles page = PageFiles.page().text(50, 700, "R-17");
        COSArray list = new COSArray();
        for (int i = 0; i < 150_000; i++) {
            list.add(new COSArray());
        }
        COSDictionary state = new COSDictionary();
        state.setItem(COSName.D, list);
        byte[] pdf = page.resource(COSName.EXT_G_STATE, "G", state).save();
        PageCheckReport report = PageChecks.run(pdf, INVOICE);
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        assertTimeout(Duration.ofSeconds(20), () -> assertThrows(EsjLimitException.class,
                () -> MarkedCopy.write(pdf, report, new ByteArrayOutputStream())));
    }

    /**
     * Objects that each name the next one twice: the writer of the library would list the last
     * of them once for every way to it, which are more than there is memory.
     */
    @ParameterizedTest
    @CsvSource({"16, true", "24, false", "40, false", "3000, false"})
    void objectsWithManyWaysToThemAreCountedAndNotFollowed(int deep, boolean copied)
            throws IOException {
        for (boolean form : new boolean[] {false, true}) {
            byte[] pdf = form ? formsInForms(deep) : arraysInArrays(deep);
            PageCheckReport report = PageChecks.run(pdf, INVOICE);
            assertTimeout(Duration.ofSeconds(20), () -> {
                if (copied) {
                    MarkedCopy.write(pdf, report, new ByteArrayOutputStream());
                } else {
                    assertThrows(EsjException.class,
                            () -> MarkedCopy.write(pdf, report, new ByteArrayOutputStream()));
                }
            });
            // The invoice goes into the file by the same writer.
            assertTimeout(Duration.ofSeconds(20), () -> {
                try (PDDocument document = Loader.loadPDF(pdf)) {
                    if (copied) {
                        assertTrue(WriterWalk.steps(document) > 1L << deep);
                    } else {
                        assertThrows(EsjLimitException.class, () -> WriterWalk.steps(document));
                    }
                }
            });
        }
    }

    private static byte[] arraysInArrays(int deep) {
        COSBase inner = new COSObject(new COSDictionary());
        for (int i = 0; i < deep; i++) {
            COSArray twice = new COSArray();
            twice.add(inner);
            twice.add(inner);
            inner = new COSObject(twice);
        }
        return PageFiles.page().text(50, 700, "R-17").resource(COSName.COLORSPACE, "C", inner)
                .savePlain();
    }

    private static byte[] formsInForms(int deep) {
        PageFiles page = PageFiles.page().text(50, 700, "R-17");
        COSBase inner = new COSObject(page.form(PageFiles.line(2, 4, 10, "X")));
        for (int i = 0; i < deep; i++) {
            COSStream form = page.form("");
            COSDictionary forms = new COSDictionary();
            forms.setItem(COSName.getPDFName("A"), inner);
            forms.setItem(COSName.getPDFName("B"), inner);
            COSDictionary resources = new COSDictionary();
            resources.setItem(COSName.XOBJECT, forms);
            form.setItem(COSName.RESOURCES, resources);
            inner = new COSObject(form);
        }
        return page.resource(COSName.XOBJECT, "Outer", inner).savePlain();
    }
}

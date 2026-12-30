package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.SemanticDocument;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What a marked copy holds, what it does not, and where its boxes are. */
class MarkedCopyTest {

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

    @Test
    void aFileOfObjectsWithoutEndIsRefusedInTime() {
        PageFiles page = PageFiles.page().text(50, 700, "R-17");
        COSArray list = new COSArray();
        for (int i = 0; i < 150_000; i++) {
            list.add(new COSArray());
        }
        COSDictionary state = new COSDictionary();
        state.setItem(COSName.getPDFName("Any"), list);
        byte[] pdf = page.resource(COSName.EXT_G_STATE, "G", state).save();
        PageCheckReport report = PageChecks.run(pdf, INVOICE);
        assertEquals(PageCheck.Status.FOUND, report.values().get(0).status());
        assertTimeout(Duration.ofSeconds(20), () -> assertThrows(EsjLimitException.class,
                () -> MarkedCopy.write(pdf, report, new ByteArrayOutputStream())));
    }
}

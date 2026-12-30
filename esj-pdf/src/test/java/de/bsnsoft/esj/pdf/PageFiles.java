package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.SemanticDocument;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;

/**
 * Builds the pages the tests of the page check read, operator by operator, so that a test
 * says what the page draws and no library decides it.
 */
final class PageFiles implements AutoCloseable {

    /** The encoding of the font {@code /F1} of every page. */
    static final Charset WIN_ANSI = Charset.forName("windows-1252");

    private final PDDocument document = new PDDocument();
    private final List<COSDictionary> pages = new ArrayList<>();
    private StringBuilder content = new StringBuilder();
    private COSDictionary resources;

    private PageFiles() {
        next();
    }

    /** Begins a file with one page of A4 and Helvetica as {@code /F1}. */
    static PageFiles page() {
        return new PageFiles();
    }

    /** Begins another page. */
    PageFiles next() {
        finish();
        PDPage page = new PDPage(new PDRectangle(595, 842));
        document.addPage(page);
        pages.add(page.getCOSObject());
        resources = new COSDictionary();
        page.getCOSObject().setItem(COSName.RESOURCES, resources);
        font("F1", helvetica());
        return this;
    }

    /** Returns the dictionary of a font every viewer carries, with its usual encoding. */
    static COSDictionary helvetica() {
        COSDictionary font = new COSDictionary();
        font.setItem(COSName.TYPE, COSName.FONT);
        font.setItem(COSName.SUBTYPE, COSName.TYPE1);
        font.setItem(COSName.BASE_FONT, COSName.getPDFName("Helvetica"));
        font.setItem(COSName.ENCODING, COSName.WIN_ANSI_ENCODING);
        return font;
    }

    /** Puts a resource of the page under a name. */
    PageFiles resource(COSName kind, String name, COSBase value) {
        COSDictionary all = resources.getCOSDictionary(kind);
        if (all == null) {
            all = new COSDictionary();
            resources.setItem(kind, all);
        }
        all.setItem(COSName.getPDFName(name), value);
        return this;
    }

    PageFiles font(String name, COSDictionary font) {
        return resource(COSName.FONT, name, font);
    }

    /** Adds operators as they stand. */
    PageFiles draw(String operators) {
        content.append(operators).append('\n');
        return this;
    }

    /** Shows a line of ten-point Helvetica. */
    PageFiles text(double x, double y, String text) {
        return draw(line(x, y, 10, text));
    }

    /** Returns the operators that show a line of Helvetica. */
    static String line(double x, double y, double size, String text) {
        return String.format(Locale.ROOT, "BT /F1 %.2f Tf 1 0 0 1 %.2f %.2f Tm %s Tj ET", size,
                x, y, literal(text));
    }

    /** Returns a string in the encoding of the font, written in hexadecimal digits. */
    static String literal(String text) {
        StringBuilder hex = new StringBuilder("<");
        for (byte b : text.getBytes(WIN_ANSI)) {
            hex.append(String.format(Locale.ROOT, "%02X", b & 0xFF));
        }
        return hex.append('>').toString();
    }

    /** Sets an entry of the page. */
    PageFiles entry(COSName key, COSBase value) {
        pages.get(pages.size() - 1).setItem(key, value);
        return this;
    }

    static COSArray box(double... sides) {
        COSArray box = new COSArray();
        for (double side : sides) {
            box.add(new COSFloat((float) side));
        }
        return box;
    }

    /** Returns a stream with a dictionary to fill. */
    COSStream stream(byte[] bytes) {
        COSStream stream = document.getDocument().createCOSStream();
        try (OutputStream out = stream.createOutputStream(COSName.FLATE_DECODE)) {
            out.write(bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return stream;
    }

    COSStream stream(String text) {
        return stream(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    /** Returns a stream with bytes that are deflated already. */
    COSStream deflated(byte[] raw) {
        COSStream stream = document.getDocument().createCOSStream();
        try (OutputStream out = stream.createRawOutputStream()) {
            out.write(raw);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        stream.setItem(COSName.FILTER, COSName.FLATE_DECODE);
        return stream;
    }

    /** Returns a form over the whole page that finds the fonts of the page. */
    COSStream form(String operators) {
        COSStream form = stream(operators);
        form.setItem(COSName.TYPE, COSName.XOBJECT);
        form.setItem(COSName.SUBTYPE, COSName.FORM);
        form.setItem(COSName.BBOX, box(0, 0, 595, 842));
        return form;
    }

    /** Adds an annotation that shows a line of text at the lower left of its rectangle. */
    PageFiles annotation(String subtype, double x, double y, String text, int flags) {
        COSStream appearance = form(line(2, 4, 10, text));
        appearance.setItem(COSName.BBOX, box(0, 0, 200, 14));
        COSDictionary appearances = new COSDictionary();
        appearances.setItem(COSName.N, appearance);
        COSDictionary annotation = new COSDictionary();
        annotation.setItem(COSName.TYPE, COSName.ANNOT);
        annotation.setItem(COSName.SUBTYPE, COSName.getPDFName(subtype));
        annotation.setItem(COSName.RECT, box(x, y, x + 200, y + 14));
        annotation.setItem(COSName.F, COSInteger.get(flags));
        annotation.setItem(COSName.AP, appearances);
        COSDictionary page = pages.get(pages.size() - 1);
        COSArray annotations = page.getCOSArray(COSName.ANNOTS);
        if (annotations == null) {
            annotations = new COSArray();
            page.setItem(COSName.ANNOTS, annotations);
        }
        annotations.add(annotation);
        return this;
    }

    PDDocument document() {
        return document;
    }

    private void finish() {
        if (!pages.isEmpty() && content.length() > 0) {
            pages.get(pages.size() - 1).setItem(COSName.CONTENTS, stream(content.toString()));
        }
        content = new StringBuilder();
    }

    /** Writes the file. */
    byte[] save() {
        finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            document.save(out);
            document.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    @Override
    public void close() throws IOException {
        document.close();
    }

    // ---- invoices ------------------------------------------------------------------------

    /** Returns an invoice in euro with the values at the paths, path and value in turn. */
    static SemanticDocument invoice(String... values) {
        SemanticDocument.Builder invoice = SemanticDocument.builder().put("/BT-5", "EUR");
        for (int i = 0; i < values.length; i += 2) {
            invoice.put(values[i], values[i + 1]);
        }
        return invoice.build();
    }

    /** Returns the one result of a check of a page of one line against one value. */
    static PageCheck check(String printed, String path, String value) {
        return check(page().text(50, 700, printed).save(), path, value);
    }

    static PageCheck check(byte[] pdf, String path, String value) {
        return PageChecks.run(pdf, invoice(path, value)).values().get(0);
    }
}

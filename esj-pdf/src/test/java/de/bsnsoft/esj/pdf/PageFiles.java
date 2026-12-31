package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.SemanticDocument;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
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
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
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

    PageFiles font(String name, COSBase font) {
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

    /**
     * Writes a file by hand whose one page says {@code R-17} and whose resources carry an
     * array nobody draws. A library that built the file from objects would need them all.
     *
     * @param items  what stands in the array
     * @param packed whether the resources lie in an object stream, deflated
     */
    static byte[] withResources(byte[] items, boolean packed) {
        byte[] content = line(50, 700, 10, "R-17").getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream resources = new ByteArrayOutputStream();
        ascii(resources, "<< /Font << /F1 << /Type /Font /Subtype /Type1 /BaseFont /Helvetica"
                + " /Encoding /WinAnsiEncoding >> >> /X [");
        resources.writeBytes(items);
        ascii(resources, "] >>");
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        ascii(file, "%PDF-1.7\n");
        object(file, offsets, "<< /Type /Catalog /Pages 2 0 R >>", null);
        object(file, offsets, "<< /Type /Pages /Kids [3 0 R] /Count 1 >>", null);
        object(file, offsets, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842]"
                + " /Resources 5 0 R /Contents 4 0 R >>", null);
        object(file, offsets, "<< /Length " + content.length + " >>", content);
        if (packed) {
            byte[] objects = Pdfs.deflated(("5 0 " + resources.toString(
                    StandardCharsets.ISO_8859_1)).getBytes(StandardCharsets.ISO_8859_1));
            offsets.add(0);
            object(file, offsets, "<< /Type /ObjStm /N 1 /First 4 /Filter /FlateDecode /Length "
                    + objects.length + " >>", objects);
        } else {
            object(file, offsets, resources.toString(StandardCharsets.ISO_8859_1), null);
        }
        int table = file.size();
        int size = offsets.size() + 1;
        if (packed) {
            ByteBuffer rows = ByteBuffer.allocate((size + 1) * 7);
            rows.put(new byte[7]);
            for (int offset : offsets) {
                // The object at no offset is the first of the object stream behind it.
                rows.put((byte) (offset == 0 ? 2 : 1)).putInt(offset == 0 ? 6 : offset)
                        .putShort((short) 0);
            }
            rows.put((byte) 1).putInt(table).putShort((short) 0);
            object(file, offsets, "<< /Type /XRef /Size " + (size + 1) + " /Root 1 0 R"
                    + " /W [1 4 2] /Length " + rows.capacity() + " >>", rows.array());
        } else {
            ascii(file, "xref\n0 " + size + "\n0000000000 65535 f \n");
            offsets.forEach(offset -> ascii(file,
                    String.format(Locale.ROOT, "%010d 00000 n \n", offset)));
            ascii(file, "trailer\n<< /Size " + size + " /Root 1 0 R >>\n");
        }
        ascii(file, "startxref\n" + table + "\n%%EOF\n");
        return file.toByteArray();
    }

    /** Writes the next object of a file, with the bytes of its stream if it is one. */
    private static void object(ByteArrayOutputStream file, List<Integer> offsets,
                               String written, byte[] stream) {
        offsets.add(file.size());
        ascii(file, offsets.size() + " 0 obj\n" + written);
        if (stream != null) {
            ascii(file, "\nstream\n");
            file.writeBytes(stream);
            ascii(file, "\nendstream");
        }
        ascii(file, "\nendobj\n");
    }

    private static void ascii(ByteArrayOutputStream file, String text) {
        file.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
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

    /** Returns the descriptions of the glyphs of a font of drawings, all alike. */
    COSDictionary drawings(String operators, String... names) {
        COSDictionary drawings = new COSDictionary();
        for (String name : names) {
            drawings.setItem(COSName.getPDFName(name), stream(operators));
        }
        return drawings;
    }

    /** Puts a picture of one grey dot under a name. */
    PageFiles picture(String name) {
        COSStream picture = stream(new byte[] {(byte) 0x80});
        picture.setItem(COSName.TYPE, COSName.XOBJECT);
        picture.setItem(COSName.SUBTYPE, COSName.IMAGE);
        picture.setItem(COSName.WIDTH, COSInteger.ONE);
        picture.setItem(COSName.HEIGHT, COSInteger.ONE);
        picture.setItem(COSName.BITS_PER_COMPONENT, COSInteger.get(8));
        picture.setItem(COSName.COLORSPACE, COSName.DEVICEGRAY);
        return resource(COSName.XOBJECT, name, picture);
    }

    /** Draws a picture over a part of the page. */
    PageFiles picture(double x, double y, double width, double height) {
        return picture("Picture").draw(String.format(Locale.ROOT,
                "q %.2f 0 0 %.2f %.2f %.2f cm /Picture Do Q", width, height, x, y));
    }

    /** Draws lines, as many as there are asked for, in the lower right corner. */
    PageFiles lines(int count) {
        StringBuilder lines = new StringBuilder("0.1 w 500 20 m ");
        for (int i = 0; i < count; i++) {
            lines.append(500 + i % 40).append(' ').append(20 + i % 7).append(" l ");
        }
        return draw(lines.append('S').toString());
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
        return save(CompressParameters.DEFAULT_COMPRESSION);
    }

    /**
     * Writes the file without object streams. To fill them, the library first collects every
     * object along every way that leads to it, and objects that each name the next one twice
     * have more ways than this module's tests have memory.
     */
    byte[] savePlain() {
        return save(CompressParameters.NO_COMPRESSION);
    }

    private byte[] save(CompressParameters compression) {
        finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            document.save(out, compression);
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

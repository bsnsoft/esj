package de.bsnsoft.esj.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/**
 * Builds a PDF that does everything a viewer lets a file do beyond showing its pages: a
 * script on opening, in the name tree, on a page and on an annotation, a launch action, a
 * submit action, a link over the whole page, a link to a local file, and two form fields,
 * one that draws its value and one that leaves it to the viewer.
 */
final class ActivePdfs {

    /** The text on the page. */
    static final String TEXT = "Invoice R-17 total 119,00 EUR";

    /** The text of every script, which must never reach the copy or a finding. */
    static final String SCRIPT = "app.alert('esj-hostile-script')";

    /** The value of the field the file draws. */
    static final String DRAWN = "drawn-field-value";

    /** The value of the field the file leaves to the viewer. */
    static final String UNDRAWN = "undrawn-field-value";

    private ActivePdfs() {
    }

    /** Returns the hostile PDF, with both fields. */
    static byte[] hostile() {
        return build(true);
    }

    /** Returns the hostile PDF without the field the viewer would have to draw. */
    static byte[] hostileDrawn() {
        return build(false);
    }

    /** Returns a page with a web link, a mail link and a destination to open at. */
    static byte[] plainLinks() {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            COSArray annotations = new COSArray();
            annotations.add(link(0, 0, 10, 10, uri("https://example.com/")));
            annotations.add(link(10, 10, 20, 20, uri(" HTTP://example.com/")));
            annotations.add(link(20, 20, 30, 30, uri("mailto:billing@example.com")));
            page.getCOSObject().setItem(COSName.ANNOTS, annotations);
            COSArray destination = new COSArray();
            destination.add(page.getCOSObject());
            destination.add(COSName.getPDFName("Fit"));
            document.getDocumentCatalog().getCOSObject()
                    .setItem(COSName.getPDFName("OpenAction"), destination);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Returns a page that acts on opening as given and carries links to the given addresses.
     *
     * @param opening the action on opening the file, or null for none
     * @param shown   the action on showing the page, or null for none
     * @param links   the addresses of the links on the page
     */
    static byte[] opening(COSDictionary opening, COSDictionary shown, String... links) {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            if (opening != null) {
                document.getDocumentCatalog().getCOSObject()
                        .setItem(COSName.getPDFName("OpenAction"), opening);
            }
            if (shown != null) {
                COSDictionary pageActions = new COSDictionary();
                pageActions.setItem(COSName.O, shown);
                page.getCOSObject().setItem(COSName.AA, pageActions);
            }
            COSArray annotations = new COSArray();
            int at = 0;
            for (String address : links) {
                annotations.add(link(at, at, at + 10, at + 10, uri(address)));
                at += 10;
            }
            page.getCOSObject().setItem(COSName.ANNOTS, annotations);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Returns an action of the given type, with an optional name for a named action. */
    static COSDictionary action(String type, String name) {
        COSDictionary action = new COSDictionary();
        action.setName(COSName.S, type);
        if (name != null) {
            action.setName(COSName.N, name);
        }
        return action;
    }

    private static byte[] build(boolean undrawn) {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700);
                content.showText(TEXT);
                content.endText();
            }
            COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
            catalog.setItem(COSName.getPDFName("OpenAction"), script());

            COSDictionary names = new COSDictionary();
            COSDictionary scripts = new COSDictionary();
            COSArray entries = new COSArray();
            entries.add(new COSString("start"));
            entries.add(script());
            scripts.setItem(COSName.NAMES, entries);
            names.setItem(COSName.JAVA_SCRIPT, scripts);
            catalog.setItem(COSName.NAMES, names);

            COSDictionary pageActions = new COSDictionary();
            pageActions.setItem(COSName.O, script());
            page.getCOSObject().setItem(COSName.AA, pageActions);

            COSArray annotations = new COSArray();
            COSDictionary whole = link(0, 0, 595, 842, uri("https://example.com/phish"));
            annotations.add(whole);
            COSDictionary launch = new COSDictionary();
            launch.setName(COSName.S, "Launch");
            launch.setString(COSName.F, "calc.exe");
            annotations.add(link(10, 10, 20, 20, launch));
            COSDictionary local = link(20, 20, 30, 30, uri("file:///etc/passwd"));
            annotations.add(local);
            COSDictionary noted = link(30, 30, 40, 40, uri("https://example.com/"));
            COSDictionary noteActions = new COSDictionary();
            noteActions.setItem(COSName.getPDFName("E"), script());
            noted.setItem(COSName.AA, noteActions);
            annotations.add(noted);

            COSArray fields = new COSArray();
            COSDictionary drawn = field(document, 50, 600, DRAWN, true);
            COSDictionary submit = new COSDictionary();
            submit.setName(COSName.S, "SubmitForm");
            submit.setString(COSName.F, "https://example.com/collect");
            drawn.setItem(COSName.A, submit);
            annotations.add(drawn);
            fields.add(drawn);
            if (undrawn) {
                COSDictionary left = field(document, 50, 560, UNDRAWN, false);
                annotations.add(left);
                fields.add(left);
            }
            page.getCOSObject().setItem(COSName.ANNOTS, annotations);
            COSDictionary form = new COSDictionary();
            form.setItem(COSName.FIELDS, fields);
            catalog.setItem(COSName.ACRO_FORM, form);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static COSDictionary script() {
        COSDictionary action = new COSDictionary();
        action.setName(COSName.S, "JavaScript");
        action.setString(COSName.JS, SCRIPT);
        return action;
    }

    private static COSDictionary uri(String address) {
        COSDictionary action = new COSDictionary();
        action.setName(COSName.S, "URI");
        action.setString(COSName.URI, address);
        return action;
    }

    private static COSDictionary link(float left, float bottom, float right, float top,
                                      COSDictionary action) {
        COSDictionary link = new COSDictionary();
        link.setItem(COSName.TYPE, COSName.ANNOT);
        link.setName(COSName.SUBTYPE, "Link");
        link.setItem(COSName.RECT, new PDRectangle(left, bottom, right - left, top - bottom)
                .getCOSArray());
        link.setItem(COSName.A, action);
        return link;
    }

    /** Returns a text field, with the picture of its value or without one. */
    private static COSDictionary field(PDDocument document, float left, float bottom,
                                       String value, boolean drawn) throws IOException {
        COSDictionary field = new COSDictionary();
        field.setItem(COSName.TYPE, COSName.ANNOT);
        field.setName(COSName.SUBTYPE, "Widget");
        field.setName(COSName.FT, "Tx");
        field.setString(COSName.T, value + "-name");
        field.setString(COSName.V, value);
        field.setItem(COSName.RECT, new PDRectangle(left, bottom, 200, 20).getCOSArray());
        field.setInt(COSName.F, 4);
        if (drawn) {
            COSStream appearance = document.getDocument().createCOSStream();
            appearance.setItem(COSName.TYPE, COSName.XOBJECT);
            appearance.setItem(COSName.SUBTYPE, COSName.FORM);
            appearance.setItem(COSName.BBOX, new PDRectangle(0, 0, 200, 20).getCOSArray());
            COSDictionary fonts = new COSDictionary();
            fonts.setItem(COSName.getPDFName("Helv"),
                    new PDType1Font(Standard14Fonts.FontName.HELVETICA).getCOSObject());
            COSDictionary resources = new COSDictionary();
            resources.setItem(COSName.FONT, fonts);
            appearance.setItem(COSName.RESOURCES, resources);
            try (OutputStream out = appearance.createOutputStream()) {
                out.write(("BT /Helv 10 Tf 2 6 Td (" + value + ") Tj ET")
                        .getBytes(StandardCharsets.US_ASCII));
            }
            COSDictionary appearances = new COSDictionary();
            appearances.setItem(COSName.N, appearance);
            field.setItem(COSName.AP, appearances);
        }
        return field;
    }

    /** The words every part of a copy must be without. */
    static final List<String> ACTIVE = List.of("esj-hostile-script", "/JavaScript", "/JS",
            "/Launch", "calc.exe", "/URI", "example.com", "/etc/passwd", "/OpenAction", "/AA",
            "/SubmitForm", "/AcroForm", "/Names", "/Link", "/Widget");
}

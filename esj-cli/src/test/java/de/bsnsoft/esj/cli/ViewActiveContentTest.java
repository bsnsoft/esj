package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A hybrid invoice whose PDF does what a viewer lets a file do: a script when it opens, in
 * the name tree, on its page and on a note, a launch action, a submit action, a link over
 * the whole page. The page of {@code esj view} never frames it, and {@code esj validate}
 * warns about it without changing its verdict.
 */
class ViewActiveContentTest {

    /** The text of every script, which must never reach a copy or a message. */
    private static final String SCRIPT = "app.alert('esj-hostile-script')";

    /** A hybrid whose values are on its page, so that a marked copy is made. */
    private static final String MARKED = "dist/pages/differs.pdf";

    /** A hybrid whose page carries none of its values. */
    private static final String PLAIN = "conformance/pdf/factur-x.pdf";

    /** The words no framed file may carry. */
    private static final List<String> ACTIVE = List.of("esj-hostile-script", "/JavaScript",
            "/JS", "/Launch", "calc.exe", "/URI", "example.com", "/OpenAction", "/AA",
            "/SubmitForm", "/AcroForm", "/Link", "/Widget");

    @TempDir
    private Path in;

    @TempDir
    private Path out;

    @TempDir
    private Path temporary;

    @Test
    void aMarkedPageIsACopyAndTheReceivedFileIsADownload() throws IOException {
        Path directory = view("marked", hostile(MARKED, Field.NONE));
        String page = page(directory);
        assertTrue(page.contains("<iframe src=\"marked.marked.pdf\""), page);
        assertTrue(page.contains("<a href=\"marked.copy.pdf\" target=\"_blank\""), page);
        assertTrue(page.contains("<a href=\"received/marked.pdf\" download target=\"_blank\" rel=\"noopener noreferrer\">"), page);
        assertInert(directory, "marked.marked.pdf", MARKED);
        assertInert(directory, "marked.copy.pdf", MARKED);
    }

    @Test
    void aFormFieldThatDrawsItsValueIsMarkedAsAPicture() throws IOException {
        Path directory = view("drawn", hostile(MARKED, Field.DRAWN));
        String page = page(directory);
        assertTrue(page.contains("<iframe src=\"drawn.marked.pdf\""), page);
        assertFalse(page.contains("Form fields"), page);
        assertInert(directory, "drawn.marked.pdf", MARKED);
    }

    @Test
    void aFormFieldThatLeavesItsValueToTheViewerIsACopyWithoutMarks() throws IOException {
        Path directory = view("field", hostile(MARKED, Field.UNDRAWN));
        String page = page(directory);
        assertFramesOnlyTheCopy(page, "field.copy.pdf");
        assertTrue(page.contains("<p class=\"note\">The places could not be marked in this"
                + " PDF.</p>"), page);
        assertTrue(page.contains("<p class=\"note\">Form fields whose value only a PDF viewer"
                + " would draw are empty here.</p>"), page);
        assertInert(directory, "field.copy.pdf", MARKED);
        assertFalse(everything(Files.readAllBytes(directory.resolve("field.copy.pdf")))
                .contains("undrawn-value"), "the value the viewer would draw is not there");
    }

    @Test
    void aPageWithNothingFoundIsACopyWithoutMarks() throws IOException {
        Path directory = view("nothing", hostile(PLAIN, Field.NONE));
        String page = page(directory);
        assertFramesOnlyTheCopy(page, "nothing.copy.pdf");
        assertInert(directory, "nothing.copy.pdf", PLAIN);
    }

    @Test
    void withoutThePageCheckThePageIsACopyWithoutMarks() throws IOException {
        Path directory = view("unchecked", hostile(MARKED, Field.NONE), "--no-page-check");
        String page = page(directory);
        assertFramesOnlyTheCopy(page, "unchecked.copy.pdf");
        assertInert(directory, "unchecked.copy.pdf", MARKED);
    }

    @Test
    void aDeadEndIsACopyAsWell() throws IOException {
        byte[] scan = hostile(PLAIN, Field.NONE);
        // A PDF without an attachment: the same page and everything it does.
        try (PDDocument document = Loader.loadPDF(scan)) {
            COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
            catalog.getCOSDictionary(COSName.NAMES).removeItem(COSName.EMBEDDED_FILES);
            catalog.removeItem(COSName.getPDFName("AF"));
            scan = save(document);
        }
        Path directory = out.resolve("scan");
        Cli.Run run = run("view", "--out", directory.toString(),
                Fixtures.write(in, "scan.pdf", scan));
        assertEquals(ExitCode.INPUT, run.exitCode(), run.err());
        assertFramesOnlyTheCopy(page(directory), "scan.copy.pdf");
    }

    @Test
    void theJsonObjectNamesTheCopy() throws IOException {
        Path directory = out.resolve("json");
        Cli.Run run = run("view", "--out", directory.toString(), "--output", "json",
                Fixtures.write(in, "json.pdf", hostile(PLAIN, Field.NONE)));
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        assertTrue(run.text().contains("\"copy\": \"" + directory.resolve("json.copy.pdf")
                + "\""), run.text());
    }

    @Test
    void validateWarnsAndKeepsItsVerdict() throws IOException {
        String plain = Fixtures.file(in, PLAIN);
        String hostile = Fixtures.write(in, "hostile.pdf", hostile(PLAIN, Field.NONE));
        Cli.Run before = Cli.run("validate", plain);
        Cli.Run after = Cli.run("validate", hostile);
        assertEquals(before.exitCode(), after.exitCode(), after.text() + after.err());
        assertFalse(before.text().contains("PDF-ACTIVE-CONTENT"), before.text());
        assertTrue(after.text().contains("PDF-ACTIVE-CONTENT"), after.text());
        assertTrue(after.text().contains("4 scripts, 1 launch action, 1 submit action,"
                + " 2 actions on opening"), after.text());
        assertFalse((after.text() + after.err()).contains("esj-hostile-script"), after.text());
        String verdict = line(before.text(), "Invoice:");
        assertEquals(verdict, line(after.text(), "Invoice:"));

        Cli.Run json = Cli.run("validate", "--output", "json", hostile);
        assertTrue(json.text().contains("\"code\": \"PDF-ACTIVE-CONTENT\""), json.text());
        assertTrue(json.text().contains("\"severity\": \"warning\""), json.text());
    }

    /**
     * Scripts and actions are a point of the answer; a link a person has to click is
     * information and no point.
     */
    @Test
    void theAnswerAsksToClearScriptsAndLeavesALinkAlone() {
        String plain = Fixtures.file(in, PLAIN);
        String hostile = Fixtures.write(in, "answered.pdf", hostile(PLAIN, Field.NONE));
        String linked = Fixtures.write(in, "linked.pdf", linked(PLAIN));

        String before = Cli.run("validate", "--output", "json", plain).text();
        String after = Cli.run("validate", "--output", "json", hostile).text();
        String link = Cli.run("validate", "--output", "json", linked).text();

        assertTrue(after.contains("\"rule\": \"PDF-ACTIVE-CONTENT\""), after);
        assertTrue(after.contains("\"de\": \"PDF enthält aktive Inhalte\""), after);
        assertTrue(after.contains("Die PDF-Datei enthält Skripte oder Aktionen, die ein"
                + " Anzeigeprogramm ausführen könnte. Eine Rechnung braucht das nicht. Klären"
                + " Sie den Absender, bevor Sie die Datei öffnen."), after);
        assertTrue(after.contains("\"kind\": \"review\""), after);
        assertFalse(before.contains("\"rule\": \"PDF-ACTIVE-CONTENT\""), before);
        assertTrue(link.contains("\"code\": \"PDF-ACTIVE-CONTENT\""), link);
        assertFalse(link.contains("\"rule\": \"PDF-ACTIVE-CONTENT\""), link);
        assertEquals(kind(before), kind(link));
    }

    private static String kind(String json) {
        Matcher matcher = Pattern.compile("\"kind\": \"([a-z-]+)\"").matcher(json);
        assertTrue(matcher.find(), json);
        return matcher.group(1);
    }

    /**
     * Returns a fixture with one link over a corner of its first page, of a scheme a viewer
     * follows only when it is clicked: information, and no web link, which is not counted.
     */
    private static byte[] linked(String fixture) {
        try (PDDocument document = Loader.loadPDF(Fixtures.bytes(fixture))) {
            PDPage page = document.getPage(0);
            COSArray annotations = page.getCOSObject().getCOSArray(COSName.ANNOTS);
            if (annotations == null) {
                annotations = new COSArray();
                page.getCOSObject().setItem(COSName.ANNOTS, annotations);
            }
            annotations.add(link(new PDRectangle(0, 0, 5, 5), uri("file:///tmp/invoice.txt")));
            return save(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------- helpers

    private static String line(String text, String start) {
        for (String line : text.split("\n")) {
            if (line.startsWith(start)) {
                return line;
            }
        }
        return "";
    }

    private Path view(String name, byte[] pdf, String... more) {
        Path directory = out.resolve(name);
        List<String> args = new ArrayList<>(List.of("view", "--out", directory.toString()));
        args.addAll(List.of(more));
        args.add(Fixtures.write(in, name + ".pdf", pdf));
        Cli.Run run = run(args.toArray(String[]::new));
        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
        return directory;
    }

    private Cli.Run run(String... args) {
        return Cli.runOn(new Desktop.Machine("Mac OS X", temporary, "en", new Desktop.Launcher() {
            @Override
            public boolean open(List<String> command) {
                return false;
            }

            @Override
            public java.util.Optional<String> ask(List<String> command) {
                return java.util.Optional.empty();
            }
        }), Map.of(), args);
    }

    private static String page(Path directory) throws IOException {
        return Files.readString(directory.resolve("index.html"));
    }

    private static void assertFramesOnlyTheCopy(String page, String copy) {
        List<String> frames = new ArrayList<>();
        Matcher frame = Pattern.compile("<iframe[^>]* src=\"([^\"]*)\"").matcher(page);
        while (frame.find()) {
            frames.add(frame.group(1));
        }
        assertTrue(frames.contains(copy), frames + " " + page);
        assertTrue(frames.stream().noneMatch(name -> name.startsWith("received/")), page);
        assertFalse(page.contains("Without marks"), page);
        assertTrue(Pattern.compile("<a href=\"received/[^\"]*\" download target=\"_blank\""
                + " rel=\"noopener noreferrer\">").matcher(page).find(), page);
    }

    /** The copy carries nothing that acts, and the text of the pages of the original. */
    private static void assertInert(Path directory, String copy, String original)
            throws IOException {
        byte[] bytes = Files.readAllBytes(directory.resolve(copy));
        String all = everything(bytes);
        for (String active : ACTIVE) {
            assertFalse(all.contains(active), copy + " carries " + active);
        }
        assertEquals(text(Fixtures.bytes(original)), text(bytes), copy);
    }

    static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static String everything(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            StringBuilder all = new StringBuilder();
            ByteArrayOutputStream plain = new ByteArrayOutputStream();
            document.save(plain, CompressParameters.NO_COMPRESSION);
            all.append(plain.toString(StandardCharsets.ISO_8859_1));
            for (var key : document.getDocument().getXrefTable().keySet()) {
                COSBase object = document.getDocument().getObjectFromPool(key).getObject();
                if (object instanceof COSStream stream) {
                    try (var stream1 = stream.createInputStream()) {
                        all.append(new String(stream1.readAllBytes(),
                                StandardCharsets.ISO_8859_1));
                    }
                }
            }
            return all.toString();
        }
    }

    /**
     * Returns a fixture with every kind of active content added, and with a form field that
     * draws its value where asked.
     */
    private enum Field { NONE, DRAWN, UNDRAWN }

    private static byte[] hostile(String fixture, Field field) {
        try (PDDocument document = Loader.loadPDF(Fixtures.bytes(fixture))) {
            COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
            catalog.setItem(COSName.getPDFName("OpenAction"), script());
            COSDictionary names = catalog.getCOSDictionary(COSName.NAMES);
            if (names == null) {
                names = new COSDictionary();
                catalog.setItem(COSName.NAMES, names);
            }
            COSDictionary scripts = new COSDictionary();
            COSArray entries = new COSArray();
            entries.add(new COSString("start"));
            entries.add(script());
            scripts.setItem(COSName.NAMES, entries);
            names.setItem(COSName.JAVA_SCRIPT, scripts);

            PDPage page = document.getPage(0);
            COSDictionary pageActions = new COSDictionary();
            pageActions.setItem(COSName.O, script());
            page.getCOSObject().setItem(COSName.AA, pageActions);
            PDRectangle media = page.getMediaBox();
            COSArray annotations = page.getCOSObject().getCOSArray(COSName.ANNOTS);
            if (annotations == null) {
                annotations = new COSArray();
                page.getCOSObject().setItem(COSName.ANNOTS, annotations);
            }
            annotations.add(link(media, uri("https://example.com/phish")));
            COSDictionary launch = new COSDictionary();
            launch.setName(COSName.S, "Launch");
            launch.setString(COSName.F, "calc.exe");
            annotations.add(link(new PDRectangle(0, 0, 5, 5), launch));
            COSDictionary noted = link(new PDRectangle(5, 5, 5, 5), uri("https://example.com/"));
            COSDictionary noteActions = new COSDictionary();
            noteActions.setItem(COSName.getPDFName("E"), script());
            noted.setItem(COSName.AA, noteActions);
            annotations.add(noted);
            COSDictionary submit = new COSDictionary();
            submit.setName(COSName.S, "SubmitForm");
            submit.setString(COSName.F, "https://example.com/collect");
            annotations.add(link(new PDRectangle(10, 10, 5, 5), submit));
            if (field != Field.NONE) {
                COSDictionary widget = field(document, field == Field.DRAWN);
                annotations.add(widget);
                COSDictionary form = new COSDictionary();
                COSArray fields = new COSArray();
                fields.add(widget);
                form.setItem(COSName.FIELDS, fields);
                catalog.setItem(COSName.ACRO_FORM, form);
            }
            return save(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] save(PDDocument document) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        document.save(out);
        return out.toByteArray();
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

    private static COSDictionary link(PDRectangle place, COSDictionary action) {
        COSDictionary link = new COSDictionary();
        link.setItem(COSName.TYPE, COSName.ANNOT);
        link.setName(COSName.SUBTYPE, "Link");
        link.setItem(COSName.RECT, place.getCOSArray());
        link.setItem(COSName.A, action);
        return link;
    }

    /** A text field off the text of the page, which draws its value or leaves it to a viewer. */
    private static COSDictionary field(PDDocument document, boolean drawn)
            throws IOException {
        COSDictionary field = new COSDictionary();
        field.setItem(COSName.TYPE, COSName.ANNOT);
        field.setName(COSName.SUBTYPE, "Widget");
        field.setName(COSName.FT, "Tx");
        field.setString(COSName.T, "note");
        field.setString(COSName.V, "undrawn-value");
        field.setItem(COSName.RECT, new PDRectangle(20, 20, 40, 12).getCOSArray());
        field.setInt(COSName.F, 4);
        if (!drawn) {
            return field;
        }
        COSStream appearance = document.getDocument().createCOSStream();
        appearance.setItem(COSName.TYPE, COSName.XOBJECT);
        appearance.setItem(COSName.SUBTYPE, COSName.FORM);
        appearance.setItem(COSName.BBOX, new PDRectangle(0, 0, 40, 12).getCOSArray());
        appearance.setItem(COSName.RESOURCES, new COSDictionary());
        try (OutputStream out = appearance.createOutputStream()) {
            out.write("0 0 40 12 re S".getBytes(StandardCharsets.US_ASCII));
        }
        COSDictionary appearances = new COSDictionary();
        appearances.setItem(COSName.N, appearance);
        field.setItem(COSName.AP, appearances);
        return field;
    }
}

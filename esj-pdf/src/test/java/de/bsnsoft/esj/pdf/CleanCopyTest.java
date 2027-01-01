package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.EsjLimitException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

/** The copy of the pages without marks, which a person is shown in the place of the file. */
class CleanCopyTest {

    private static final String TITLE = "Copy of the pages, not the invoice";

    private static byte[] copy(byte[] pdf, MarkedCopy.Clean[] left) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            left[0] = MarkedCopy.clean(pdf, TITLE, PdfLimits.defaults(), out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** Returns every object of a file as text, its streams decoded. */
    static String everything(byte[] pdf) throws IOException {
        StringBuilder all = new StringBuilder();
        try (PDDocument document = Loader.loadPDF(pdf)) {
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

    static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void theCopyDoesNothingAndShowsTheSameText() throws IOException {
        byte[] pdf = ActivePdfs.hostile();
        String before = everything(pdf);
        for (String active : ActivePdfs.ACTIVE) {
            assertTrue(before.contains(active), "the file carries " + active);
        }

        MarkedCopy.Clean[] left = new MarkedCopy.Clean[1];
        byte[] copy = copy(pdf, left);

        String after = everything(copy);
        for (String active : ActivePdfs.ACTIVE) {
            assertFalse(after.contains(active), active);
        }
        assertTrue(after.contains(ActivePdfs.DRAWN), "the picture of the drawn field");
        assertFalse(after.contains(ActivePdfs.UNDRAWN), "the value the viewer would draw");
        assertEquals(1, left[0].valuesNotDrawn());
        assertEquals(text(pdf), text(copy));
        assertTrue(text(copy).contains(ActivePdfs.TEXT));
        try (PDDocument document = Loader.loadPDF(copy)) {
            assertEquals(TITLE, document.getDocumentInformation().getTitle());
            assertEquals(1, document.getNumberOfPages());
            for (PDAnnotation annotation : document.getPage(0).getAnnotations()) {
                assertEquals("Stamp", annotation.getSubtype());
                assertTrue(annotation.isReadOnly() && annotation.isLocked());
            }
            assertEquals(1, document.getPage(0).getAnnotations().size());
        }
        try (PdfContainer container = PdfContainer.open(copy)) {
            assertTrue(container.embeddedFiles().isEmpty());
            assertTrue(ActiveContent.count(container.document(), 1000).found().isEmpty());
        }
    }

    @Test
    void theCopyLooksLikeTheFile() throws IOException {
        byte[] pdf = ActivePdfs.hostileDrawn();
        MarkedCopy.Clean[] left = new MarkedCopy.Clean[1];
        byte[] copy = copy(pdf, left);
        assertEquals(0, left[0].valuesNotDrawn());
        BufferedImage before;
        BufferedImage after;
        try (PDDocument document = Loader.loadPDF(pdf)) {
            // The border a renderer draws around a link is no part of the page.
            PDFRenderer renderer = new PDFRenderer(document);
            renderer.setAnnotationsFilter(annotation -> !"Link".equals(annotation.getSubtype()));
            before = renderer.renderImageWithDPI(0, 36);
        }
        try (PDDocument document = Loader.loadPDF(copy)) {
            after = new PDFRenderer(document).renderImageWithDPI(0, 36);
        }
        assertEquals(before.getWidth(), after.getWidth());
        assertArrayEquals(before.getRGB(0, 0, before.getWidth(), before.getHeight(), null, 0,
                        before.getWidth()),
                after.getRGB(0, 0, after.getWidth(), after.getHeight(), null, 0,
                        after.getWidth()));
    }

    @Test
    void theSameFileGivesTheSameCopy() {
        byte[] pdf = ActivePdfs.hostile();
        MarkedCopy.Clean[] left = new MarkedCopy.Clean[1];
        assertArrayEquals(copy(pdf, left), copy(pdf, left));
    }

    @Test
    void aFileOverTheBoundIsNotCopied() {
        byte[] pdf = ActivePdfs.hostile();
        PdfLimits small = PdfLimits.defaults().withMaxPdfBytes(pdf.length - 1);
        assertThrows(EsjLimitException.class, () -> MarkedCopy.clean(pdf, TITLE, small,
                new ByteArrayOutputStream()));
    }

    @Test
    void theWalkCountsEveryKindAndQuotesNoScript() {
        try (PdfContainer container = PdfContainer.open(ActivePdfs.hostile())) {
            Map<ActiveContent.Kind, Long> found = ActiveContent.count(container.document(),
                    100_000).found();
            // On opening, in the name tree, on the page and on a note.
            assertEquals(4L, found.get(ActiveContent.Kind.SCRIPT));
            assertEquals(1L, found.get(ActiveContent.Kind.LAUNCH));
            assertEquals(1L, found.get(ActiveContent.Kind.SUBMIT));
            assertEquals(2L, found.get(ActiveContent.Kind.ON_OPENING));
            assertEquals(1L, found.get(ActiveContent.Kind.OTHER_LINK));
            List<ContainerFinding> findings = ContainerChecks.run(container,
                    InvoiceAttachments.locate(container));
            List<ContainerFinding> active = findings.stream()
                    .filter(finding -> finding.code().equals("PDF-ACTIVE-CONTENT")).toList();
            assertEquals(1, active.size());
            String message = active.get(0).message();
            assertEquals(de.bsnsoft.esj.validate.Severity.WARNING, active.get(0).severity());
            assertTrue(message.contains("4 scripts, 1 launch action, 1 submit action,"
                    + " 2 actions on opening, 1 link with a scheme other than http, https, mailto,"
                    + " tel or sms"), message);
            assertTrue(message.contains("PDF/A forbids it"), message);
            assertFalse(message.contains("hostile"), message);
            assertFalse(message.contains("passwd"), message);
        }
    }

    @Test
    void aPlainWebLinkIsNoActiveContent() {
        byte[] pdf = ActivePdfs.plainLinks();
        try (PdfContainer container = PdfContainer.open(pdf)) {
            assertTrue(ActiveContent.count(container.document(), 100_000).found().isEmpty());
            assertTrue(ContainerChecks.run(container, InvoiceAttachments.locate(container))
                    .stream().noneMatch(finding -> finding.code().equals("PDF-ACTIVE-CONTENT")));
        }
    }

    /** What only draws a page is not walked: a page may refer to more objects there. */
    @Test
    void theWalkLeavesOutWhatOnlyDraws() {
        try (PdfContainer container = PdfContainer.open(ActivePdfs.plainLinks())) {
            COSDictionary resources = new COSDictionary();
            COSArray many = new COSArray();
            for (int i = 0; i < 1000; i++) {
                many.add(new COSArray());
            }
            resources.setItem(COSName.getPDFName("Many"), many);
            container.document().getPage(0).getCOSObject().setItem(COSName.RESOURCES,
                    resources);
            assertTrue(ActiveContent.count(container.document(), 100).found().isEmpty());
        }
    }

    /** What an invoice carries: a move to a page on opening, and web, mail and phone links. */
    @Test
    void whatAnInvoiceCarriesIsNoActiveContent() {
        for (String type : List.of("GoTo", "GoTo3DView", "GoToDp", "Thread", "Named")) {
            COSDictionary opening = ActivePdfs.action(type, type.equals("Named") ? "NextPage"
                    : null);
            COSDictionary shown = ActivePdfs.action(type, type.equals("Named") ? "FirstPage"
                    : null);
            byte[] pdf = ActivePdfs.opening(opening, shown, "tel:+49301234567",
                    "sms:+49301234567", "www.example.org/a", "example.org", "#page=2",
                    "Mailto:billing@example.com");
            try (PdfContainer container = PdfContainer.open(pdf)) {
                ActiveContent.Result result = ActiveContent.count(container.document(), 1000);
                assertTrue(result.found().isEmpty(), type + ": " + result.found());
                assertTrue(result.complete());
                assertTrue(findings(container).isEmpty(), type);
            }
        }
    }

    @Test
    void thePrintDialogOnOpeningCounts() {
        byte[] pdf = ActivePdfs.opening(ActivePdfs.action("Named", "Print"),
                ActivePdfs.action("Named", "Print"));
        try (PdfContainer container = PdfContainer.open(pdf)) {
            assertEquals(Map.of(ActiveContent.Kind.ON_OPENING, 2L),
                    ActiveContent.count(container.document(), 1000).found());
            List<ContainerFinding> found = findings(container);
            assertEquals(1, found.size());
            assertEquals(de.bsnsoft.esj.validate.Severity.WARNING, found.get(0).severity());
        }
    }

    @Test
    void anyOtherActionOnOpeningCounts() {
        byte[] pdf = ActivePdfs.opening(ActivePdfs.action("Hide", null),
                ActivePdfs.action("Rendition", null));
        try (PdfContainer container = PdfContainer.open(pdf)) {
            assertEquals(Map.of(ActiveContent.Kind.ON_OPENING, 2L),
                    ActiveContent.count(container.document(), 1000).found());
        }
    }

    /** An action without a type ends no walk: what else the file carries is still found. */
    @Test
    void anActionWithoutATypeHidesNothing() {
        byte[] pdf = ActivePdfs.opening(new COSDictionary(), ActivePdfs.action("Hide", null),
                "ftp://example.org/a");
        try (PdfContainer container = PdfContainer.open(pdf)) {
            assertEquals(Map.of(ActiveContent.Kind.ON_OPENING, 1L,
                            ActiveContent.Kind.OTHER_LINK, 1L),
                    ActiveContent.count(container.document(), 1000).found());
            assertEquals(de.bsnsoft.esj.validate.Severity.WARNING,
                    findings(container).get(0).severity());
        }
    }

    @Test
    void aLinkWithoutASchemeCountsWhereItNamesAFile() {
        for (String file : List.of("/etc/passwd", "\\\\server\\share", "./a.pdf", "../a.pdf",
                ".\\a.exe", "..\\a.exe", "C:\\Windows\\calc.exe", "c:/x", "D:")) {
            assertEquals(ActiveContent.Kind.OTHER_FILE, ActiveContent.link(file), file);
        }
        for (String other : List.of("file:///etc/passwd", "ftp://example.org/a",
                "javascript:alert(1)", "smb://server/share")) {
            assertEquals(ActiveContent.Kind.OTHER_LINK, ActiveContent.link(other), other);
        }
        for (String plain : List.of("https://example.org", " HTTP://example.org", "tel:123",
                "SMS:123", "mailto:a@example.org", "www.example.org/a", "example.org",
                "a.pdf", "")) {
            assertEquals(null, ActiveContent.link(plain), plain);
        }
    }

    /** Links alone are information, not a warning, with the same code. */
    @Test
    void linksAloneAreInformation() {
        byte[] pdf = ActivePdfs.opening(ActivePdfs.action("GoTo", null), null,
                "ftp://example.org/a", "../other.pdf", "https://example.org");
        try (PdfContainer container = PdfContainer.open(pdf)) {
            List<ContainerFinding> found = findings(container);
            assertEquals(1, found.size());
            assertEquals(de.bsnsoft.esj.validate.Severity.INFO, found.get(0).severity());
            assertTrue(found.get(0).message().contains("1 link with a scheme other than http,"
                    + " https, mailto, tel or sms, 1 link to another file"),
                    found.get(0).message());
            assertFalse(found.get(0).message().contains("PDF/A"), found.get(0).message());
        }
    }

    /** Both together: one finding, a warning. */
    @Test
    void linksAndAnActionAreOneWarning() {
        byte[] pdf = ActivePdfs.opening(ActivePdfs.action("Named", "Print"), null,
                "ftp://example.org/a");
        try (PdfContainer container = PdfContainer.open(pdf)) {
            List<ContainerFinding> found = findings(container);
            assertEquals(1, found.size());
            assertEquals(de.bsnsoft.esj.validate.Severity.WARNING, found.get(0).severity());
            assertTrue(found.get(0).message().contains("1 action on opening, 1 link with"),
                    found.get(0).message());
        }
    }

    /** The look never refuses a file: at the bound the walk stops and says so. */
    @Test
    void theWalkStopsAtTheBoundAndSaysSo() {
        try (PdfContainer container = PdfContainer.open(ActivePdfs.hostile())) {
            assertTrue(ActiveContent.count(container.document(), 100_000).complete());
            ActiveContent.Result result = ActiveContent.count(container.document(), 5);
            assertFalse(result.complete());
            // What was found before the bound stands, and the finding says the file has more.
            ContainerFinding finding = ContainerChecks.activeContent(result, 5);
            assertEquals(result.forbidden() ? de.bsnsoft.esj.validate.Severity.WARNING
                    : de.bsnsoft.esj.validate.Severity.INFO, finding.severity());
            assertTrue(finding.message().endsWith("; the file has more than 5 objects, more"
                    + " than were looked through for this"), finding.message());
        }
    }

    @Test
    void nothingFoundBeforeTheBoundIsInformation() {
        byte[] pdf = ActivePdfs.opening(null, null, "https://example.org",
                "https://example.org/b");
        try (PdfContainer container = PdfContainer.open(pdf)) {
            ActiveContent.Result result = ActiveContent.count(container.document(), 2);
            assertFalse(result.complete());
            assertTrue(result.found().isEmpty());
            ContainerFinding finding = ContainerChecks.activeContent(result, 2);
            assertEquals(de.bsnsoft.esj.validate.Severity.INFO, finding.severity());
            assertEquals("PDF-ACTIVE-CONTENT", finding.code());
            assertTrue(finding.message().contains("more than 2 objects"), finding.message());
            assertEquals(null, ContainerChecks.activeContent(
                    ActiveContent.count(container.document(), 1000), 1000));
        }
    }

    private static List<ContainerFinding> findings(PdfContainer container) {
        return ContainerChecks.run(container, InvoiceAttachments.locate(container)).stream()
                .filter(finding -> finding.code().equals("PDF-ACTIVE-CONTENT")).toList();
    }
}

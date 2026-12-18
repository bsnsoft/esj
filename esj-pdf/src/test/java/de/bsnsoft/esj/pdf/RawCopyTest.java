package de.bsnsoft.esj.pdf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.bindings.CiiWriter;
import de.bsnsoft.esj.json.EsjWriter;
import de.bsnsoft.esj.xr.XrImporter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The streams of a file an invoice is written into: they are copied, and copying one
 * decodes nothing.
 *
 * <p>The library fetches the raw bytes of a stream with the same call whether it is about
 * to decode them or to write them out, so the two halves belong together here. A stream
 * this reader cannot decode, or will not decode so much of, passes into the hybrid as it
 * stands. The same stream of the same open container is refused as ever the moment
 * something decodes it.
 *
 * <p>Like {@link DecodeBudgetTest} this runs in {@code -Xmx256m}: the large image here
 * decodes to twice that.
 */
class RawCopyTest {

    private static final String CII = "business-cases/standard/01.01a-INVOICE_uncefact.xml";

    private static final EmbedOptions XRECHNUNG = EmbedOptions.defaults()
            .withProfile(FacturXProfile.XRECHNUNG);

    /** How much the large image decodes to: more than the heap, and than any budget here. */
    private static final long LARGE = 512L * 1024 * 1024;

    /** Bytes that are no picture of any kind, every value among them. */
    private static final byte[] ENCODED = encoded();

    /** The chains of an image that this reader does not run. */
    static Stream<COSBase> imageFilters() {
        return Stream.of(
                COSName.DCT_DECODE,
                COSName.JPX_DECODE,
                COSName.CCITTFAX_DECODE,
                COSName.JBIG2_DECODE,
                new COSArray(List.of(COSName.FLATE_DECODE, COSName.DCT_DECODE)));
    }

    @ParameterizedTest
    @MethodSource("imageFilters")
    void anImageThisReaderDoesNotDecodeGoesIntoTheHybridByteForByte(COSBase filter) {
        byte[] hybrid = FacturX.embed(PdfEdit.withImage(Pdfs.pdfa3(), ENCODED, filter),
                document(), XRECHNUNG);

        assertArrayEquals(ENCODED, rawImage(hybrid), "the bytes of the image");
        assertEquals(filter.toString(), imageFilter(hybrid).toString(), "its filter");
        assertCarriesTheInvoice(hybrid);
    }

    @ParameterizedTest
    @MethodSource("imageFilters")
    void decodingThatImageIsRefusedBeforeAndAfterItWasCopied(COSBase filter) {
        byte[] pdf = PdfEdit.withImage(Pdfs.pdfa3(), ENCODED, filter);

        try (PdfContainer container = PdfContainer.open(pdf)) {
            COSStream image = PdfEdit.image(container.document());
            assertRefusedHoweverItIsDecoded(image, "a chain this reader does not decode");

            copy(container, pdf.length);

            assertRefusedHoweverItIsDecoded(image, "a chain this reader does not decode");
        }
    }

    @Test
    void anImageThatDecodesToMoreThanTheBudgetIsCopiedWithoutBeingDecoded() {
        byte[] raw = Pdfs.deflatedZeros(LARGE);
        byte[] pdf = PdfEdit.withImage(Pdfs.pdfa3(), raw, COSName.FLATE_DECODE);

        byte[] hybrid = FacturX.embed(pdf, document(), XRECHNUNG);

        assertArrayEquals(raw, rawImage(hybrid), "the bytes of the image");
        assertCarriesTheInvoice(hybrid);
        try (PdfContainer container = PdfContainer.open(pdf)) {
            copy(container, pdf.length);
            assertRefusedHoweverItIsDecoded(PdfEdit.image(container.document()),
                    "a stream of this file decodes to more than");
        }
    }

    @Test
    void whatTheLibraryDecodesWhileItWritesIsMeasured() {
        // The filter of a stream is a reference into an object stream of half a gibibyte.
        // Writing the file resolves every reference in it, and this one is resolved by
        // decoding: a save that was exempt as a whole would let that through.
        byte[] pdf = Pdfs.indirectFilterInObjectStream(
                Pdfs.deflated("<?xml version=\"1.0\"?><a/>".getBytes(StandardCharsets.UTF_8)),
                Pdfs.deflatedZeros(LARGE));

        try (PdfContainer container = PdfContainer.open(pdf)) {
            EsjLimitException refused = assertThrows(EsjLimitException.class,
                    () -> copy(container, pdf.length));

            assertTrue(refused.getMessage().startsWith("an object stream"),
                    refused.getMessage());
        }
    }

    @Test
    void theFileIsTheOneTheLibraryWrites() throws IOException {
        // ContainerWriter stands in for PDDocument.save. A release of the library that
        // writes something else there is noticed here.
        byte[] pdf = PdfEdit.withImage(Pdfs.facturX(Conformance.instance(CII)),
                Pdfs.deflated(ENCODED), COSName.FLATE_DECODE);
        ByteArrayOutputStream library = new ByteArrayOutputStream();
        ByteArrayOutputStream written = new ByteArrayOutputStream();

        try (PDDocument document = Loader.loadPDF(pdf)) {
            document.save(library);
        }
        try (PdfContainer container = PdfContainer.open(pdf)) {
            ContainerWriter.save(container.document(), container.budget(), pdf.length, written);
        }

        assertArrayEquals(library.toByteArray(), written.toByteArray());
    }

    @Test
    void aCopyNamesOneStreamAndEndsWithIt() {
        DecodeBudget budget = new DecodeBudget(64, 64);
        COSStream one = new COSStream();

        assertFalse(budget.copying(null), "no copy is no copy of an unnamed stream");
        budget.beginCopy(one);
        assertTrue(budget.copying(one));
        assertFalse(budget.copying(new COSStream()), "every other stream is measured");
        assertFalse(budget.copying(null));
        budget.endCopy();
        assertFalse(budget.copying(one));
    }

    @Test
    void streamsThatLieInsideOneAnotherAreNotCopiedOutOfProportionToTheFile() {
        // Sixty-four streams that share one megabyte: 64 MB of copies out of 1 MB of file.
        // The file opens and reads like any other, since nothing has to decode them.
        byte[] pdf = Pdfs.overlappingStreams(64, 1 << 20);
        assertTrue(pdf.length < 2 << 20, "the file is hardly longer than one of them");
        assertDoesNotThrow(() -> PdfContainer.open(pdf).close());

        PdfFormatException refused = assertThrows(PdfFormatException.class,
                () -> FacturX.embed(pdf, document(), XRECHNUNG));

        assertTrue(refused.getMessage().contains("the streams of this file overlap"),
                refused.getMessage());
    }

    @Test
    void theSameFileWithOneStreamIsCopied() {
        assertCarriesTheInvoice(FacturX.embed(Pdfs.overlappingStreams(1, 1 << 20), document(),
                XRECHNUNG));
    }

    /** Writes an open container out, which is what the embedding does at its end. */
    private static void copy(PdfContainer container, int fileBytes) {
        try {
            ContainerWriter.save(container.document(), container.budget(), fileBytes,
                    OutputStream.nullOutputStream());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Asks for the content of a stream in each way the library offers. */
    private static void assertRefusedHoweverItIsDecoded(COSStream stream, String phrase) {
        assertRefused(() -> stream.createInputStream().close(), phrase);
        assertRefused(() -> stream.createView().close(), phrase);
        assertRefused(() -> new PDStream(stream)
                .createInputStream(List.of(COSName.DCT_DECODE.getName())).close(), phrase);
        // The first step of all three on its own: nothing has said that this is a copy.
        assertRefused(() -> stream.createRawInputStream().readAllBytes(), phrase);
    }

    private static void assertRefused(Executable decode, String phrase) {
        EsjLimitException refused = assertThrows(EsjLimitException.class, decode);

        assertTrue(refused.getMessage().contains(phrase), refused.getMessage());
    }

    private static void assertCarriesTheInvoice(byte[] hybrid) {
        byte[] expected = EsjWriter.canonical()
                .toBytes(new XrImporter().read(CiiWriter.write(document())).document());
        assertArrayEquals(expected,
                EsjWriter.canonical().toBytes(PdfInvoiceImporter.importPdf(hybrid).document()),
                "the invoice that went in");
    }

    private static byte[] rawImage(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return PdfEdit.image(document).createRawInputStream().readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static COSBase imageFilter(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return PdfEdit.image(document).getFilters();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static SemanticDocument document() {
        return new XrImporter().read(Conformance.instance(CII)).document();
    }

    private static byte[] encoded() {
        byte[] bytes = new byte[100_000];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (i * 31 + i / 256);
        }
        return bytes;
    }
}

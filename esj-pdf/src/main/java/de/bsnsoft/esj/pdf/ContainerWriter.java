package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdfwriter.COSStandardOutputStream;
import org.apache.pdfbox.pdfwriter.COSWriter;
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Writes an open container back into a file, and copies its streams without decoding them.
 *
 * <p>This is the library's own writer with one thing added. A stream of a parsed file is
 * read through a view that takes every read for the beginning of a decode, measures what
 * the stream decodes to and refuses a filter chain this reader does not run (see
 * {@link BoundedPdfParser}). A writer decodes nothing: it copies the encoded bytes, so a
 * JPEG passes through it as a JPEG, whatever raster it declares. It is also the one place
 * that knows this, since the library fetches the raw bytes for a copy and for a decode with
 * the same call. So the writer names the stream to the {@link DecodeBudget} for as long as
 * it copies it.
 *
 * <p>The dictionary of the stream is written before that and outside of it. Writing one may
 * resolve an indirect reference, and that may decode an object stream, which is measured
 * like every other time.
 *
 * <p>Nothing is encrypted here. A container this module holds open carries no encryption
 * dictionary, and none is put into it.
 */
final class ContainerWriter extends COSWriter {

    private final DecodeBudget budget;

    private ContainerWriter(OutputStream out, DecodeBudget budget) {
        super(out, CompressParameters.DEFAULT_COMPRESSION);
        this.budget = budget;
    }

    /**
     * Writes a document the way {@link PDDocument#save(OutputStream)} writes it, byte for
     * byte, with this writer in the place of the library's.
     *
     * <p>What that method does besides is to subset the fonts a program embedded into the
     * document, and this module embeds none.
     *
     * @param pdf       the document of an open container
     * @param budget    the budget of that container
     * @param fileBytes how many bytes the file had that it was opened from
     * @param out       where the file goes
     * @throws IOException        if the file could not be written
     * @throws PdfFormatException if the streams of the file overlap
     * @throws EsjLimitException  if the objects of the document refer to each other in more ways
     *                            than the writer could follow, or than there is memory for
     */
    static void save(PDDocument pdf, DecodeBudget budget, long fileBytes, OutputStream out)
            throws IOException {
        WriterWalk.require(pdf);
        // The objects go into object streams, which only a cross-reference stream can find.
        pdf.getDocument().setIsXRefStream(true);
        budget.beginSave(fileBytes);
        new ContainerWriter(out, budget).write(pdf);
    }

    @Override
    public void visitFromStream(COSStream stream) throws IOException {
        visitFromDictionary(stream);
        COSStandardOutputStream out = getStandardOutput();
        out.write(STREAM);
        out.writeCRLF();
        if (stream.hasData()) {
            copy(stream, out);
        }
        out.writeCRLF();
        out.write(ENDSTREAM);
        out.writeEOL();
    }

    /** Copies the raw bytes of a stream, with the budget told that they are not decoded. */
    private void copy(COSStream stream, OutputStream out) throws IOException {
        budget.beginCopy(stream);
        try (InputStream raw = stream.createRawInputStream()) {
            raw.transferTo(out);
        } finally {
            budget.endCopy();
        }
    }
}

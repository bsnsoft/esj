package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.common.PDStream;

/**
 * Decodes the streams a page check reads: the content of pages, forms and annotations, and
 * the maps of fonts. Nothing else of a file is ever decoded for a page check — no image, no
 * font program, no colour profile.
 */
final class PageStreams {

    /**
     * The largest content stream that is read, in decoded bytes. The page of an invoice
     * takes a few dozen kilobytes; what is larger is a drawing.
     */
    static final int MAX_CONTENT = 4 * 1024 * 1024;

    /** The largest map of a font that is read, in decoded bytes. */
    static final int MAX_FONT_MAP = 1024 * 1024;

    private final DecodeBudget container;
    private final PageBudget budget;

    PageStreams(DecodeBudget container, PageBudget budget) {
        this.container = container;
        this.budget = budget;
    }

    /**
     * Decodes a stream up to a bound.
     *
     * @param stream the stream
     * @param cap    how many decoded bytes to take at most
     * @return the content and whether there was more, or {@code null} where the stream
     *         cannot be decoded
     */
    AttachmentContent decode(COSStream stream, int cap) {
        int bound = (int) Math.min(cap, budget.contentLeft());
        if (bound == 0) {
            // Nothing is left to decode with, and the next byte is one too many.
            budget.content(1);
        }
        budget.room(0);
        AttachmentContent content;
        try {
            content = BoundedStream.decode(new PDStream(stream), bound, bound,
                    "maxContentBytes", "a stream of a page", container);
        } catch (PdfException e) {
            budget.content(0);
            return null;
        } catch (EsjLimitException e) {
            if (container.remaining() == 0 || budget.outOfRoom()) {
                throw e;
            }
            // One stream past a bound of its own: a stage of a filter chain, or a row of a
            // predictor. The stream is not read; the pages beside it are.
            budget.content(bound);
            return null;
        }
        budget.content(content.length());
        return content;
    }
}

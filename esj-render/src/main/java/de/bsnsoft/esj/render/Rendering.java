package de.bsnsoft.esj.render;

import java.util.List;

/**
 * A rendered PDF together with what of the document is not on its pages.
 *
 * <p>{@link PdfRenderer#renderWithReport(de.bsnsoft.esj.SemanticDocument, RenderOptions)}
 * returns one. A caller that must not lose a value unnoticed reads {@link #notPrinted()} and
 * decides: print everything with {@link FurtherDetails#ALL}, or accept the list.
 */
public final class Rendering {

    private final byte[] pdf;
    private final List<NotPrinted> notPrinted;

    Rendering(byte[] pdf, List<NotPrinted> notPrinted) {
        this.pdf = pdf;
        this.notPrinted = List.copyOf(notPrinted);
    }

    /**
     * Returns the PDF.
     *
     * @return the bytes of the file; the array is the caller's and is not copied
     */
    public byte[] pdf() {
        return pdf;
    }

    /**
     * Returns the values of the document that stand nowhere on the pages.
     *
     * <p>A value the page says in another way is not listed. A code counts as printed where
     * its name stands in its place, and the VAT category {@code S} where its rate does; a
     * price base quantity of one counts as printed with the unit price; an attachment counts
     * as printed with its file name, its media type and its size. The {@code extensions} object
     * of a document holds data of applications and no values of the invoice: no layout prints
     * it, and it is not listed.
     *
     * <p>The generic layout, and the letter with {@link FurtherDetails#ALL}, print every
     * value, and the list is empty.
     *
     * @return the values, in canonical path order
     */
    public List<NotPrinted> notPrinted() {
        return notPrinted;
    }
}

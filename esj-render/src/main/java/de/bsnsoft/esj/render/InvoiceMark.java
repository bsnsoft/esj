package de.bsnsoft.esj.render;

/**
 * How the mark of a hybrid invoice is drawn: a small page symbol and the words
 * <i>EN 16931:2017 via ESJ</i> at the right end of the title row of the first page.
 *
 * <p>The mark says that the PDF carries the invoice as structured data to EN 16931, and
 * which tool wrote the pages. It is a statement of the sender about the file — no
 * certificate, and not the result of a check by anybody. It is therefore drawn only where
 * the caller says that the pages go into a hybrid file
 * ({@link RenderOptions#withHybrid(boolean)}), whatever this says.
 *
 * <p>The year is the one of the edition the document names. The words are the same in every
 * language.
 *
 * <p>The mark is a link to {@code https://github.com/bsnsoft/esj}. The address is fixed, a
 * reader follows it only by clicking, and nothing is fetched when the file is opened. Who
 * wants no link leaves out the mark.
 */
public enum InvoiceMark {

    /**
     * The template decides, through its {@code mark} member; where there is no template or
     * it says nothing, the mark is drawn {@link #FRAMED}.
     */
    TEMPLATE,

    /**
     * In a frame with rounded corners on a white ground, the symbol in white on a filled
     * field at its left end.
     */
    FRAMED,

    /** Without a frame and without a ground: the symbol, and the words on the line of the title. */
    PLAIN,

    /** Left out, whatever the template says. */
    OMIT
}

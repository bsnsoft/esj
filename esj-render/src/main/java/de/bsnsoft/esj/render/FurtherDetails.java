package de.bsnsoft.esj.render;

/**
 * What the letter layout does with the values it has no place of its own for.
 *
 * <p>A letter that leaves values out says which ones: {@link Rendering#notPrinted()}. The
 * generic layout prints every value of the document whatever this says.
 */
public enum FurtherDetails {

    /**
     * The template decides, through its {@code letter.furtherDetails} member; where there is
     * no template or it says nothing, they are left out as {@link #NONE} says.
     */
    TEMPLATE,

    /**
     * The letter has no closing section. What it leaves out is a closed list of terms, which
     * {@code docs/letter-layout.md} prints with a reason each. A value that has no place and
     * is not on that list — a term of an extension, for instance — is still printed, under
     * <i>Further details</i>.
     */
    NONE,

    /**
     * The letter closes with the section <i>Further details</i>: every code whose name the
     * page shows, and every value without a place of its own, with its label and its
     * semantic path. Every value of the document is then on a page.
     */
    ALL
}

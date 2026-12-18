package de.bsnsoft.esj.render;

/**
 * Whether the letter layout writes a code of the document beside the name it prints for it.
 *
 * <p>The letter writes <i>Stück</i> where the document says {@code H87}. The generic layout
 * prints the codes themselves whatever this says.
 */
public enum Codes {

    /**
     * The template decides, through its {@code letter.codes} member; where there is no
     * template or it says nothing, the codes are {@link #HIDDEN}.
     */
    TEMPLATE,

    /**
     * The name stands alone. With {@link FurtherDetails#ALL} every code is listed once in
     * the closing section.
     */
    HIDDEN,

    /**
     * The code stands beside the name, small and muted: under the unit and under the VAT
     * rate in a table, in parentheses everywhere else.
     */
    SHOWN
}

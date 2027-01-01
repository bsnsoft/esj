package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.Preview;
import java.util.List;
import java.util.Objects;

/**
 * What a page names in the place of a value of the invoice, where it is not the value.
 *
 * <p>A page is not read for values, and this is no exception to it: a reading is kept only
 * where the page itself says what it means, with a word for the value right before it or a
 * column head right above it, or where it is the value of the invoice with more joined to it.
 * Where a page leaves any doubt, there is no reading.
 *
 * @param value the value in the form of the invoice: a date as {@code 2026-05-15}, an invoice
 *              number as the page writes it, without spaces
 * @param text  the text as the page prints it, with a space wherever the page leaves a gap
 * @param page  the number of the page, counted from one
 * @param boxes where it stands: one box, or one for every line it is spread over
 */
@Preview
public record PageReading(String value, String text, int page, List<PageBox> boxes) {

    /**
     * Checks that no member is {@code null} and copies the list.
     *
     * @param value the value in the form of the invoice
     * @param text  the text as the page prints it
     * @param page  the number of the page, counted from one
     * @param boxes where it stands
     * @throws NullPointerException if a member is {@code null}
     */
    public PageReading {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(text, "text");
        boxes = List.copyOf(Objects.requireNonNull(boxes, "boxes"));
    }
}

package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.Preview;
import java.util.List;
import java.util.Objects;

/**
 * One place where a value of the invoice stands on a page.
 *
 * @param page  the number of the page, counted from one
 * @param boxes where it stands: one box, or one for every line and every cell of a table the
 *              value is spread over
 * @param text  the text as the page prints it, with a space wherever the page leaves a gap
 */
@Preview
public record PageOccurrence(int page, List<PageBox> boxes, String text) {

    /**
     * Checks that no member is {@code null} and copies the list.
     *
     * @param page  the number of the page, counted from one
     * @param boxes where the value stands
     * @param text  the text as the page prints it
     * @throws NullPointerException if a member is {@code null}
     */
    public PageOccurrence {
        boxes = List.copyOf(Objects.requireNonNull(boxes, "boxes"));
        Objects.requireNonNull(text, "text");
    }
}

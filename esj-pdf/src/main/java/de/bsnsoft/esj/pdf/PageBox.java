package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.Preview;

/**
 * A rectangle on a page of a PDF, in the default user space of that page: points, counted
 * from the origin the page itself has, before a viewer turns the page or cuts it to its crop
 * box.
 *
 * @param left   the left side
 * @param bottom the lower side
 * @param right  the right side
 * @param top    the upper side
 */
@Preview
public record PageBox(double left, double bottom, double right, double top) {
}

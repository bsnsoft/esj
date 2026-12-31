package de.bsnsoft.esj.pdf;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;

/**
 * The pages of a file a page check reads: from the front and from the back, up to a bound.
 *
 * <p>The number and the date of an invoice stand on its first page and the totals on one of
 * its last, so a document longer than the bound is read from both ends. The walk takes
 * every node of the page tree once, so a tree that loops costs what one that does not
 * costs, and it visits a bounded number of them.
 */
final class PageTree {

    /** The paper a page has that states none (PDF 32000-1 asks for the entry). */
    private static final double[] DEFAULT_BOX = {0, 0, 612, 792};

    private static final COSName USER_UNIT = COSName.getPDFName("UserUnit");

    private final List<Page> pages;
    private final int count;
    private final boolean complete;

    private PageTree(List<Page> pages, int count, boolean complete) {
        this.pages = pages;
        this.count = count;
        this.complete = complete;
    }

    /**
     * One page.
     *
     * @param number     its number, counted from one
     * @param dictionary the page object
     * @param resources  its resources, its own or inherited, or {@code null}
     * @param media      the paper, as left, bottom, right and top
     * @param crop       the part of it a viewer shows
     * @param rotation   by how many degrees a viewer turns the page, clockwise
     * @param unit       how many points one unit of the page is
     */
    record Page(int number, COSDictionary dictionary, COSDictionary resources, double[] media,
                double[] crop, int rotation, double unit) {
    }

    /** What a node of the tree hands down to its children. */
    private record Node(COSDictionary dictionary, COSDictionary resources, COSArray media,
                        COSArray crop, Integer rotation) {
    }

    /**
     * Walks the page tree of a document.
     *
     * @param catalog    the document catalog
     * @param most       how many pages to return
     * @param maxVisited how many nodes and entries of the tree to visit at most
     * @param budget     the budget of the check
     * @return the pages, in the order of the document
     */
    static PageTree of(COSDictionary catalog, int most, long maxVisited, PageBudget budget) {
        List<Page> front = new ArrayList<>();
        Deque<Page> back = new ArrayDeque<>();
        int first = (most + 1) / 2;
        int last = most - first;
        int count = 0;
        long visited = 0;
        COSDictionary root = catalog.getCOSDictionary(COSName.PAGES);
        Deque<Node> pending = new ArrayDeque<>();
        Set<COSDictionary> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        if (root != null) {
            pending.push(new Node(root, null, null, null, null));
        }
        while (!pending.isEmpty()) {
            Node above = pending.pop();
            COSDictionary dictionary = above.dictionary();
            if (!seen.add(dictionary)) {
                continue;
            }
            budget.step();
            if (++visited > maxVisited) {
                return new PageTree(joined(front, back), count, false);
            }
            Node node = inherit(above);
            COSArray kids = dictionary.getCOSArray(COSName.KIDS);
            if (kids != null || COSName.PAGES.equals(dictionary.getCOSName(COSName.TYPE))) {
                // Pushed last to first, so that the first child is taken first.
                for (int i = kids == null ? -1 : kids.size() - 1; i >= 0; i--) {
                    budget.step();
                    if (++visited > maxVisited) {
                        return new PageTree(joined(front, back), count, false);
                    }
                    if (kids.getObject(i) instanceof COSDictionary kid) {
                        pending.push(new Node(kid, node.resources(), node.media(), node.crop(),
                                node.rotation()));
                    }
                }
                continue;
            }
            count++;
            if (front.size() < first) {
                front.add(page(count, node));
            } else if (last > 0) {
                if (back.size() == last) {
                    back.removeFirst();
                }
                back.addLast(page(count, node));
            }
        }
        return new PageTree(joined(front, back), count, true);
    }

    /** Returns the pages to read, in the order of the document. */
    List<Page> pages() {
        return pages;
    }

    /** Returns how many pages the document has, as far as the tree was walked. */
    int count() {
        return count;
    }

    /** Tells whether these are all pages of the document. */
    boolean complete() {
        return complete && pages.size() == count;
    }

    private static List<Page> joined(List<Page> front, Deque<Page> back) {
        List<Page> all = new ArrayList<>(front);
        all.addAll(back);
        return all;
    }

    private static Node inherit(Node above) {
        COSDictionary dictionary = above.dictionary();
        COSDictionary resources = dictionary.getCOSDictionary(COSName.RESOURCES);
        COSArray media = dictionary.getCOSArray(COSName.MEDIA_BOX);
        COSArray crop = dictionary.getCOSArray(COSName.CROP_BOX);
        Integer rotation = dictionary.getDictionaryObject(COSName.ROTATE)
                instanceof COSNumber number ? Integer.valueOf(number.intValue()) : null;
        return new Node(dictionary, resources != null ? resources : above.resources(),
                media != null ? media : above.media(), crop != null ? crop : above.crop(),
                rotation != null ? rotation : above.rotation());
    }

    private static Page page(int number, Node node) {
        double[] media = box(node.media());
        if (media == null) {
            media = DEFAULT_BOX.clone();
        }
        double[] crop = box(node.crop());
        if (crop == null) {
            crop = media.clone();
        } else {
            crop[0] = Math.max(crop[0], media[0]);
            crop[1] = Math.max(crop[1], media[1]);
            crop[2] = Math.min(crop[2], media[2]);
            crop[3] = Math.min(crop[3], media[3]);
            if (crop[0] >= crop[2] || crop[1] >= crop[3]) {
                crop = media.clone();
            }
        }
        int rotation = node.rotation() == null ? 0 : Math.floorMod(node.rotation(), 360);
        double unit = node.dictionary().getDictionaryObject(USER_UNIT) instanceof COSNumber stated
                ? stated.floatValue() : 1;
        return new Page(number, node.dictionary(), node.resources(), media, crop,
                rotation % 90 == 0 ? rotation : 0,
                unit > 0 && unit < Double.POSITIVE_INFINITY ? unit : 1);
    }

    /** Returns a rectangle with its corners in order, or {@code null} for none. */
    static double[] box(COSArray array) {
        double[] box = sides(array);
        return box != null && box[0] < box[2] && box[1] < box[3] ? box : null;
    }

    /**
     * Returns the sides of a rectangle that may have no extent, or {@code null} where the
     * array is not four numbers.
     */
    static double[] sides(COSArray array) {
        if (array == null || array.size() < 4) {
            return null;
        }
        double[] sides = new double[4];
        for (int i = 0; i < 4; i++) {
            if (!(array.getObject(i) instanceof COSNumber number)
                    || !Float.isFinite(number.floatValue())) {
                return null;
            }
            sides[i] = number.floatValue();
        }
        return new double[] {Math.min(sides[0], sides[2]), Math.min(sides[1], sides[3]),
            Math.max(sides[0], sides[2]), Math.max(sides[1], sides[3])};
    }
}

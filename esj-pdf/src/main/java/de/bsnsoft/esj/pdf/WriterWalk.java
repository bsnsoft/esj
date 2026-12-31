package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.EsjLimitException.Bound;
import de.bsnsoft.esj.internal.HeapRoom;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Counts the steps the writer of the library takes to collect the objects of a document,
 * without taking them.
 *
 * <p>That writer goes through a document level by level and lists every reference of a level,
 * the same object once for each way that leads to it. An object leaves the list for good only
 * with the next level. So thirty objects that each name the next one twice are a list of a
 * thousand million, from a file of three kilobytes. An honest document has a font that every
 * page names, and a few steps for each of its objects.
 *
 * <p>The count here holds every object of a level once, with the number of ways to it, so it
 * takes as long as there are objects and references. It is never lower than what the writer
 * does: an object counts as collected from the next level on, where the writer may leave it
 * out sooner.
 */
final class WriterWalk {

    /**
     * The most steps a document may take, which are a few seconds. A standard of 130 pages with
     * its outline takes some 400,000, an invoice some thousand.
     */
    static final long MAX_STEPS = 20_000_000;

    /** What one step takes on the heap at most. */
    static final long STEP_BYTES = 64;

    /** From how many steps on the heap is looked at: below, they are lost in everything else. */
    private static final long FEW_STEPS = 500_000;

    private WriterWalk() {
        throw new AssertionError("no instances");
    }

    /**
     * Makes sure that a document can be written.
     *
     * @param pdf the document
     * @throws EsjLimitException if it takes more than {@value #MAX_STEPS} steps, or more memory
     *                           than there is
     */
    static void require(PDDocument pdf) {
        long steps = steps(pdf);
        if (steps > FEW_STEPS) {
            new HeapRoom("writing the PDF").require(steps * STEP_BYTES);
        }
    }

    /**
     * Counts the steps for a document.
     *
     * @param pdf the document
     * @return the steps, at least one for every reference that is followed
     * @throws EsjLimitException if there are more than {@value #MAX_STEPS}
     */
    static long steps(PDDocument pdf) {
        COSDictionary trailer = pdf.getDocument().getTrailer();
        Set<COSBase> collected = Collections.newSetFromMap(new IdentityHashMap<>());
        Map<COSBase, Long> level = new IdentityHashMap<>();
        for (COSName root : List.of(COSName.ROOT, COSName.INFO)) {
            COSDictionary dictionary = trailer.getCOSDictionary(root);
            if (dictionary != null) {
                level.put(dictionary, 1L);
            }
        }
        long steps = 0;
        while (!level.isEmpty()) {
            Map<COSBase, Long> next = new IdentityHashMap<>();
            for (Map.Entry<COSBase, Long> entry : level.entrySet()) {
                for (COSBase child : children(entry.getKey())) {
                    COSBase object = child instanceof COSObject reference
                            ? reference.getObject() : child;
                    boolean followed = child instanceof COSObject
                            ? object != null && !collected.contains(object)
                            : object instanceof COSArray || object instanceof COSDictionary
                                    && !collected.contains(object);
                    if (!followed) {
                        continue;
                    }
                    steps += entry.getValue();
                    if (steps > MAX_STEPS) {
                        throw new EsjLimitException("the objects of the file refer to each other"
                                + " in more than " + MAX_STEPS + " ways, the number this tool"
                                + " follows to write a PDF",
                                new Bound("maxWriterSteps", MAX_STEPS, "steps"));
                    }
                    next.merge(object, entry.getValue(), Long::sum);
                }
            }
            collected.addAll(level.keySet());
            level = next;
        }
        return steps;
    }

    private static Collection<COSBase> children(COSBase object) {
        if (object instanceof COSArray array) {
            return array.toList().stream().filter(child -> child != null)
                    .<COSBase>map(child -> child).toList();
        }
        return object instanceof COSDictionary dictionary
                ? dictionary.getValues() : List.of();
    }
}

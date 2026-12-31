package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.internal.HeapRoom;
import java.util.ArrayList;
import java.util.List;

/**
 * One budget of decoded bytes for one container.
 *
 * <p>A PDF stream is compressed, and the ratio is chosen by whoever wrote the file. Some
 * of those streams are decoded by the library rather than by this module: the object
 * streams that hold the objects of a file, and the cross-reference streams that find
 * them. They are decoded while the file is being opened, before this module has seen an
 * attachment or anything else, and the library decodes them into a buffer of its own that
 * grows until the stream ends. A few hundred kilobytes therefore end the process, at any
 * heap, unless something counts the bytes as they are produced.
 *
 * <p>This counts them. Every stream the library is about to decode passes through a view
 * of this module first (see {@code BoundedPdfParser}), which measures the stream against
 * what is left of the budget before the library decodes it. A stream that would take the
 * budget past its bound raises {@link EsjLimitException}, which is a statement about this
 * reader's configuration and never a verdict on the file.
 *
 * <p>The budget is suspended for the one stream this module is decoding itself — an
 * attachment, the XMP packet — because that decode is bounded where it stands, by
 * {@link BoundedStream} and the bounds of {@link PdfLimits} that belong to it, and what
 * it produced is charged afterwards, so that one container has one number for everything
 * that was decoded out of it. The suspension names that stream and no other: a suspension
 * that named the container would leave every other stream of the file unmeasured for as
 * long as this module was busy, and a dictionary entry written as an indirect reference
 * is enough to reach one from inside that window.
 *
 * <p>A stream that is copied is not decoded, and the budget says so too. Writing a file
 * back copies the bytes of every stream as they stand: the JPEG of a letterhead, which no
 * decoder of this reader runs, or a photograph that inflates to more than the budget. The
 * writer names the one stream it is copying (see {@code ContainerWriter}) and the budget
 * neither measures it nor charges what it would decode to. What a copy costs is its raw
 * bytes, and those have a bound of their own: see {@link #beginSave(long)}.
 *
 * <p>The second number here is the objects an object stream declares. The bytes of such a
 * stream bound the bytes it decodes to and nothing else: three million empty strings are
 * a few dozen bytes each once the library has built them, and well inside a byte budget
 * that a file of thirteen megabytes can afford. The count is read from {@code /N} of the
 * stream dictionary, which is already in hand at the moment of the measurement.
 *
 * <p>Instances are not safe to share between threads, and neither is the container that
 * holds one.
 */
final class DecodeBudget {

    /**
     * How many bytes of the heap the library's objects take for one byte of the file, at
     * most. Arrays in arrays are the worst: two brackets make 136 bytes of objects, and more
     * in the native executable, whose references are twice as long.
     */
    private static final long MOST_PER_BYTE = 160;

    private final long limit;
    private final long objectLimit;
    private final HeapRoom heap;
    private final List<Object> suspended = new ArrayList<>(2);
    private Object copied;
    private long copiable;
    private long spent;
    private long objects;

    /**
     * Creates a budget.
     *
     * @param limit       how many decoded bytes one container may produce
     * @param objectLimit how many objects the object streams of one container may declare
     *                    together
     */
    DecodeBudget(long limit, long objectLimit) {
        this(limit, objectLimit, null);
    }

    /**
     * Creates a budget for a step the run can do without, which looks at the heap as well.
     *
     * @param limit       how many decoded bytes one container may produce
     * @param objectLimit how many objects the object streams of one container may declare
     *                    together
     * @param heap        what looks for room for the objects the library builds, or
     *                    {@code null} for none
     */
    DecodeBudget(long limit, long objectLimit, HeapRoom heap) {
        this.limit = limit;
        this.objectLimit = objectLimit;
        this.heap = heap;
    }

    /** Tells whether the heap is looked at before the library builds objects. */
    boolean watchesHeap() {
        return heap != null;
    }

    /**
     * Makes sure that there is room for the objects the library is about to build, where
     * the heap is looked at.
     *
     * @param bytes how many bytes of the file it builds them from
     * @throws EsjLimitException if there is none
     */
    void room(long bytes) {
        if (heap != null) {
            heap.require(bytes * MOST_PER_BYTE);
        }
    }

    /**
     * Makes sure that there is room for bytes that are held as they are, where the heap is
     * looked at.
     *
     * @param bytes how many bytes are about to be taken
     * @throws EsjLimitException if there is none
     */
    void hold(long bytes) {
        if (heap != null) {
            heap.require(bytes);
        }
    }

    /** Returns how many decoded bytes are still within the bound. */
    long remaining() {
        return Math.max(0L, limit - spent);
    }

    /**
     * Tells whether this module is decoding exactly this stream at the moment.
     *
     * @param stream the stream a measurement is about
     * @return {@code true} where the suspension names it
     */
    boolean suspendedFor(Object stream) {
        for (Object held : suspended) {
            if (held == stream) {
                return true;
            }
        }
        return false;
    }

    /**
     * Stops the budget from measuring one stream, which this module is about to decode
     * itself.
     *
     * @param stream the stream, named by identity
     */
    void suspend(Object stream) {
        suspended.add(stream);
    }

    /**
     * Ends what {@link #suspend(Object)} began.
     *
     * @param stream the stream that was named
     */
    void resume(Object stream) {
        for (int i = suspended.size() - 1; i >= 0; i--) {
            if (suspended.get(i) == stream) {
                suspended.remove(i);
                return;
            }
        }
    }

    /**
     * Begins a save of the container, which copies every stream of the file at most once.
     *
     * <p>The streams of a file lie beside one another, so one save copies at most as many
     * raw bytes as the file has, and the bound on the file is the bound on the copy. It is
     * counted all the same, because a file can be written so that its streams overlap: the
     * length of each reaches past the objects behind it to one {@code endstream} they all
     * share. A few megabytes of such a file would copy into hundreds of gigabytes.
     *
     * @param fileBytes how many bytes the file has
     */
    void beginSave(long fileBytes) {
        copiable = fileBytes;
    }

    /**
     * Names the one stream whose raw bytes are being copied, from here to
     * {@link #endCopy()}.
     *
     * <p>Between the two calls the stream is read and not decoded, and that is for the
     * caller to see to: nothing may happen there but the copy.
     *
     * @param stream the stream, named by identity
     */
    void beginCopy(Object stream) {
        copied = stream;
    }

    /** Ends what {@link #beginCopy(Object)} began. */
    void endCopy() {
        copied = null;
    }

    /**
     * Tells whether the raw bytes of exactly this stream are being copied at the moment.
     *
     * @param stream the stream a read is about, or {@code null} where it is not known yet
     * @return {@code true} where the copy names it
     */
    boolean copying(Object stream) {
        return copied != null && copied == stream;
    }

    /**
     * Charges raw bytes copied out of the file against what one save may copy.
     *
     * @param bytes how many bytes were read
     * @throws PdfFormatException if the streams of the file overlap, which is the one way
     *                            they can hold more bytes than the file does
     */
    void spendCopied(long bytes) {
        if (bytes > copiable) {
            throw new PdfFormatException("the streams of this file overlap: copying each of"
                    + " them once takes more bytes than the file has");
        }
        copiable -= bytes;
    }

    /**
     * Charges decoded bytes against the budget.
     *
     * @param bytes how many bytes were produced
     * @param what  what to call the stream in a message
     * @throws EsjLimitException if the budget is spent
     */
    void spend(long bytes, String what) {
        if (bytes <= 0) {
            return;
        }
        if (bytes > limit - spent) {
            throw past(what);
        }
        spent += bytes;
    }

    /**
     * Charges the objects an object stream declares against the budget.
     *
     * @param declared what {@code /N} of the stream dictionary says
     * @param what     what to call the stream in a message
     * @throws EsjLimitException if the container declares more objects than the bound
     */
    void spendObjects(long declared, String what) {
        if (declared <= 0) {
            return;
        }
        if (declared > objectLimit - objects) {
            throw new EsjLimitException(what + " declares " + declared + " objects, and the"
                    + " object streams of one container declare at most " + objectLimit
                    + " objects together for this reader",
                    new EsjLimitException.Bound("maxObjectStreamObjects", objectLimit,
                            "objects"));
        }
        objects += declared;
    }

    /**
     * Returns the refusal for a stream that decodes past what is left of the budget.
     *
     * <p>The wording names the bound and the switch that moves it, and it is the same
     * sentence whether the bound was met while the file was being opened or afterwards,
     * because the budget is one number for the whole container.
     *
     * @param what what to call the stream in the message
     * @return the exception to throw
     */
    EsjLimitException past(String what) {
        return new EsjLimitException(what + " decodes to more than the " + limit
                + " bytes this reader decodes while it opens a PDF, counting every stream"
                + " the library reads out of the file and every stream this reader"
                + " decodes itself",
                new EsjLimitException.Bound("maxDecodedBytes", limit, "bytes"));
    }

    /**
     * Returns the refusal for a stream the library is about to decode and this reader
     * cannot measure.
     *
     * <p>Handing it over unmeasured would be a hole the size of whatever the chain
     * expands to, so it is refused instead. Nothing is lost by that: the structural
     * streams of a container of an electronic invoice are deflated, and a chain outside
     * the list this reader runs is not one a producer of such a file writes.
     *
     * @param what what to call the stream in the message
     * @return the exception to throw
     */
    EsjLimitException unmeasurable(String what) {
        return new EsjLimitException(what + " is filtered with a chain this reader does not"
                + " decode, so what it decodes to cannot be bounded and the file was not"
                + " opened; the structural streams of a container of an electronic invoice"
                + " are deflated");
    }
}

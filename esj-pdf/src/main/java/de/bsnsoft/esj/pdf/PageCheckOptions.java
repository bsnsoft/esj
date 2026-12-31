package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.Preview;
import java.time.Duration;
import java.util.Objects;

/**
 * What a page check is willing to spend on one file.
 *
 * <p>A page is a program written by whoever made the file, so its reader has bounds of its
 * own beside the bounds of the container. Reaching one of them ends the reading and is no
 * failure: what was found until then is found, what was not is reported as not compared.
 * The defaults read an invoice of a hundred pages in full, in a fraction of the time they
 * allow.
 *
 * <p>Instances are immutable; every {@code with} method returns new options.
 */
@Preview
public final class PageCheckOptions {

    /** How many pages are read by default, half of them from the front. */
    private static final int DEFAULT_MAX_PAGES = 100;

    /** A page of small print holds ten thousand characters. */
    private static final long DEFAULT_MAX_GLYPHS = 1_000_000L;

    /** A page takes a few thousand operators, and one with a drawing a hundred thousand. */
    private static final long DEFAULT_MAX_OPERATORS = 5_000_000L;

    /** Half of what the container may decode while it is opened. */
    private static final long DEFAULT_MAX_CONTENT_BYTES = 32L * 1024L * 1024L;

    /** The clock behind the other bounds, for a machine that is slow. */
    private static final Duration DEFAULT_MAX_DURATION = Duration.ofSeconds(5);

    private static final int DEFAULT_MAX_OCCURRENCES = 20;

    private static final PageCheckOptions DEFAULTS = new PageCheckOptions(PdfLimits.defaults(),
            DEFAULT_MAX_PAGES, DEFAULT_MAX_GLYPHS, DEFAULT_MAX_OPERATORS,
            DEFAULT_MAX_CONTENT_BYTES, DEFAULT_MAX_DURATION, DEFAULT_MAX_OCCURRENCES);

    private final PdfLimits limits;
    private final int maxPages;
    private final long maxGlyphs;
    private final long maxOperators;
    private final long maxContentBytes;
    private final Duration maxDuration;
    private final int maxOccurrences;

    private PageCheckOptions(PdfLimits limits, int maxPages, long maxGlyphs, long maxOperators,
                             long maxContentBytes, Duration maxDuration, int maxOccurrences) {
        this.limits = Objects.requireNonNull(limits, "limits");
        this.maxPages = (int) positive(maxPages, "maxPages");
        this.maxGlyphs = positive(maxGlyphs, "maxGlyphs");
        this.maxOperators = positive(maxOperators, "maxOperators");
        this.maxContentBytes = positive(maxContentBytes, "maxContentBytes");
        this.maxDuration = Objects.requireNonNull(maxDuration, "maxDuration");
        positive(maxDuration.isNegative() ? -1 : maxDuration.toMillis(), "maxDuration");
        this.maxOccurrences = (int) positive(maxOccurrences, "maxOccurrences");
    }

    private static long positive(long value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " has to be positive");
        }
        return value;
    }

    /**
     * Returns the defaults: the default limits of the container, 100 pages, a million
     * characters, five million operators, 32 MiB of decoded page content, five seconds, and
     * 20 places kept for each value.
     *
     * @return the defaults
     */
    public static PageCheckOptions defaults() {
        return DEFAULTS;
    }

    /**
     * Returns these options with other limits for opening the file. The file is opened once
     * more for the check, with a budget of its own, and
     * {@link PdfLimits#maxDecodedBytes()} is what that opening and the pages together may
     * decode.
     *
     * @param value the limits
     * @return the options
     * @throws NullPointerException if the argument is {@code null}
     */
    public PageCheckOptions withLimits(PdfLimits value) {
        return new PageCheckOptions(value, maxPages, maxGlyphs, maxOperators, maxContentBytes,
                maxDuration, maxOccurrences);
    }

    /**
     * Returns these options with another number of pages to read. A longer document is read
     * from the front and from the back, half of the pages each.
     *
     * @param value the number of pages
     * @return the options
     * @throws IllegalArgumentException if the number is not positive
     */
    public PageCheckOptions withMaxPages(int value) {
        return new PageCheckOptions(limits, value, maxGlyphs, maxOperators, maxContentBytes,
                maxDuration, maxOccurrences);
    }

    /**
     * Returns these options with another number of characters to read.
     *
     * @param value the number of characters on all pages together
     * @return the options
     * @throws IllegalArgumentException if the number is not positive
     */
    public PageCheckOptions withMaxGlyphs(long value) {
        return new PageCheckOptions(limits, maxPages, value, maxOperators, maxContentBytes,
                maxDuration, maxOccurrences);
    }

    /**
     * Returns these options with another number of operators to run.
     *
     * @param value the number of operators on all pages together
     * @return the options
     * @throws IllegalArgumentException if the number is not positive
     */
    public PageCheckOptions withMaxOperators(long value) {
        return new PageCheckOptions(limits, maxPages, maxGlyphs, value, maxContentBytes,
                maxDuration, maxOccurrences);
    }

    /**
     * Returns these options with another bound on what the pages, the forms on them and the
     * maps of their fonts decode to.
     *
     * @param value the number of bytes, for all pages together
     * @return the options
     * @throws IllegalArgumentException if the number is not positive
     */
    public PageCheckOptions withMaxContentBytes(long value) {
        return new PageCheckOptions(limits, maxPages, maxGlyphs, maxOperators, value,
                maxDuration, maxOccurrences);
    }

    /**
     * Returns these options with another bound on the time. The other bounds are reached at
     * the same place of a file on every machine; this one is not.
     *
     * @param value how long the check may take, at least a millisecond
     * @return the options
     * @throws IllegalArgumentException if the duration is not positive
     * @throws NullPointerException     if the argument is {@code null}
     */
    public PageCheckOptions withMaxDuration(Duration value) {
        return new PageCheckOptions(limits, maxPages, maxGlyphs, maxOperators, maxContentBytes,
                value, maxOccurrences);
    }

    /**
     * Returns these options with another number of places to keep for each value.
     *
     * @param value the number of places
     * @return the options
     * @throws IllegalArgumentException if the number is not positive
     */
    public PageCheckOptions withMaxOccurrences(int value) {
        return new PageCheckOptions(limits, maxPages, maxGlyphs, maxOperators, maxContentBytes,
                maxDuration, value);
    }

    /**
     * Returns the limits the file is opened with.
     *
     * @return the limits
     */
    public PdfLimits limits() {
        return limits;
    }

    /**
     * Returns how many pages are read.
     *
     * @return the number of pages
     */
    public int maxPages() {
        return maxPages;
    }

    /**
     * Returns how many characters are read on all pages together.
     *
     * @return the number of characters
     */
    public long maxGlyphs() {
        return maxGlyphs;
    }

    /**
     * Returns how many operators are run on all pages together.
     *
     * @return the number of operators
     */
    public long maxOperators() {
        return maxOperators;
    }

    /**
     * Returns how many bytes the content of the pages may decode to.
     *
     * @return the number of bytes
     */
    public long maxContentBytes() {
        return maxContentBytes;
    }

    /**
     * Returns how long the check may take.
     *
     * @return the duration
     */
    public Duration maxDuration() {
        return maxDuration;
    }

    /**
     * Returns how many places are kept for each value.
     *
     * @return the number of places
     */
    public int maxOccurrences() {
        return maxOccurrences;
    }
}

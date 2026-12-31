package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.internal.HeapRoom;
import de.bsnsoft.esj.pdf.MarkedCopy;
import de.bsnsoft.esj.pdf.PageCheck;
import de.bsnsoft.esj.pdf.PageCheckOptions;
import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.pdf.PageChecks;
import de.bsnsoft.esj.pdf.PageFinding;
import de.bsnsoft.esj.pdf.PdfException;
import de.bsnsoft.esj.pdf.PdfLimits;
import de.bsnsoft.esj.validate.Severity;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The step of a run that compares the invoice of a PDF with the text of its pages.
 *
 * <p>It is the one step that cannot fail a run. What it finds is a remark to a person and
 * weighs nothing for a verdict or an exit code, so whatever stops it — a bound, the clock, a
 * file the library cannot read, a defect of the check itself — ends in a report that says
 * the values were not compared, and the run goes on with everything it reached.
 *
 * <p>The clock is its own. The check looks at it in its loops and stops by itself; the
 * {@link Deadline} around it is for the part it cannot look into, the parser of the file.
 * Both stay below half of what is left of {@code --max-runtime}, because the report and the
 * page a caller asked for are still to be written.
 */
final class PageCheckStep {

    /** How long the whole step may take, the parser included. */
    private static final Duration LONGEST = Duration.ofSeconds(10);

    private PageCheckStep() {
        throw new AssertionError("no instances");
    }

    /**
     * Compares an invoice with the pages of the file it came out of.
     *
     * @param pdf      the bytes of the file
     * @param name     the name of the file in messages of this run
     * @param invoice  the invoice
     * @param limits   the bounds the container of the file was read within
     * @param deadline what is left of the time the command was given
     * @return what the comparison came to
     */
    static PageCheckReport run(byte[] pdf, String name, SemanticDocument invoice,
                               PdfLimits limits, Deadline deadline) {
        try {
            Duration step = step(deadline, name);
            PageCheckOptions defaults = PageCheckOptions.defaults().withLimits(limits);
            Duration own = step.dividedBy(2);
            PageCheckOptions options = own.compareTo(defaults.maxDuration()) < 0
                    ? defaults.withMaxDuration(own) : defaults;
            return Deadline.of(step).within(name + ": comparing the pages",
                    () -> PageChecks.run(pdf, invoice, options));
        } catch (CliException outOfTime) {
            return notCompared(PageCheck.Reason.BOUND, "the time of this check had gone by");
        } catch (RuntimeException | StackOverflowError | OutOfMemoryError e) {
            return notCompared(PageCheck.Reason.FAILED, null);
        }
    }

    /**
     * Compares the invoice of an input with the pages it came with, where it came with any.
     *
     * @param input    the bytes that were handed over
     * @param loaded   the input, read
     * @param console  the console, for the bounds of this run
     * @param deadline what is left of the time the command was given
     * @return what the comparison came to; empty for an input that is no PDF, and for one
     *         whose invoice could not be read
     */
    static Optional<PageCheckReport> over(Input input, Loaded loaded, Console console,
                                          Deadline deadline) {
        if (loaded.container().isEmpty() || loaded.document().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(run(input.bytes(), input.name(), loaded.document().orElseThrow(),
                console.options().bounds().pdfLimits(), deadline));
    }

    /**
     * Returns the marked copy of the pages, within a clock of its own as the comparison is.
     *
     * @param pdf      the bytes of the file
     * @param name     the name of the file in messages of this run
     * @param report   what the comparison came to
     * @param title    the title of the copy
     * @param limits   the bounds the container of the file was read within
     * @param deadline what is left of the time the command was given
     * @return the bytes of the copy
     * @throws CliException with {@link ExitCode#OUTPUT} where none could be made: a bound,
     *                      the clock, a file the library cannot write again
     */
    static byte[] marked(byte[] pdf, String name, PageCheckReport report, String title,
                         PdfLimits limits, Deadline deadline) {
        String refusal = "no marked copy of " + name + " was written: ";
        try {
            return Deadline.of(step(deadline, name)).within(name, () -> {
                Kept copy = new Kept(pdf.length);
                MarkedCopy.write(pdf, report, title, limits, copy);
                return copy.toByteArray();
            });
        } catch (CliException outOfTime) {
            throw CliException.output(refusal + "the time a copy may take had gone by",
                    outOfTime);
        } catch (EsjLimitException | PdfException e) {
            throw CliException.output(refusal + e.getMessage(), e);
        } catch (RuntimeException | StackOverflowError | OutOfMemoryError e) {
            throw CliException.output(refusal + "the pages could not be copied", e);
        }
    }

    /**
     * The copy in memory, which looks for room there before it takes any: for the buffer, for
     * a larger one beside it, and for the bytes that are handed over at the end.
     */
    private static final class Kept extends ByteArrayOutputStream {

        private final HeapRoom heap;

        private Kept(int length) {
            this(length, new HeapRoom("a copy of the pages"));
        }

        private Kept(int length, HeapRoom heap) {
            super(roomFor(length, heap));
            this.heap = heap;
        }

        private static int roomFor(int length, HeapRoom heap) {
            heap.require(2L * length);
            return length;
        }

        @Override
        public synchronized void write(int value) {
            grow(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            grow(length);
            super.write(bytes, offset, length);
        }

        private void grow(int length) {
            if (length > buf.length - count) {
                heap.require(4L * buf.length + 2L * length);
            }
        }
    }

    /** Returns how long a step may take: at most half of what is left, and never long. */
    private static Duration step(Deadline deadline, String name) {
        Duration half = deadline.half(name).total();
        return half.compareTo(LONGEST) < 0 ? half : LONGEST;
    }

    private static PageCheckReport notCompared(PageCheck.Reason reason, String detail) {
        Optional<String> words = Optional.ofNullable(detail);
        return new PageCheckReport(PageCheckReport.Status.NOT_COMPARED, Optional.of(reason),
                words, 0, 0, List.of(), List.of(new PageFinding(PageFinding.NOT_COMPARED,
                        Severity.INFO, Optional.empty(), "the values were not compared with"
                                + " the pages: " + words.orElse(reason.description()))));
    }
}

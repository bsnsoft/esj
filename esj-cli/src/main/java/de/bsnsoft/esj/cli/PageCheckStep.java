package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.check.internal.CheckException;
import de.bsnsoft.esj.check.internal.Deadline;
import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.Loaded;
import de.bsnsoft.esj.check.internal.PageStep;
import de.bsnsoft.esj.internal.HeapRoom;
import de.bsnsoft.esj.pdf.MarkedCopy;
import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.pdf.PdfException;
import de.bsnsoft.esj.pdf.PdfLimits;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Function;

/**
 * What this tool does with the comparison of an invoice with its pages besides running it,
 * which {@link PageStep} does: it writes the report down as a rehearsal before a line of the
 * run is out, draws files from it, and writes the marked copy of the pages.
 */
final class PageCheckStep {

    private PageCheckStep() {
        throw new AssertionError("no instances");
    }

    /**
     * Writes a report down as this tool writes it, as lines, as JSON and as the outcome of a
     * report, where nobody reads it.
     *
     * @param report  what the comparison came to
     * @param invoice the invoice that was compared
     */
    public static void rehearse(PageCheckReport report, SemanticDocument invoice) {
        PageLines.rehearse(report);
        Outcome.pages(report, invoice);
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
        return PageStep.run(pdf, name, invoice, limits, deadline, PageCheckStep::rehearse);
    }

    /**
     * Runs a comparison for as long as the step may take; see {@link PageStep#within}.
     *
     * @param name  the name of the file in messages of this run
     * @param step  how long the comparison may take
     * @param check the comparison
     * @return what the comparison came to
     */
    static PageCheckReport within(String name, Duration step, Callable<PageCheckReport> check) {
        return PageStep.within(name, step, check);
    }

    /**
     * Returns a report that this tool can write; see {@link PageStep#writable}.
     *
     * @param report  what the comparison came to
     * @param invoice the invoice that was compared
     * @return the report, or the one that says the values were not compared
     */
    static PageCheckReport writable(PageCheckReport report, SemanticDocument invoice) {
        return PageStep.writable(report, invoice, PageCheckStep::rehearse);
    }

    /**
     * Compares the invoice of an input with the pages it came with; see {@link PageStep#over}.
     *
     * @param input    the bytes that were handed over
     * @param loaded   the input, read
     * @param console  the streams of this run, for its bounds
     * @param deadline what is left of the time the command was given
     * @return what the comparison came to, where there was something to compare
     */
    static Optional<PageCheckReport> over(Input input, Loaded loaded, Console console,
                                          Deadline deadline) {
        return PageStep.over(input, loaded, console, deadline);
    }

    /**
     * Draws a file that says what the comparison came to, and where that fails, once more
     * without it: the file is about the invoice.
     *
     * @param pages  what the comparison came to
     * @param drawer what draws the file from it
     * @param <T>    the file
     * @return the file
     */
    static <T> T written(Optional<PageCheckReport> pages,
                         Function<Optional<PageCheckReport>, T> drawer) {
        try {
            return drawer.apply(pages);
        } catch (EsjLimitException | CheckException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            if (pages.isEmpty()) {
                throw e;
            }
            return drawer.apply(Optional.of(PageStep.failed()));
        }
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
            return Deadline.of(PageStep.step(deadline, name)).within(name, () -> {
                Kept copy = new Kept(pdf.length);
                MarkedCopy.write(pdf, report, title, limits, copy);
                return copy.toByteArray();
            });
        } catch (CheckException outOfTime) {
            throw CliException.output(refusal + "the time a copy may take had gone by",
                    outOfTime);
        } catch (EsjLimitException | PdfException e) {
            throw CliException.output(refusal + e.getMessage(), e);
        } catch (RuntimeException | StackOverflowError | OutOfMemoryError e) {
            throw CliException.output(refusal + "the pages could not be copied", e);
        }
    }

    /**
     * A copy of the pages without marks, and what it leaves out.
     *
     * @param bytes          the copy
     * @param valuesNotDrawn whether it leaves out values the file leaves to the viewer to draw
     */
    record Clean(byte[] bytes, boolean valuesNotDrawn) {
    }

    /**
     * Returns the copy of the pages without marks, within a clock of its own as the marked
     * copy is: what a person is shown in the place of the file, which may act in a viewer.
     *
     * @param pdf      the bytes of the file
     * @param name     the name of the file in messages of this run
     * @param title    the title of the copy
     * @param limits   the bounds the container of the file was read within
     * @param deadline what is left of the time the command was given
     * @return the copy
     * @throws CliException with {@link ExitCode#OUTPUT} where none could be made
     */
    static Clean clean(byte[] pdf, String name, String title, PdfLimits limits,
                       Deadline deadline) {
        String refusal = "no copy of the pages of " + name + " was written: ";
        try {
            return Deadline.of(PageStep.step(deadline, name)).within(name, () -> {
                Kept copy = new Kept(pdf.length);
                MarkedCopy.Clean left = MarkedCopy.clean(pdf, title, limits, copy);
                return new Clean(copy.toByteArray(), left.valuesNotDrawn() > 0);
            });
        } catch (CheckException outOfTime) {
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
}

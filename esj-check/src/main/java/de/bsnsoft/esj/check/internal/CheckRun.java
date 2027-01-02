package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.validate.ValidationLayer;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The complete check of one input, in the order {@code esj validate} runs it: the packs are
 * read, the input is read into the semantic model, the engines run over it, and the values
 * of the invoice are looked for on the pages of the PDF it came out of.
 *
 * <p>The command line and {@link de.bsnsoft.esj.check.InvoiceCheck} both run it, so that the
 * two give one answer. A caller reads the packs once with {@link #prepare} and then loads and
 * checks as many inputs as it likes; the steps between loading and checking are the
 * caller's, because the command line prints what the importer said there.
 */
public final class CheckRun {

    /**
     * What a caller decides about a run.
     *
     * @param from          the {@code --from} token, or {@code null}
     * @param extensions    the extension registries to load
     * @param via           the {@code --via} token
     * @param noSyntax      whether the official artefacts are left out
     * @param schemaOnly    whether the official artefacts run their schema alone
     * @param asPublished   whether every finding of an artefact keeps the level it was
     *                      published with
     * @param businessRules whether the native rules run
     * @param layer         the highest structural layer to run
     * @param pack          the {@code --pack} argument, or {@code null}
     * @param packs         the {@code --packs} directories
     * @param pageCheck     whether the values are looked for on the pages of a PDF
     */
    public record Settings(String from,
                           Extensions extensions,
                           String via,
                           boolean noSyntax,
                           boolean schemaOnly,
                           boolean asPublished,
                           boolean businessRules,
                           ValidationLayer layer,
                           String pack,
                           List<String> packs,
                           boolean pageCheck) {

        /**
         * Copies the list of directories.
         *
         * @param from          the {@code --from} token, or {@code null}
         * @param extensions    the extension registries to load
         * @param via           the {@code --via} token
         * @param noSyntax      whether the official artefacts are left out
         * @param schemaOnly    whether the official artefacts run their schema alone
         * @param asPublished   whether every finding keeps its published level
         * @param businessRules whether the native rules run
         * @param layer         the highest structural layer to run
         * @param pack          the {@code --pack} argument, or {@code null}
         * @param packs         the {@code --packs} directories
         * @param pageCheck     whether the values are looked for on the pages of a PDF
         */
        public Settings {
            Objects.requireNonNull(extensions, "extensions");
            Objects.requireNonNull(via, "via");
            Objects.requireNonNull(layer, "layer");
            packs = List.copyOf(packs);
        }
    }

    /**
     * What a check found.
     *
     * @param loaded the document, read strictly
     * @param syntax what the syntax engine did with the XML
     * @param report what every engine found, with the comparison with the pages
     */
    public record Result(Loaded loaded, SyntaxCheck syntax, Validation.Report report) {
    }

    private final Context context;
    private final Settings settings;
    private final PackChoice chosen;
    private final ValidationRun run;

    private CheckRun(Context context, Settings settings, PackChoice chosen) {
        this.context = context;
        this.settings = settings;
        this.chosen = chosen;
        this.run = new ValidationRun(context, settings.from(), settings.extensions(),
                settings.via(), settings.noSyntax(), settings.businessRules(), settings.layer());
    }

    /**
     * Reads the packs a run chooses among.
     *
     * @param context  the streams and the environment of the run
     * @param settings what the caller decided
     * @param deadline what is left of the time of the run
     * @return the prepared run
     * @throws CheckException if a directory or a pack cannot be read
     */
    public static CheckRun prepare(Context context, Settings settings, Deadline deadline) {
        PackChoice chosen = deadline.within("reading the validation packs",
                () -> PackChoice.of(settings.pack(), settings.packs(), context))
                .with(settings.asPublished(), settings.schemaOnly());
        return new CheckRun(context, settings, chosen);
    }

    /**
     * Returns the same run for another context, with the packs it already read.
     *
     * @param other the streams and the environment of the next check
     * @return the run
     */
    public CheckRun in(Context other) {
        return new CheckRun(other, settings, chosen);
    }

    /**
     * Returns the packs this run chooses among.
     *
     * @return the pack choice
     */
    public PackChoice chosen() {
        return chosen;
    }

    /**
     * Reads an input into the semantic model the way a validation reads it.
     *
     * @param input    the input
     * @param deadline what is left of the time of the run
     * @return the document
     */
    public Loaded load(Input input, Deadline deadline) {
        return run.load(input, deadline);
    }

    /**
     * Runs the engines over a document that was read, then compares the pages.
     *
     * @param input    the input
     * @param loaded   the document, read by {@link #load}
     * @param pdfa     the PDF/A validation of the container, run after the syntax engine
     * @param deadline what is left of the time of the run
     * @return what every engine found
     */
    public Result check(Input input, Loaded loaded, Supplier<Optional<Verapdf.Result>> pdfa,
                        Deadline deadline) {
        ValidationRun.Result checked = run.check(input, loaded, chosen, pdfa, deadline);
        Validation.Report report = checked.report();
        if (settings.pageCheck()) {
            Optional<PageCheckReport> pages = PageStep.over(input, loaded, context, deadline);
            report = report.withPageChecks(pages);
        }
        return new Result(checked.loaded(), checked.syntax(), report);
    }
}

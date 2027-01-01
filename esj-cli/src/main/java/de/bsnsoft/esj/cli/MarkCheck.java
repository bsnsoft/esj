package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.bindings.WriteNote;
import de.bsnsoft.esj.bindings.WriteResult;
import de.bsnsoft.esj.check.internal.CheckException;
import de.bsnsoft.esj.check.internal.Deadline;
import de.bsnsoft.esj.check.internal.Extensions;
import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.PackChoice;
import de.bsnsoft.esj.check.internal.RuleCheck;
import de.bsnsoft.esj.check.internal.Validation;
import de.bsnsoft.esj.check.internal.ValidationRun;
import de.bsnsoft.esj.pdf.EmbedOptions;
import de.bsnsoft.esj.validate.ValidationLayer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Whether the pages of a hybrid invoice may carry the mark that says so.
 *
 * <p>The mark tells a reader of the paper that the file carries the invoice as structured
 * data to EN 16931. It is drawn only where that holds for the file this run writes: the cross
 * industry invoice that is about to be attached says everything the document says, and
 * {@code esj validate} calls it {@code VALID}. {@code esj render --embed} therefore writes
 * that invoice before it draws the pages, and weighs it with the same code as
 * {@code esj validate}: the schema, the Schematron of the profile it names, the structural
 * layers and the native rules. A term its registry keeps out of every syntax is no loss.
 *
 * <p>Nothing else of the run depends on the answer. The invoice is embedded either way and
 * the exit code does not change, which is why the check has a clock of its own: half of the
 * time that is left. A check that reaches a limit of the run costs the mark and not the
 * rendering.
 */
final class MarkCheck {

    /** How many codes or paths the warning names before it counts them. */
    private static final int NAMED = 5;

    private static final String MORE = "; esj validate over the written file says more";

    private static final String CUT_SHORT = "was not checked to the end within the limits of"
            + " this run" + MORE;

    private MarkCheck() {
        throw new AssertionError("no instances");
    }

    /**
     * Weighs the invoice that is about to be attached.
     *
     * @param document   the document
     * @param container  the options it is embedded with
     * @param extensions the extension registries this run loaded
     * @param console    the streams and the bounds of this run
     * @param deadline   what is left of the time this run was given
     * @return why the mark is left out, as the sentence of a warning; empty where the pages
     *         may carry it
     * @throws CliException where the invoice cannot be written, which the embedding would
     *                      have ended with as well
     */
    static Optional<String> refusal(SemanticDocument document,
                                    EmbedOptions container,
                                    Extensions extensions,
                                    Console console,
                                    Deadline deadline) {
        WriteResult attached = Embedding.attachment(document, container);
        if (!attached.report().isFaithful()) {
            // A loss without a path is the extensions object, which is no value of the model.
            List<String> lost = attached.report().losses().stream().map(WriteNote::path)
                    .map(path -> path.isEmpty() ? "extensions" : path).distinct().toList();
            return leftOut("does not carry all of the document; left behind: " + named(lost));
        }
        Validation.Report report;
        try {
            report = judged(new Input("the attached invoice", attached.xml()), extensions,
                    console, deadline.half("checking the attached invoice"));
        } catch (CheckException e) {
            return leftOut(ExitCode.of(e) == ExitCode.LIMIT ? CUT_SHORT
                    : "could not be checked: " + e.getMessage());
        }
        if (report.limit().isPresent()) {
            return leftOut(CUT_SHORT);
        }
        return switch (report.status()) {
            case VALID -> Optional.empty();
            case INVALID -> leftOut("is not valid: " + named(fatal(report)) + MORE);
            case INDETERMINATE -> leftOut("could not be checked completely ("
                    + report.coverage().describe() + ")" + MORE);
        };
    }

    /** Runs {@code esj validate} with its defaults over the XML. */
    private static Validation.Report judged(Input input, Extensions extensions,
                                            Console console, Deadline deadline) {
        ValidationRun run = new ValidationRun(console, null, extensions, null, false, true,
                ValidationLayer.L3);
        PackChoice packs = deadline.within("reading the validation packs",
                () -> PackChoice.of(null, List.of(), console));
        return run.check(input, run.load(input, deadline), packs, Optional::empty, deadline)
                .report();
    }

    private static Optional<String> leftOut(String reason) {
        return Optional.of("the mark of a hybrid invoice was left out, because the attached"
                + " invoice " + reason);
    }

    /** Returns the codes of what makes an invoice invalid, each once. */
    private static List<String> fatal(Validation.Report report) {
        Set<String> codes = new LinkedHashSet<>();
        report.syntaxFindings().forEach(finding -> codes.add(finding.code()));
        report.errors().forEach(finding -> codes.add(finding.code().code()));
        report.ruleCheck().findings().stream().filter(RuleCheck.Levelled::fatal)
                .forEach(levelled -> codes.add(levelled.finding().code()));
        report.syntaxCheck().report().ifPresent(artefacts ->
                artefacts.fatal().forEach(finding -> codes.add(finding.code())));
        return List.copyOf(codes);
    }

    /** Returns the first few of a list, and how many more there are. */
    private static String named(List<String> all) {
        return all.size() <= NAMED ? String.join(", ", all)
                : String.join(", ", all.subList(0, NAMED)) + " and "
                        + (all.size() - NAMED) + " more";
    }
}

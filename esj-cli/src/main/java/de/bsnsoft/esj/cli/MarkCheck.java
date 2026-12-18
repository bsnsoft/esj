package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.validate.ValidationLayer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Whether the pages of a hybrid invoice may carry the mark that says so.
 *
 * <p>The mark tells a reader of the paper that the file carries the invoice as structured
 * data to EN 16931. A run that embeds a document the standard refuses would print a
 * statement that is not true, so {@code esj render --embed} weighs the document before it
 * lets the renderer draw it: the structural layers and the native business rules, as
 * {@code esj validate} runs them and through the same code. The XML Schema and the
 * Schematron of the syntax are not part of it. They cost more than the rendering does, and
 * the mark claims no check by them — {@code esj validate} of the written file runs them.
 *
 * <p>The rules are counted at the levels the profile has for a cross industry invoice,
 * whatever syntax the document arrived in, because that is the syntax that is attached: a
 * mark on a file {@code esj validate} then calls invalid over one of these rules is the
 * mistake this check is there to prevent. {@link LevelShift} is the same fact for the
 * person at the terminal.
 *
 * <p>Nothing else of the run depends on the answer. The invoice is embedded either way and
 * the exit code does not change.
 */
final class MarkCheck {

    /** How many findings the warning names before it counts them. */
    private static final int NAMED = 5;

    private MarkCheck() {
        throw new AssertionError("no instances");
    }

    /**
     * Weighs a document that is about to be embedded.
     *
     * @param loaded     the document, as the command read it
     * @param packs      the packs whose level tables the rules are counted by
     * @param extensions the extension registries this run loaded
     * @return why the mark is left out, as the sentence of a warning; empty where the pages
     *         may carry it
     */
    static Optional<String> refusal(Loaded loaded, PackChoice packs, Extensions extensions) {
        Validation.RuleRequest rules = Validation.RuleRequest.pack(packs);
        Validation.Report report = Validation.run(loaded,
                SyntaxCheck.notRun(SyntaxCheck.NOT_INSPECTED),
                Validation.WrittenRequest.notRun(Options.VIA_CII,
                        Coverage.Cause.NOT_RUN_BY_THIS_COMMAND, WrittenCheck.NOT_INSPECTED),
                (document, blocked, extension, arrived) ->
                        rules.evaluate(document, blocked, extension, InputSyntax.CII),
                ValidationLayer.L3, extensions);
        Set<String> fatal = new LinkedHashSet<>();
        report.errors().forEach(finding -> fatal.add(finding.code().code()));
        report.ruleCheck().findings().stream().filter(RuleCheck.Levelled::fatal)
                .forEach(levelled -> fatal.add(levelled.finding().code()));
        if (!fatal.isEmpty()) {
            return Optional.of("the mark of a hybrid invoice was left out, because the"
                    + " document has fatal findings: " + named(List.copyOf(fatal))
                    + "; esj validate says what they are");
        }
        if (!report.ruleCheck().checked()) {
            // Nothing was found because nothing was asked: a path of an extension this run
            // loaded no registry for keeps the rules from running at all.
            return Optional.of("the mark of a hybrid invoice was left out, because the"
                    + " business rules could not be run over the document"
                    + report.l2().notEvaluatedCause()
                            .map(cause -> " (" + cause.token() + ")").orElse("")
                    + "; esj validate says what is missing");
        }
        return Optional.empty();
    }

    /** Returns the first few codes, and how many more there are. */
    private static String named(List<String> codes) {
        return codes.size() <= NAMED ? String.join(", ", codes)
                : String.join(", ", codes.subList(0, NAMED)) + " and "
                        + (codes.size() - NAMED) + " more";
    }
}

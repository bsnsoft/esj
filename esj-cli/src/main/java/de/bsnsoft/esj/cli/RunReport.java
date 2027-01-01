package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.check.internal.Answers;
import de.bsnsoft.esj.check.internal.Deadline;
import de.bsnsoft.esj.check.internal.Editions;
import de.bsnsoft.esj.check.internal.Extensions;
import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.Loaded;
import de.bsnsoft.esj.check.internal.Validation;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.internal.ReportOptions;
import de.bsnsoft.esj.render.internal.ReportRenderer;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * The report of one validation, drawn from what the validation found: the file
 * {@code esj validate --report} writes and {@code esj view --report} shows beside the page.
 */
final class RunReport {

    private RunReport() {
        throw new AssertionError("no instances");
    }

    /**
     * Draws the report of a validation, in the form a person keeps.
     *
     * <p>A path is an address relative to an edition, so the pages of the invoice are drawn
     * with the registry of the edition the document itself names. Where this build carries
     * none, the report is the check table and the findings alone: the identity row and the
     * reason of the verdict already name the edition.
     *
     * @param pdf        whether the report is a PDF rather than an HTML page
     * @param input      the input
     * @param loaded     the document, as the validation read it
     * @param validation what every engine found
     * @param extensions the extension registries this run loaded
     * @param deadline   what is left of the time the command was given
     * @param options    the language of the report, whether the invoice is in it, the
     *                   moment and the paper
     * @return the bytes of the report
     * @throws CliException with {@link ExitCode#LIMIT} where the deadline passed while it was
     *                      being drawn, or where a PDF report reached its bound on pages
     */
    static byte[] report(boolean pdf,
                         Input input,
                         Loaded loaded,
                         Validation.Report validation,
                         Extensions extensions,
                         Deadline deadline,
                         ReportOptions options) {
        return report(pdf, input, loaded, validation, Optional.empty(), extensions, deadline,
                options);
    }

    /**
     * Draws the report of a validation with what the check of the signature found, where the
     * run was asked for one.
     *
     * @param pdf        whether the report is a PDF rather than an HTML page
     * @param input      the input
     * @param loaded     the document, as the validation read it
     * @param validation what every engine found
     * @param signature  what the check of the signature found, empty where it was not asked for
     * @param extensions the extension registries this run loaded
     * @param deadline   what is left of the time the command was given
     * @param options    the language of the report, whether the invoice is in it, the
     *                   moment and the paper
     * @return the bytes of the report
     * @throws CliException as the method without a signature says
     */
    static byte[] report(boolean pdf,
                         Input input,
                         Loaded loaded,
                         Validation.Report validation,
                         Optional<SignatureOutcome> signature,
                         Extensions extensions,
                         Deadline deadline,
                         ReportOptions options) {
        Optional<SemanticDocument> built = loaded.document();
        Registry registry = built.flatMap(judged -> Editions.forDocument(judged, extensions))
                .orElseGet(() -> Validation.registry(extensions));
        ReportRenderer renderer = new ReportRenderer(registry);
        SemanticDocument document = built
                .filter(judged -> registry.describes(judged.semanticModel()))
                .orElse(null);
        try {
            return deadline.within(input.name() + ": writing the report",
                    () -> PageCheckStep.written(validation.pageChecks(), checks -> {
                        Validation.Report checked = validation.withPageChecks(checks);
                        ValidationOutcome judged = Outcome.answered(
                                Outcome.of(input, loaded, checked),
                                Answers.of(checked, loaded.document(),
                                        signature.map(SignatureOutcome::result)));
                        ValidationOutcome outcome = signature
                                .map(found -> Outcome.with(judged, found.block()))
                                .orElse(judged);
                        return pdf
                                ? renderer.pdf(outcome, document, options)
                                : renderer.html(outcome, document, options)
                                        .getBytes(StandardCharsets.UTF_8);
                    }));
        } catch (EsjLimitException e) {
            throw ValidateCommand.reportPagesReached(e, options.rendering().maxPages());
        }
    }
}

package de.bsnsoft.esj.check;

import de.bsnsoft.esj.EsjFormatException;
import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.check.internal.Bound;
import de.bsnsoft.esj.check.internal.Bounds;
import de.bsnsoft.esj.check.internal.CheckException;
import de.bsnsoft.esj.check.internal.CheckRun;
import de.bsnsoft.esj.check.internal.Deadline;
import de.bsnsoft.esj.check.internal.Extensions;
import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.InputSyntax;
import de.bsnsoft.esj.check.internal.LimitRefusal;
import de.bsnsoft.esj.check.internal.Loaded;
import de.bsnsoft.esj.check.internal.Quiet;
import de.bsnsoft.esj.check.internal.SignatureStep;
import de.bsnsoft.esj.sign.SignatureResult;
import de.bsnsoft.esj.validate.ValidationLayer;
import de.bsnsoft.esj.xml.XmlEncodingException;
import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * The complete check of an invoice, as {@code esj validate} runs it.
 *
 * <pre>{@code
 * InvoiceCheck check = InvoiceCheck.with(CheckOptions.defaults());
 * CheckResult result = check.check(Files.readAllBytes(Path.of("invoice.pdf")));
 * if (result.verdict().orElse(null) == ValidationStatus.VALID) {
 *     ...
 * }
 * }</pre>
 *
 * <p>The packs are read once, when the check is made; an instance is immutable, and safe to
 * share between threads and to use for as many inputs as the caller likes.
 *
 * <p>The check runs inside the bounds and the time limit of its options, and a bound it
 * meets is answered in the result rather than thrown. It still runs in the process of the
 * caller: for input from strangers, {@code docs/deployment.md} recommends the command line in
 * a process of its own, with a hard heap limit.
 */
@Preview
public final class InvoiceCheck {

    /** The name the messages give the bytes, which come without one. */
    private static final String NAME = "the input";

    /**
     * The bound on the pages of a rendering, which the bounds carry for the commands that
     * render. A check renders nothing, so it never applies.
     */
    private static final int NO_RENDERING = 1;

    /** The syntax an ESJ document is written to for the official artefacts, as --via cii. */
    private static final String VIA = "cii";

    private final CheckOptions options;
    private final Bounds bounds;
    private final CheckRun run;

    private InvoiceCheck(CheckOptions options, Bounds bounds, CheckRun run) {
        this.options = options;
        this.bounds = bounds;
        this.run = run;
    }

    /**
     * Makes a check and reads the packs it chooses among.
     *
     * @param options what the check runs, and within which bounds
     * @return the check
     * @throws IllegalArgumentException if an extension, a pack or a pack directory the
     *                                  options name cannot be read
     */
    public static InvoiceCheck with(CheckOptions options) {
        Objects.requireNonNull(options, "options");
        try {
            Bounds bounds = bounds(options);
            Extensions extensions = options.extensions().isEmpty() ? Extensions.none()
                    : Extensions.of(String.join(",", options.extensions()));
            CheckRun.Settings settings = new CheckRun.Settings(null, extensions,
                    VIA, options.officialArtefacts() == OfficialArtefacts.NONE,
                    options.officialArtefacts() == OfficialArtefacts.SCHEMA_ONLY,
                    options.asPublished(), options.nativeRules(), ValidationLayer.L3,
                    options.pack().orElse(null),
                    options.packDirectories().stream().map(Path::toString).toList(),
                    options.pageCheck());
            CheckRun run = CheckRun.prepare(new Quiet(bounds), settings,
                    Deadline.of(options.maxRuntime()));
            return new InvoiceCheck(options, bounds, run);
        } catch (CheckException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    /**
     * Checks an invoice.
     *
     * @param bytes an XML invoice in UBL or CII, a PDF that carries one, or an ESJ document
     * @return what the check found; without a verdict where a bound or the time limit
     *         stopped it
     * @throws InvoiceCheckException if the bytes carry no invoice the check can judge
     */
    public CheckResult check(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        Quiet context = new Quiet(bounds);
        CheckRun checking = run.in(context);
        Deadline deadline = Deadline.of(options.maxRuntime());
        try {
            Input input = deadline.within(NAME + ": reading the input",
                    () -> Input.read(NAME, new ByteArrayInputStream(bytes), bytes.length, bounds));
            Loaded loaded = checking.load(input, deadline);
            CheckRun.Result checked = checking.check(input, loaded, Optional::empty, deadline);
            Optional<SignatureResult> signature = signature(input, loaded, deadline);
            return Outcomes.of(checked.report(), loaded, signature);
        } catch (CheckException e) {
            return refused(e);
        } catch (EsjLimitException e) {
            // A bound of a library, met in a step that did not word the refusal itself.
            return Outcomes.limited(new CheckLimit(LimitRefusal.outOfTime(e), e.getMessage(),
                    e.bound()));
        } catch (EsjFormatException | XmlEncodingException e) {
            // A rule of the format that the input broke, met where no step turned it
            // into a refusal of its own; the command line answers it with exit code 2.
            throw new InvoiceCheckException(InvoiceCheckException.Reason.UNREADABLE,
                    e.getMessage(), e);
        }
    }

    private Optional<SignatureResult> signature(Input input, Loaded loaded, Deadline deadline) {
        if (options.signatureRecords().isEmpty() || loaded.syntax() == InputSyntax.ESJ) {
            return Optional.empty();
        }
        LocalDate received = options.received().orElseGet(LocalDate::now);
        return Optional.of(new SignatureStep(options.signatureRecords().orElseThrow(),
                received).check(input, loaded, deadline));
    }

    /**
     * Turns a refusal of the run into the answer of this class: a result without a verdict
     * for a bound, an exception with a reason for everything else.
     */
    private static CheckResult refused(CheckException e) {
        if (e.kind() == CheckException.Kind.LIMIT) {
            Optional<EsjLimitException.Bound> bound = e.getCause() instanceof EsjLimitException
                    limit ? limit.bound() : Optional.empty();
            boolean time = e.outOfTime() || (e.getCause() instanceof EsjLimitException limit
                    && LimitRefusal.outOfTime(limit));
            return Outcomes.limited(new CheckLimit(time, e.getMessage(), bound));
        }
        // Only ZUGFeRD 1.0 is a format that is recognized and not read; an invoice of an
        // edition or a syntax this build cannot check is another case.
        InvoiceCheckException.Reason reason = e.kind() == CheckException.Kind.UNSUPPORTED
                ? e.refusal().filter(found -> found == CheckException.Refusal.ZUGFERD_1)
                        .map(found -> InvoiceCheckException.Reason.UNSUPPORTED)
                        .orElse(InvoiceCheckException.Reason.NOT_CHECKABLE)
                : e.refusal().map(InvoiceCheck::reason)
                        .orElse(InvoiceCheckException.Reason.UNREADABLE);
        throw new InvoiceCheckException(reason, e.format().orElse(null), e.getMessage(), e);
    }

    private static InvoiceCheckException.Reason reason(CheckException.Refusal refusal) {
        return switch (refusal) {
            case NO_INVOICE_IN_PDF -> InvoiceCheckException.Reason.NO_INVOICE_IN_PDF;
            case SEVERAL_INVOICES -> InvoiceCheckException.Reason.SEVERAL_INVOICES;
            case UNKNOWN_KIND -> InvoiceCheckException.Reason.UNKNOWN_KIND;
            case NOT_WELL_FORMED -> InvoiceCheckException.Reason.NOT_WELL_FORMED;
            case PASSWORD -> InvoiceCheckException.Reason.PASSWORD;
            case UNREADABLE -> InvoiceCheckException.Reason.UNREADABLE;
            case EMPTY -> InvoiceCheckException.Reason.EMPTY;
            case ZUGFERD_1 -> InvoiceCheckException.Reason.UNSUPPORTED;
            case OTHER_FORMAT -> InvoiceCheckException.Reason.OTHER_FORMAT;
            case OTHER_XML -> InvoiceCheckException.Reason.OTHER_XML;
        };
    }

    private static Bounds bounds(CheckOptions options) {
        Bounds bounds = Bounds.profile(options.largeLimits() ? Bounds.LARGE_PROFILE
                : Bounds.DEFAULT_PROFILE, NO_RENDERING);
        if (options.readerLimits().isPresent()) {
            bounds = bounds.withReaderLimits(options.readerLimits().orElseThrow());
        }
        if (options.maxXmlBytes().isPresent()) {
            bounds = bounds.with(Bound.INPUT_BYTES,
                    options.maxXmlBytes().getAsLong());
        }
        if (options.maxPdfBytes().isPresent()) {
            bounds = bounds.with(Bound.PDF_BYTES,
                    options.maxPdfBytes().getAsLong());
        }
        return bounds;
    }
}

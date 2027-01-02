package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.check.Answer;
import de.bsnsoft.esj.check.AnswerLanguage;
import de.bsnsoft.esj.check.Badge;
import de.bsnsoft.esj.check.internal.Answers;
import de.bsnsoft.esj.check.internal.CheckException;
import de.bsnsoft.esj.check.internal.CheckRun;
import de.bsnsoft.esj.check.internal.Coverage;
import de.bsnsoft.esj.check.internal.Deadline;
import de.bsnsoft.esj.check.internal.Extensions;
import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.LimitRefusal;
import de.bsnsoft.esj.check.internal.Loaded;
import de.bsnsoft.esj.check.internal.PackChoice;
import de.bsnsoft.esj.check.internal.RuleCheck;
import de.bsnsoft.esj.check.internal.SyntaxCheck;
import de.bsnsoft.esj.check.internal.Validation;
import de.bsnsoft.esj.check.internal.ValidationRun;
import de.bsnsoft.esj.check.internal.ValueText;
import de.bsnsoft.esj.check.internal.Verapdf;
import de.bsnsoft.esj.check.internal.WrittenCheck;
import de.bsnsoft.esj.pdf.MarkedCopy;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.internal.ReportOptions;
import de.bsnsoft.esj.syntax.SyntaxReport;
import de.bsnsoft.esj.validate.Finding;
import de.bsnsoft.esj.validate.ValidationLayer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

/**
 * {@code esj validate}: run everything this version can run over a document and say what
 * each of them found — and what none of them looked at.
 *
 * <p>Two engines run. The <b>syntax engine</b> takes an XML input as it arrived and runs
 * the official validation artefacts of its profile over it: the XML Schema modules of its
 * syntax, the EN 16931 Schematron of CEN/TC 434 and the Schematron of the core invoice
 * usage specification the document names in BT-24. Those artefacts are carried in the jar
 * as data and executed, never reimplemented, so the rules that decide are the rules their
 * publishers released. The <b>semantic engine</b> runs the structural layers of the
 * specification, section 9 over the document the importer built — L1 for an ESJ input,
 * which was read rather than built, and L2 and L3 for both — and then the business rules
 * of EN 16931-1, clause 6.4 as rules of this project, written over the business terms
 * rather than over the XPath of a syntax.
 *
 * <p>An ESJ input has no XML and therefore no binding to check; the syntax block says so
 * rather than being left out. For such an input the native rules are the only check the
 * arithmetic of the standard gets at all, which is why {@code --rules} defaults to
 * running them. The verdict is one word over every engine that ran, because a caller who
 * runs {@code esj validate x.xml && deploy} asked one question.
 *
 * <p>Over an XML input a rule of the standard can be reported twice, once by the official
 * Schematron and once by the native pack. Both are printed and both are in the JSON
 * report under the engine that produced them; {@link Reports} carries why neither is
 * suppressed.
 *
 * <p>{@code --max-runtime} is one number over the whole command rather than over the
 * syntax engine alone. Taking the bytes in and reading a large or deliberately awkward
 * document into the semantic model are the other expensive parts, and a bound that left
 * them out would be no bound at all for a caller who set one because the document came
 * from a stranger — least of all the read, where a bounded number of bytes says nothing
 * about how long a stream takes to produce them. A {@link Deadline} carries it: the clock
 * starts before anything is opened, each step runs inside what is left, and what the
 * steps before it did not use is what the official artefacts get.
 *
 * <p>{@code --verapdf} is the one thing this command does not do by itself. The PDF/A
 * conformance of a container is reported as the declaration it is, because nothing in this
 * build validates it and the reference validator is under a licence that keeps it out of
 * everything this project publishes. The switch names an installation of the caller's, which
 * runs as a process of its own inside the same deadline, and its version, its profile and its
 * verdict go into the container block; a run that asked for it has asked the question, so a
 * file the validator rejects is a container that is wrong about itself. See {@link Verapdf}.
 *
 * <p>{@code --report} writes the same run as one file a person keeps: the identity of what
 * was judged, the check table, the findings and the rendered invoice. It changes neither the
 * lines this command prints nor the code it leaves with, because a report is a second form of
 * one answer and never a second answer — not even when {@code --max-runtime} runs out
 * while it is being drawn, in which case the file is what is given up, and not the
 * verdict; {@code docs/cli.md} says what is in it.
 *
 * <p>{@code --check-signature} asks another question than the verdict answers: which domain
 * the file came from. {@link SignatureRun} answers it beside the verdict and never in it.
 *
 * <p>One finding is not a verdict about the invoice: a limit of this run that the document
 * outgrew. It is printed in the report like every other finding, and the command leaves
 * with {@link ExitCode#LIMIT} rather than with {@link ExitCode#VALIDATION}, because a
 * reader that stopped has said nothing about the document it stopped reading
 * (specification, sections 3.1 and 12.2).
 */
@Command(name = "validate",
        description = "Check a document: the official artefacts of its profile, the"
                + " structural layers of the ESJ specification, and the business rules of"
                + " EN 16931 over the semantic document. A PDF is opened first and the"
                + " invoice inside it is checked, with what the container had to say"
                + " reported beside it. VALID and exit code 0 are given only where the"
                + " complete check for that kind of input ran.",
        sortOptions = false)
final class ValidateCommand implements Callable<Integer>, ReadsADocument {

    @Mixin
    private final GlobalFlags flags;

    private final Console console;

    @Parameters(index = "0", paramLabel = "<file|->",
            description = "The document to check, or - for the standard input.")
    private String file;

    @Option(order = 10, names = "--level", paramLabel = "<l2|l3>", defaultValue = "l3",
            description = "The highest structural layer to run: l2 stops after the model"
                    + " layer, l3 runs the cardinality layer too.")
    private String level;

    @Option(order = 20, names = "--from", paramLabel = "<ubl|cii|esj>",
            description = "Read the input as this syntax instead of recognizing it.")
    private String from;

    @Option(order = 30, names = "--extension", paramLabel = "<xrechnung|b2c>",
            description = "Load an extension registry, so that its terms are checked instead"
                    + " of being reported as not checked. Two"
                    + " names separated by a comma load both.")
    private String extension;

    @Option(order = 40, names = "--pack", paramLabel = "<directory|id>",
            description = "Run this validation pack instead of the one that recognizes the"
                    + " profile: a directory holding a pack.json, or the identity of a"
                    + " bundled pack or of one in a pack directory. esj --list-packs shows"
                    + " them.")
    private String pack;

    @Option(order = 42, names = "--packs", paramLabel = "<directory>",
            description = "Add a pack directory: every <id>/<version>/<release>/pack.json"
                    + " below it joins the bundled packs, and the one that recognizes the"
                    + " profile of the document runs. Repeatable, and added to the"
                    + " directories ESJ_PACKS names. esj packs fetch writes such a"
                    + " directory.")
    private List<String> packs = new ArrayList<>();

    @Option(order = 45, names = "--via", paramLabel = "<cii|ubl>", defaultValue = "cii",
            description = "The syntax an ESJ document is written to, in memory, so that the"
                    + " official artefacts of its profile can be run over it. It changes"
                    + " nothing about an input that is already XML.")
    private String via;

    @Option(order = 50, names = "--rules", paramLabel = "<none|en16931>", defaultValue = "en16931",
            description = "The business rules to check natively over the semantic document."
                    + " none leaves them out; together with --no-syntax it is the fast"
                    + " semantic-only check for a very large input.")
    private String rules;

    @Option(order = 60, names = "--no-syntax",
            description = "Leave the official artefacts out and run the structural layers"
                    + " alone. It is the way to check a very large document structurally"
                    + " without paying for the Schematron, and it is never the default: a"
                    + " run without it is the complete check.")
    private boolean noSyntax;

    @Option(order = 61, names = "--schema-only",
            description = "Run the schema of the syntax and leave the rule sets of the"
                    + " official artefacts out. The native rules and the layers run as"
                    + " always. A schema error makes the verdict invalid; otherwise it is"
                    + " indeterminate, because the rules of the profile did not run. It does"
                    + " not build the document as a tree, so it fits a very large file.")
    private boolean schemaOnly;

    @Option(order = 62, names = "--as-published",
            description = "Keep every finding of the official artefacts at the level the"
                    + " artefact gives it. Without it, a finding that a pack names as a known"
                    + " defect of the published rule is a warning.")
    private boolean asPublished;

    @Option(order = 65, names = "--no-page-check",
            description = "Leave the esj checks out. Over a PDF they look for the IBAN, the"
                    + " number, the date, the totals and the VAT of the invoice in the text"
                    + " of its pages and warn about a value that is not there. They change"
                    + " neither the verdict nor the exit code.")
    private boolean noPageCheck;

    @Option(order = 70, names = "--output", paramLabel = "<text|json>", defaultValue = "text",
            description = "The form of the report: lines for a person, or a stable object for"
                    + " a program.")
    private String output;

    @Option(order = 80, names = "--verapdf", paramLabel = "<path>",
            description = "Validate the PDF/A conformance of a container with a veraPDF"
                    + " installation of your own: the directory it was installed into, or"
                    + " its executable. It runs as a process of its own, inside"
                    + " --max-runtime, and the container block reports its version, the"
                    + " profile it ran and its verdict. Without it this tool reports what"
                    + " the file declares about itself and says so.")
    private String verapdf;

    @Option(order = 90, names = "--report", paramLabel = "<file|->",
            description = "Also write the whole run as one self-contained file for a person"
                    + " to read: .html or .pdf by the name given, or - for the standard"
                    + " output with --report-format. The printed lines are the same with and"
                    + " without it; the exit code is not, where the report was not"
                    + " delivered: a destination that cannot be written and a report given"
                    + " up on the deadline both leave with exit code 6, unless the verdict"
                    + " is invalid and keeps code 1.")
    private String report;

    @Option(order = 100, names = "--report-format", paramLabel = "<html|pdf>",
            description = "The form of the report, where the name does not say it: required"
                    + " with --report - and with a name that ends in neither .html nor"
                    + " .pdf. Where the name says a form, this must say the same one or"
                    + " nothing: a file called .html never holds a PDF.")
    private String reportFormat;

    @Option(order = 110, names = "--report-lang", paramLabel = "<de|en>", defaultValue = "de",
            description = "The language of this report's own words and of the invoice in"
                    + " it; what a check, a pack or a rule is called is printed as the run"
                    + " reports it. Default: de.")
    private String reportLang;

    @Option(order = 120, names = "--report-time", paramLabel = "<moment>",
            description = "Print this moment in the report, exactly as written. Without it"
                    + " the report names none, so the same input gives the same bytes.")
    private String reportTime;

    @Option(order = 125, names = "--report-page", paramLabel = "<A4|LETTER>",
            description = "The paper the PDF report is laid out for, its own pages and the"
                    + " invoice pages after them alike. The HTML report has no paper and"
                    + " ignores it. Default: A4.")
    private String reportPage;

    @Option(order = 130, names = "--no-invoice",
            description = "Leave the rendered invoice out of the report.")
    private boolean noInvoice;

    @Option(order = 140, names = "--after-repair",
            description = "After a document was refused because its bytes are not written in"
                    + " the encoding it declares, run the checks again on the recoded bytes"
                    + " and print what they say. It is information and not a verdict: the"
                    + " document stays invalid. Text output only.")
    private boolean afterRepair;

    @Option(order = 145, names = "--marked", paramLabel = "<file.pdf>",
            description = "Also write a copy of the pages with a green box around every value"
                    + " of the invoice found on them. The copy carries no invoice and no"
                    + " attachment. A copy that was not written leaves exit code 6, unless"
                    + " the verdict is invalid and keeps code 1.")
    private String marked;

    @Option(order = 146, names = "--badge", paramLabel = "<file.svg>",
            description = "Also write the answer for the person who received the invoice as a"
                    + " small SVG picture: one of six answers, such as No issues found or"
                    + " Ask for a correction. It holds no script, no link and no font, and"
                    + " nothing of the invoice. It is written whatever the verdict, and also"
                    + " for a file that holds no e-invoice. A picture that was not written"
                    + " leaves exit code 6, unless the verdict is invalid and keeps code 1.")
    private String badge;

    @Option(order = 147, names = "--badge-lang", paramLabel = "<de|en>",
            description = "The language of the badge. Default: the language of"
                    + " --report-lang.")
    private String badgeLang;

    @Option(order = 148, names = "--badge-dark",
            description = "Draw the badge for a dark ground.")
    private boolean badgeDark;

    /** Whether a refusal prints its answer as JSON on the standard output. */
    private boolean refusalAsJson;

    @Mixin
    private SignatureOptions signatureOptions = new SignatureOptions();

    ValidateCommand(Console console) {
        this.console = console;
        this.flags = new GlobalFlags(console.options());
    }

    @Override
    public Integer call() {
        boolean json = json(output);
        refusalAsJson = json;
        ReportForm form = reportForm();
        // Where the report has the standard output, the lines a person reads go to the
        // error stream: two things cannot share one stream, and the report is the one the
        // caller asked to receive there. Two machine forms on it are refused outright.
        boolean reportOnStandardOutput = form != null && Input.STDIN_ARGUMENT.equals(report);
        if (reportOnStandardOutput && json) {
            throw CliException.input("--report - and --output json both write to the standard"
                    + " output; name a file for one of them");
        }
        refuseMarked();
        refuseBadge();
        Console printer = reportOnStandardOutput ? console.toErrorStream() : console;
        ValidationLayer layer = Options.level(level);
        Extensions extensions = Options.extension(extension);
        boolean businessRules = Options.rules(rules);
        Optional<SignatureRun> signatureRun = signatureOptions.run(console);
        Deadline deadline = Deadline.of(console.options().maxRuntime());
        if (schemaOnly && noSyntax) {
            throw CliException.input("--schema-only and --no-syntax exclude each other:"
                    + " the first runs the schema of the syntax, the second nothing of it");
        }
        CheckRun run = CheckRun.prepare(console, new CheckRun.Settings(from, extensions, via,
                noSyntax, schemaOnly, asPublished, businessRules, layer, pack, packs,
                !noPageCheck), deadline);
        PackChoice chosen = run.chosen();

        // An empty file, or one over the bound of its kind, is refused while it is read; it
        // has an answer as well.
        Input input = refusedWithBadge(() -> deadline.within(Input.label(file)
                + ": reading the input", () -> Inputs.read(file, console)));
        Loaded loaded = refusedWithBadge(() -> run.load(input, deadline));
        loaded.reportNotes(console);
        signatureRun.ifPresent(any -> SignatureRun.requireXml(loaded));
        CheckRun.Result checked = refusedWithBadge(() -> run.check(input, loaded,
                () -> pdfa(input, loaded, deadline), deadline));
        SyntaxCheck syntax = checked.syntax();
        Validation.Report validation = checked.report();
        Validation.RuleRequest request = businessRules
                ? Validation.RuleRequest.pack(chosen)
                : Validation.RuleRequest.notRun(RuleCheck.BY_OPTION);

        Optional<SignatureOutcome> signature =
                signatureRun.map(asked -> asked.check(input, loaded, deadline));
        Answer answer = Answers.of(validation, loaded.document(),
                signature.map(SignatureOutcome::result));

        if (json) {
            Reports.json(console, validation, signature, Optional.of(answer));
        } else {
            lines(printer, validation, syntax, Optional.of(answer));
            afterRepair(printer, input, request, layer, extensions, validation, chosen);
            signature.ifPresent(found -> found.text(printer));
        }
        boolean delivered = form == null
                || writeReport(form, input, loaded, validation, signature, extensions, deadline);
        delivered &= marked == null || writeMarked(input, validation, deadline);
        delivered &= badge == null || writeBadge(answer);
        Optional<Finding> limit = validation.limit();
        if (limit.isPresent()) {
            console.error(console.options().bounds()
                    .refusal(validation.input(), limit.orElseThrow().message()));
            return ExitCode.LIMIT;
        }
        int verdict = SignatureRun.exitCode(ExitCode.of(validation), signature);
        // A file the caller asked for and did not get is an output that was not written
        // in full, and code 0 is a claim that everything the caller asked for was
        // delivered. A verdict of invalid outranks it: it is the answer the caller came
        // for and it was printed, so it keeps its own code.
        return delivered || verdict == ExitCode.VALIDATION ? verdict : ExitCode.OUTPUT;
    }

    /**
     * Refuses a {@code --marked} that names no place for the copy: the standard output,
     * which the verdict has, the invoice itself, the report this run writes as well, and a
     * run that looks for nothing to mark.
     */
    private void refuseMarked() {
        if (marked == null) {
            return;
        }
        if (Input.STDIN_ARGUMENT.equals(marked)) {
            throw CliException.input("--marked writes a PDF beside the lines of this command;"
                    + " name a file for it");
        }
        if (noPageCheck) {
            throw CliException.input("--marked draws a box around what the esj checks find, and"
                    + " --no-page-check leaves them out; give one of the two");
        }
        if (Output.sameFile(file, marked)) {
            throw CliException.input("--marked would replace " + file + " with a copy that"
                    + " carries no invoice; name another file");
        }
        if (report != null && Output.samePlace(report, marked)) {
            throw CliException.input("--report and --marked name one file, " + marked
                    + "; give each a name of its own");
        }
    }

    /**
     * Refuses a {@code --badge} that names no place for the picture: the standard output,
     * which the verdict has, the invoice itself and a file another option of this run
     * writes.
     */
    private void refuseBadge() {
        if (badge == null) {
            if (badgeLang != null || badgeDark) {
                console.warning("--badge-lang and --badge-dark describe the badge, and"
                        + " without --badge none is written");
            }
            return;
        }
        if (Input.STDIN_ARGUMENT.equals(badge)) {
            throw CliException.input("--badge writes a picture beside the lines of this"
                    + " command; name a file for it");
        }
        if (Output.sameFile(file, badge)) {
            throw CliException.input("--badge would replace " + file + " with a picture;"
                    + " name another file");
        }
        if ((report != null && Output.samePlace(report, badge))
                || (marked != null && Output.samePlace(marked, badge))) {
            throw CliException.input("--badge names the file another option of this run"
                    + " writes, " + badge + "; give each a name of its own");
        }
        badgeLanguage();
    }

    private AnswerLanguage badgeLanguage() {
        String tag = badgeLang != null ? badgeLang : reportLang;
        try {
            return AnswerLanguage.of(tag);
        } catch (IllegalArgumentException e) {
            throw CliException.input((badgeLang != null ? "--badge-lang " : "--report-lang ")
                    + tag + ": the badge is drawn in de or en");
        }
    }

    /**
     * Runs a step, and where it refuses the input, writes the answer to the refusal before
     * the refusal is reported: as JSON under {@code --output json} and as the badge. A file
     * without an e-invoice has an answer as well.
     */
    private <T> T refusedWithBadge(java.util.function.Supplier<T> step) {
        try {
            return step.get();
        } catch (CheckException e) {
            if (answers(e)) {
                Answer refused = Answers.refused(e);
                if (refusalAsJson) {
                    Reports.refusedJson(console, refused, e.getMessage());
                }
                if (badge != null) {
                    writeBadge(refused);
                }
            }
            throw e;
        }
    }

    /** Tells whether a refusal is one about the input, which has an answer. */
    private static boolean answers(CheckException e) {
        return e.refusal().isPresent() || ExitCode.of(e) == ExitCode.UNSUPPORTED
                || ExitCode.of(e) == ExitCode.LIMIT;
    }

    /**
     * Writes the badge.
     *
     * <p>Like the report it is written after the verdict was printed, and a picture that
     * cannot be written is an output that was not delivered and nothing about the invoice.
     *
     * @return whether it reached its destination
     */
    private boolean writeBadge(Answer answer) {
        String svg = Badge.svg(answer, badgeLanguage(),
                badgeDark ? Badge.Appearance.DARK : Badge.Appearance.LIGHT);
        try {
            Output.write(badge, svg.getBytes(StandardCharsets.UTF_8), console);
            return true;
        } catch (CheckException e) {
            if (ExitCode.of(e) != ExitCode.OUTPUT) {
                throw e;
            }
            console.error(e.getMessage());
            return false;
        }
    }

    /**
     * Writes the marked copy of the pages.
     *
     * <p>Like the report it is written after the verdict was printed, and a copy that cannot
     * be made is an output that was not delivered and nothing about the invoice.
     *
     * @return whether the copy reached its destination
     */
    private boolean writeMarked(Input input, Validation.Report validation, Deadline deadline) {
        if (validation.pageChecks().isEmpty()) {
            console.error("no marked copy was written: " + (validation.container().isEmpty()
                    ? input.name() + " is no PDF" : "the invoice of " + input.name()
                            + " was not read, so there is nothing to look for on its pages"));
            return false;
        }
        if (report != null && Output.sameFile(report, marked)) {
            // Two names of one file that nothing told apart until the first was written.
            console.error("no marked copy was written: " + marked + " is the report this run"
                    + " has just written");
            return false;
        }
        try {
            Output.write(marked, PageCheckStep.marked(input.bytes(), input.name(),
                    validation.pageChecks().orElseThrow(), MarkedCopy.TITLE,
                    console.options().bounds().pdfLimits(), deadline), console);
            return true;
        } catch (CheckException e) {
            console.error(e.getMessage());
            return false;
        }
    }

    /**
     * Prints what a validation found, as this command prints it without {@code --output
     * json}: the input, the container, the syntax, the semantic model and the profile, then
     * the findings and the verdicts. {@code esj view --text --report} prints the same lines
     * under the invoice.
     *
     * @param printer    where the lines go
     * @param validation what every engine found
     * @param syntax     what the syntax engine did with the XML
     * @param answer     the answer for the person who received the invoice, printed in a line
     *                   of its own before the verdict
     */
    static void lines(Console printer, Validation.Report validation, SyntaxCheck syntax,
                      Optional<Answer> answer) {
        // The answer first: it is what the person who received the invoice reads. The
        // verdict stays the last line, which scripts read.
        answer.ifPresent(found -> Reports.answer(printer, found));
        printer.line("Input:            " + validation.input());
        Reports.container(printer, validation);
        printer.line("Detected syntax:  " + validation.syntax().label());
        Reports.semanticModel(validation)
                .ifPresent(model -> printer.line("Semantic model:   " + model));
        profile(printer, syntax);
        printer.line();
        Reports.text(printer, validation, answer);
        Reports.verdicts(printer, validation);
    }

    /**
     * Names the profile the document claims and the pack that was run against it.
     *
     * <p>The two belong on one line because neither is useful alone. The customization
     * identifier is what the document says about itself, and the pack is what this tool
     * did with that claim; a reader who is surprised by a finding needs to see both to
     * know whether the surprise is in the invoice or in the artefact that judged it.
     *
     * <p>The line is absent where the syntax engine did not run, because then no pack was
     * chosen, and a line that named one would be describing something that did not happen.
     *
     * <p>The identifier is written as one line whatever is in it. With its line feeds it could
     * write a verdict or an answer about the signature above the real one.
     */
    private static void profile(Console console, SyntaxCheck check) {
        check.report().ifPresent(report -> console.line("Profile:          "
                + (report.customizationId().isEmpty() ? "(none named)"
                        : ValueText.oneLine(report.customizationId()))
                + pack(report)));
    }

    /**
     * Returns the pack that judged the document, with where it came from.
     *
     * <p>The provenance is on the line because the identity alone cannot carry it. A
     * directory handed to {@code --pack} writes its own manifest, so it can call itself
     * the release this build carries; the caller who pointed at it knows what is in it,
     * and the person reading the report afterwards has nothing else to go on. A pack of a
     * pack directory is named with the directory it was read from, which is where the
     * files that ran are.
     */
    private static String pack(SyntaxReport report) {
        return report.pack().map(pack -> " (pack " + pack.directory() + switch (pack.source()) {
            case BUNDLED -> "";
            case SUPPLIED -> ", supplied with --pack";
            case DIRECTORY -> ", from " + SyntaxPacks.origin(pack);
        } + ")").orElse("");
    }

    /**
     * Runs the checks a second time on the recoded bytes and prints what they say.
     *
     * <p>It answers a question the verdict does not: whether the document would pass if
     * its encoding were put right. It is the same run as the first — the same layers and
     * the same rule request — over the recoded bytes. The heading says that this is
     * information, the verdict line after it says that the document as it stands is
     * invalid, and the exit code is the one the first report reached.
     */
    private void afterRepair(Console console,
                             Input input,
                             Validation.RuleRequest request,
                             ValidationLayer layer,
                             Extensions extensions,
                             Validation.Report report,
                             PackChoice chosen) {
        if (!afterRepair || report.syntaxFindings().isEmpty()) {
            return;
        }
        console.line();
        console.line("after repair (informational)");
        try {
            Loaded recoded = Loaded.repaired(input, Options.from(from), extensions, console);
            SyntaxCheck none = SyntaxCheck.notRun(SyntaxCheck.AFTER_REPAIR);
            Validation.WrittenRequest unwritten = Validation.WrittenRequest.notRun(
                    Options.via(via), Coverage.Cause.NOT_RUN_BY_THIS_COMMAND,
                    WrittenCheck.NOT_ESJ);
            Validation.Report second =
                    Validation.run(recoded, none, unwritten, request, layer, extensions,
                            chosen);
            Reports.text(console, second);
        } catch (CheckException e) {
            console.line("  the recoded bytes could not be read either: " + e.getMessage());
        }
        console.line();
        console.line("Verdict:          INVALID (the bytes as they stand are not written in"
                + " the encoding they declare)");
    }

    /**
     * Runs the PDF/A validator the caller lent, where they lent one and the input is a
     * container.
     *
     * <p>It validates the bytes that were handed over, as everything else in this command
     * does: the file as it arrived, not the attachment and not a repaired form of it. A
     * run over an input that is no container has nothing to validate, and is told so
     * rather than left to wonder why the report carries no verdict.
     *
     * <p>The validator runs inside what is left of {@code --max-runtime}, like every other
     * step, so a caller who bounded this run bounded the process it starts as well.
     */
    private Optional<Verapdf.Result> pdfa(Input input, Loaded loaded, Deadline deadline) {
        if (verapdf == null) {
            return Optional.empty();
        }
        if (loaded.container().isEmpty()) {
            console.warning("--verapdf validates the PDF/A conformance of a container, and "
                    + input.name() + " is not one; nothing was validated");
            return Optional.empty();
        }
        String step = input.name() + ": validating the PDF/A conformance";
        return Optional.of(Verapdf.validate(verapdf, input.bytes(),
                deadline.remaining(step), console));
    }

    /**
     * Returns the refusal of a PDF report that reached its bound on pages, or the limit
     * itself where it is another bound, which {@link Main} words.
     *
     * <p>The report is drawn within the page bound of {@link ReportOptions#rendering()},
     * which {@code --max-pages} does not move: that switch bounds {@code esj render}. The
     * line therefore names the bound of the report rather than the switch {@link Bounds}
     * would name for a page bound, and the code is {@link ExitCode#LIMIT}, as for any
     * bound. The verdict was printed before the report was drawn.
     *
     * @param limit what the renderer raised
     * @param pages the page bound the report is drawn within
     * @return the condition the run leaves with
     * @throws EsjLimitException the limit itself where its bound is not the page bound
     */
    static CliException reportPagesReached(EsjLimitException limit, int pages) {
        boolean onPages = limit.bound()
                .map(bound -> "maxPages".equals(bound.name())).orElse(false);
        if (!onPages) {
            throw limit;
        }
        return CliException.limit("no report was written: the PDF report reached the "
                + pages + " pages a report is drawn within, a bound of this tool that"
                + " --max-pages does not move, since that switch bounds esj render. The"
                + " verdict was reached before that and is printed above.", limit);
    }

    /**
     * Writes the report.
     *
     * <p>The report is written after the lines, so that a caller who is watching the run
     * has the verdict before the file lands, and it is written from the same
     * {@link Validation.Report} the lines were written from: {@link Outcome} carries it
     * over, and nothing is judged a second time.
     *
     * <p>It is the last thing that may be given up. {@code --max-runtime} covers this step
     * like every other, because drawing a report about a document built to be expensive
     * costs real time; but a bound met <em>here</em> is met after the verdict, and a
     * verdict already reached is not unreached by the file about it running out of time.
     * So this step alone answers a deadline by leaving the file out, with one line saying
     * so, while the printed lines stay what they were. A bound met before the verdict is
     * the other thing and is still {@link ExitCode#LIMIT} with no verdict.
     *
     * <p>What the exit code does is the one thing that is not unchanged, because a caller
     * who asked for a file and received none has not had what it asked for: the answer is
     * {@link ExitCode#OUTPUT} unless the verdict is {@link ExitCode#VALIDATION}, which is
     * the answer the caller came for and was printed. The caller that watches the lines
     * reads the verdict; the caller that branches on the code is told that something is
     * missing.
     *
     * <p>A destination that cannot be written is the other way the file does not arrive,
     * and it is answered by the same rule rather than by the exit code of the write: the
     * write is tried after the verdict was printed, so the run has an answer about the
     * document either way, and the code says which of the two is missing.
     *
     * @return whether the report reached its destination
     */
    private boolean writeReport(ReportForm form,
                             Input input,
                             Loaded loaded,
                             Validation.Report validation,
                             Optional<SignatureOutcome> signature,
                             Extensions extensions,
                             Deadline deadline) {
        ReportOptions options = new ReportOptions(language(reportLang), !noInvoice,
                Optional.ofNullable(reportTime),
                Options.pageSize("--report-page", reportPage));
        byte[] bytes;
        try {
            bytes = RunReport.report(form == ReportForm.PDF, input, loaded, validation,
                    signature, extensions, deadline, options);
        } catch (CheckException e) {
            if (ExitCode.of(e) != ExitCode.LIMIT) {
                throw e;
            }
            console.error("no report was written: the " + deadline.total().toMillis()
                    + " ms this run was given had gone by while it was being drawn. The"
                    + " verdict was reached before that and stands and is printed above;"
                    + " this run leaves with exit code " + ExitCode.OUTPUT + " because the"
                    + " report the caller asked for was not delivered, unless the verdict"
                    + " is invalid and keeps its own code. --max-runtime gives the report"
                    + " more time.");
            return false;
        }
        try {
            Output.write(report, bytes, console);
        } catch (CheckException e) {
            if (ExitCode.of(e) != ExitCode.OUTPUT) {
                throw e;
            }
            // The destination is the other way the file does not reach the caller, and it
            // is answered the same way: the verdict was reached and printed before the
            // write was tried, so a run that found the document invalid keeps the code
            // that says so, and every other run says that an output is missing.
            console.error(e.getMessage());
            return false;
        }
        return true;
    }

    /**
     * Returns the form the report is written in, or {@code null} where none was asked for.
     *
     * <p>The name decides where the name says it, because a caller who wrote
     * {@code report.pdf} has said which form they want. {@code --report-format} says it
     * where no name can — the standard output, or a name of any other ending — and a
     * {@code --report-format} that contradicts the name is refused rather than obeyed: a
     * file called {@code report.html} that holds a PDF is a file whose reader is misled by
     * this tool, and the caller wrote two answers to one question.
     */
    private ReportForm reportForm() {
        if (report == null) {
            if (reportFormat != null || reportTime != null || reportPage != null
                    || noInvoice) {
                console.warning("--report-format, --report-page, --report-time and"
                        + " --no-invoice describe a report; without --report none is"
                        + " written");
            }
            return null;
        }
        ReportForm named = named(report);
        if (reportFormat == null) {
            if (named == null) {
                throw CliException.input("cannot tell what form '" + report + "' is: name it"
                        + " .html or .pdf, or write --report-format html or"
                        + " --report-format pdf");
            }
            return named;
        }
        ReportForm asked = form(reportFormat);
        if (named != null && named != asked) {
            throw CliException.input("--report " + report + " names a "
                    + named.token() + " report and --report-format says " + reportFormat
                    + "; the name decides what a file holds, so write one of the two");
        }
        return asked;
    }

    /** Returns the form the name of a file says, or {@code null} where it says none. */
    private static ReportForm named(String destination) {
        String name = destination.toLowerCase(Locale.ROOT);
        if (name.endsWith(".html")) {
            return ReportForm.HTML;
        }
        return name.endsWith(".pdf") ? ReportForm.PDF : null;
    }

    /** Returns the form a {@code --report-format} token names. */
    private static ReportForm form(String token) {
        if ("html".equals(token)) {
            return ReportForm.HTML;
        }
        if ("pdf".equals(token)) {
            return ReportForm.PDF;
        }
        throw CliException.input("--report-format takes html or pdf, not '" + token + "'");
    }

    /** Returns the language a {@code --report-lang} token names. */
    private static RenderLanguage language(String token) {
        if ("de".equals(token)) {
            return RenderLanguage.GERMAN;
        }
        if ("en".equals(token)) {
            return RenderLanguage.ENGLISH;
        }
        throw CliException.input("--report-lang takes de or en, not '" + token + "'");
    }

    /** The two forms a report is written in. */
    private enum ReportForm {

        /** One self-contained HTML page. */
        HTML("html"),

        /** A PDF, with the invoice after the report in the same file. */
        PDF("pdf");

        private final String token;

        ReportForm(String token) {
            this.token = token;
        }

        /** Returns the token this form is named by on the command line. */
        String token() {
            return token;
        }
    }

    /**
     * Tells whether the syntax engine stood down because the written XML was larger than
     * this run accepts, rather than for any other reason it reaches a limit for.
     *
     * <p>The engine reaches {@link ExitCode#LIMIT} for two bounds, and only one of them is
     * a bound on the written document: the other is the clock, which the whole command
     * shares and which leaves no verdict for any row to keep.
     * {@link LimitRefusal#outOfTime} is what tells the two apart, and a limit the deadline
     * itself raised carries no library exception at all.
     *
     * <p>It is package-private so that a test can hold the two exceptions side by side
     * without having to make a document outlast a clock in the step this is asked in,
     * which is not a thing a test can time.
     */
    static boolean overBound(CheckException e) {
        return ValidationRun.overBound(e);
    }

    private static boolean json(String token) {
        if ("json".equals(token)) {
            return true;
        }
        if ("text".equals(token)) {
            return false;
        }
        throw CliException.input("--output takes text or json, not '" + token + "'");
    }
}

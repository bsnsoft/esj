package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.check.internal.Bound;
import de.bsnsoft.esj.check.internal.Deadline;
import de.bsnsoft.esj.check.internal.Editions;
import de.bsnsoft.esj.check.internal.Extensions;
import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.LimitRefusal;
import de.bsnsoft.esj.check.internal.Loaded;
import de.bsnsoft.esj.check.internal.Validation;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.pdf.EmbedOptions;
import de.bsnsoft.esj.render.FurtherDetails;
import de.bsnsoft.esj.render.HtmlRenderer;
import de.bsnsoft.esj.render.InvoiceMark;
import de.bsnsoft.esj.render.Layout;
import de.bsnsoft.esj.render.NotPrinted;
import de.bsnsoft.esj.render.PageSize;
import de.bsnsoft.esj.render.PaymentCode;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderContentException;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import de.bsnsoft.esj.render.RenderResult;
import de.bsnsoft.esj.render.RenderTemplate;
import de.bsnsoft.esj.render.Rendering;
import de.bsnsoft.esj.render.TemplateException;
import de.bsnsoft.esj.render.internal.InvoiceText;
import de.bsnsoft.esj.sign.InvoiceSigner;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import de.bsnsoft.esj.xr.ExportNote;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/**
 * {@code esj render}: write a document as something a person reads.
 *
 * <p>The command reads any input the other commands read and hands the document to
 * {@code esj-render}: a PDF laid out by this project — the letter layout unless
 * {@code --layout generic} or the template says otherwise, as for a caller of the library —
 * or, with {@code --html}, one self-contained HTML page produced by the vendored KoSIT
 * XRechnung visualization. Both are net renderings of the EN 16931 core and derive nothing;
 * {@code docs/rendering.md} says what each of them shows.
 *
 * <p>The rendering goes to {@code --out} and never to the standard output by default, because
 * a PDF written into a terminal that nobody redirected is a lost minute for its user and a
 * scrambled terminal afterwards. {@code --out -} asks for the standard output in as many
 * words, and that is the form a pipeline uses.
 *
 * <p>{@code --embed cii} makes the rendering a hybrid invoice: the pages this command drew,
 * with the same document attached to them as a cross industry invoice and declared in the
 * metadata as Factur-X. It is the lead use case in one command — the file a person reads and
 * the invoice a machine reads are then one file — and {@code esj embed} is the same step over
 * a PDF that came from somewhere else. What the attachment had no place for is written to
 * the error stream, as {@code esj convert --to cii} writes it. The pages of such a file
 * carry a mark that says so, unless {@code --mark none} or the template leaves it out. It is
 * drawn only where {@code esj validate} calls the attached invoice valid and the attachment
 * carries all of the document ({@link MarkCheck}); otherwise a warning says why it is not.
 *
 * <p>{@code --page} and {@code --layout} are properties of the PDF. The HTML page is laid
 * out by a browser and has neither, so a run that names one of them with {@code --html} is
 * told that it took no effect rather than being refused: the rendering it asked for is the
 * rendering it receives.
 */
@Command(name = "render",
        description = "Write a document as a PDF, or with --html as one self-contained HTML"
                + " page, for a human reader.",
        sortOptions = false)
final class RenderCommand implements Callable<Integer>, ReadsADocument {

    /** How many notes of the export report are printed before they are counted instead. */
    private static final int NOTE_LINES = 20;

    @Mixin
    private final GlobalFlags flags;

    private final Console console;

    @Spec
    private CommandSpec spec;

    @Parameters(index = "0", paramLabel = "<file|->",
            description = "The document to render, or - for the standard input.")
    private String file;

    @Option(order = 10, names = "--out", paramLabel = "<file|->", required = true,
            description = "Where the rendering is written: a file, or - for the standard"
                    + " output. It has no default, because a PDF on a terminal nobody"
                    + " redirected helps no one.")
    private String out;

    @Option(order = 20, names = "--html",
            description = "Write one self-contained HTML page instead of a PDF.")
    private boolean html;

    @Option(order = 25, names = "--text",
            description = "Write the invoice as plain text, for a terminal: the facts of the"
                    + " letter top to bottom, the lines as a table, in UTF-8 and without"
                    + " colour. --out - prints it.")
    private boolean text;

    @Option(order = 26, names = "--width", paramLabel = "<columns>",
            description = "With --text, how many characters a line takes, 40 to 1000."
                    + " Default: COLUMNS where it is 60 or more, otherwise 100.")
    private Integer width;

    @Option(order = 30, names = "--lang", paramLabel = "<de|en>", defaultValue = "de",
            description = "The language of the labels, the dates and the decimal separator."
                    + " It says nothing about the content of the invoice. Default: de.")
    private String lang;

    @Option(order = 40, names = "--page", paramLabel = "<A4|LETTER>", defaultValue = "A4",
            description = "The paper the PDF is laid out for. The HTML page has no paper and"
                    + " ignores it. Default: A4.")
    private String page;

    @Option(order = 45, names = "--layout", paramLabel = "<generic|letter>",
            description = "The page layout of the PDF: the letter layout, which is the"
                    + " shape of a business letter, or the generic layout, which is the"
                    + " shape of the semantic model and shows every term occurrence of the"
                    + " document under its own label. What the letter leaves out is the"
                    + " matter of --details. Without this the template decides, and where it"
                    + " says nothing, or there is none, the PDF is the letter. The HTML page"
                    + " has no layout of this tool's and says so. See docs/rendering.md.")
    private String layout;

    @Option(order = 50, names = "--template", paramLabel = "<file>",
            description = "Render the PDF on a branded template: a JSON file naming a"
                    + " letterhead, a logo, colours, fonts, page margins and the places it"
                    + " gives to the terms of a model extension. The files it names are read"
                    + " beside it. The HTML page has no template and says so. See"
                    + " docs/templates.md.")
    private String template;

    @Option(order = 55, names = "--no-payment-code",
            description = "Leave out the EPC QR code, known in Germany as the GiroCode, that"
                    + " the letter layout draws in the payment block where the invoice"
                    + " states a credit transfer in euro. It carries what the block prints"
                    + " beside it and nothing else. Letter layout only; a template may leave"
                    + " it out as well, and this wins over the template. See"
                    + " docs/letter-layout.md.")
    private boolean noPaymentCode;

    @Option(order = 56, names = "--details", paramLabel = "<none|all>",
            description = "Whether the letter closes with a section of further details."
                    + " none leaves out a short list of terms, such as the specification"
                    + " identifier BT-24 and the contact at the buyer, and names the ones"
                    + " this document carries on the error stream; all prints every value of"
                    + " the document and every code the letter writes by name. Letter layout"
                    + " and --text. Without this the template decides, and where it says"
                    + " nothing it is none. See docs/letter-layout.md.")
    private String details;

    @Option(order = 57, names = "--mark", paramLabel = "<framed|plain|none>",
            description = "With --embed cii, how the first page shows that the PDF carries"
                    + " the invoice as structured data: a small page symbol and"
                    + " \"EN 16931:2017 via ESJ\" at the right end of the title row, in a"
                    + " frame, without one, or not at all. It is drawn where esj validate"
                    + " calls the attached invoice VALID, which this run checks, and left out"
                    + " with a warning where it does not; none checks nothing. Without this"
                    + " the template decides, and where it says nothing the mark is framed."
                    + " See docs/letter-layout.md.")
    private String mark;

    @Option(order = 60, names = "--embed", paramLabel = "<cii>",
            description = "Attach the invoice to the PDF as a cross industry invoice, so"
                    + " that one command writes the hybrid file: the pages a person reads"
                    + " and the invoice a machine reads, declared as Factur-X. The profile"
                    + " is the one BT-24 of the document names; esj embed is the same step"
                    + " over a PDF this tool did not render. PDF only.")
    private String embed;

    @Option(order = 70, names = "--from", paramLabel = "<ubl|cii|esj>",
            description = "Read the input as this syntax instead of recognizing it.")
    private String from;

    @Option(order = 80, names = "--extension", paramLabel = "<xrechnung|b2c>",
            description = "Load an extension registry, so that its terms are imported and"
                    + " rendered instead of being reported as unknown. Two names"
                    + " separated by a comma load both.")
    private String extension;

    @Option(order = 90, names = "--verapdf", paramLabel = "<path>",
            description = "With --embed cii, check the PDF/A conformance of the rendering"
                    + " before the invoice is written into it, with a veraPDF installation"
                    + " of your own: the directory it was installed into, or its"
                    + " executable.")
    private String verapdf;

    @Option(order = 100, names = "--no-origin-comment",
            description = "With --embed cii, leave out the XML comment that names this"
                    + " project at the top of the attached invoice. A reader and a validator"
                    + " of the invoice do not see it.")
    private boolean noOriginComment;

    @Mixin
    private SigningOptions signing = new SigningOptions();

    RenderCommand(Console console) {
        this.console = console;
        this.flags = new GlobalFlags(console.options());
    }

    @Override
    public Integer call() {
        RenderLanguage language = language(lang);
        PageSize size = Options.pageSize("--page", page);
        Extensions extensions = Options.extension(extension);
        if (html && text) {
            throw CliException.input("--html and --text are two renderings; ask for one of"
                    + " them");
        }
        int columns = textWidth(width, console);
        if (width != null && !text) {
            console.warning("--width is the width of the text --text writes; the rendering is"
                    + " the same with and without it");
        }
        if (text) {
            for (String option : List.of("--page", "--layout", "--template")) {
                if (given(option)) {
                    console.warning(option + " is a property of the PDF; the text has none,"
                            + " so the rendering is the same with and without it");
                }
            }
        }
        if (html && given("--page")) {
            console.warning("--page is the paper of the PDF; the HTML page has none, so the"
                    + " rendering is the same with and without it");
        }
        if (html && layout != null) {
            console.warning("--layout is the page layout of the PDF; the HTML page is the"
                    + " layout of the vendored visualization, so the rendering is the same"
                    + " with and without it");
        }
        if (html && noPaymentCode) {
            console.warning("--no-payment-code is about the payment block of the letter"
                    + " layout of the PDF; the HTML page draws no code either way");
        }
        if (html && details != null) {
            console.warning("--details is about the letter layout of the PDF and about the"
                    + " text; the HTML page shows what the vendored visualization shows");
        }
        FurtherDetails further = details == null ? FurtherDetails.TEMPLATE : details(details);
        if (html && template != null) {
            console.warning("--template is a layout of the PDF; the HTML page is the layout"
                    + " of the vendored visualization, so the rendering is the same with and"
                    + " without it");
        }
        boolean embedding = embedding(embed, html, text);
        InvoiceMark look = mark == null ? InvoiceMark.TEMPLATE : mark(mark);
        if (mark != null && !embedding) {
            console.warning("--mark is the mark of a PDF the invoice is written into, and"
                    + " this run embeds nothing; the rendering is the same with and without"
                    + " it");
        }
        if (noOriginComment && !embedding) {
            console.warning("--no-origin-comment is about the invoice written into the PDF,"
                    + " and this run embeds nothing; the rendering is the same with and"
                    + " without it");
        }
        Optional<InvoiceSigner> signer = signing.signer(out);
        if (signer.isPresent() && !embedding) {
            throw CliException.input("--sign-key signs the invoice that is written into the PDF,"
                    + " and this run embeds nothing; add --embed cii, or leave the --sign"
                    + " options out");
        }
        if (verapdf != null && !embedding) {
            console.warning("--verapdf checks the file the invoice is written into, and"
                    + " this run embeds nothing; nothing was validated");
        }

        Deadline deadline = Deadline.of(console.options().maxRuntime());
        Input input = Inputs.read(file, console);
        Loaded loaded = Loaded.read(input, Options.from(from), extensions, console);
        loaded.reportNotes(console);
        SemanticDocument document = loaded.require(console);
        Registry registry = Editions.require(document, extensions);
        if (text) {
            byte[] rendering = text(document, registry, language, columns, further, console);
            Output.write(out, rendering, console);
            console.verbose("rendered " + input.name() + " (" + loaded.syntax().label() + ", "
                    + document.values().size() + " values) as text in " + language.code()
                    + ", " + columns + " characters wide, " + rendering.length + " bytes");
            return ExitCode.SUCCESS;
        }
        RenderOptions options = options(console, language, size);
        if (template != null && !html) {
            options = options.withTemplate(branded(template));
        }
        if (layout != null && !html) {
            options = options.withLayout(layout(layout));
        }
        if (noPaymentCode && !html) {
            options = options.withPaymentCode(PaymentCode.OMIT);
        }
        options = options.withFurtherDetails(further);

        EmbedOptions container = null;
        if (embedding) {
            // Asked before anything is drawn: a document the container cannot declare is
            // refused, and it is refused without a word about the mark.
            container = Embedding.options(null, null, verapdf, !noOriginComment, extensions,
                    document, console, deadline);
            options = options.withMark(look).withHybrid(
                    marked(options, look, document, container, extensions, deadline));
        }

        byte[] rendering = html
                ? htmlOf(document, registry, options)
                : pdfOf(document, registry, options);
        if (embedding) {
            // The invoice that goes into the container is a cross industry invoice, and
            // whoever validates the container next is entitled to the levels of that
            // syntax, which are not obliged to be the levels the source was judged by.
            String profile = Validation.customizationId(document);
            List<String> shifted = LevelShift.stricterInTarget(loaded.syntax().invoiceSyntax(),
                    InvoiceSyntax.CII, profile);
            if (!shifted.isEmpty()) {
                console.information(LevelShift.line(shifted,
                        loaded.syntax().invoiceSyntax().orElseThrow(), InvoiceSyntax.CII));
            }
            rendering = Embedding.into(rendering, document,
                    signer.map(container::withSigner).orElse(container), console).pdf();
        }
        Output.write(out, rendering, console);
        console.verbose("rendered " + input.name() + " (" + loaded.syntax().label() + ", "
                + document.values().size() + " values) as " + (html ? "HTML" : "PDF") + " in "
                + language.code()
                + (html ? "" : " on " + size + (layout == null ? ""
                        : " in the " + layout.toLowerCase(Locale.ROOT) + " layout"))
                + (embedding ? " with the invoice embedded" : "") + ", "
                + rendering.length + " bytes");
        return ExitCode.SUCCESS;
    }

    /**
     * Tells whether this run embeds the invoice into its own rendering.
     *
     * <p>An HTML page is not a container and carries no attachment, so a run that asks
     * for both is refused rather than warned about. The other options of this command
     * that the HTML page has no use for change what a page looks like and not what it
     * carries — the caller still gets the rendering they asked for — while a caller who
     * wrote {@code --embed} and received a page with nothing in it would have to open the
     * file to find that out.
     */
    private static boolean embedding(String token, boolean html, boolean text) {
        if (token == null) {
            return false;
        }
        if (!"cii".equals(token)) {
            throw CliException.input("--embed takes cii, not '" + token + "'");
        }
        if (text) {
            throw CliException.input("--embed writes the invoice into a PDF container, and"
                    + " a text is not one; render the PDF to embed into, or leave --embed"
                    + " out");
        }
        if (html) {
            throw CliException.input("--embed writes the invoice into a PDF container, and"
                    + " an HTML page is not one; render the PDF to embed into, or leave"
                    + " --embed out");
        }
        return true;
    }

    /**
     * Tells whether the pages of a hybrid invoice carry the mark, and says on the error
     * stream why they do not where the attached invoice is the reason.
     *
     * <p>Where the command line or the template leaves the mark out, there is nothing to
     * weigh and the run does not pay for it.
     */
    private boolean marked(RenderOptions options, InvoiceMark look, SemanticDocument document,
                           EmbedOptions container, Extensions extensions, Deadline deadline) {
        InvoiceMark drawn = look != InvoiceMark.TEMPLATE ? look
                : options.template().map(RenderTemplate::mark).orElse(InvoiceMark.FRAMED);
        if (drawn == InvoiceMark.OMIT) {
            return false;
        }
        Optional<String> refusal = MarkCheck.refusal(document, container, extensions, console,
                deadline);
        refusal.ifPresent(console::warning);
        return refusal.isEmpty();
    }

    /**
     * Renders the HTML page and says on the error stream what did not reach it.
     *
     * <p>The page is produced by the vendored XRechnung visualization, which is written
     * for one edition of the semantic model and has nowhere to put a business term of
     * another. A document of another edition is therefore refused rather than rendered in
     * part: a rendering that silently left the payment terms of an invoice off the page
     * would be worse than none, because its reader cannot tell. The PDF is this project's
     * own layout, is driven by the registry of the document's own edition and needs no
     * such refusal.
     */
    private byte[] htmlOf(SemanticDocument document, Registry registry, RenderOptions options) {
        RenderResult result = html(document, registry, options, console);
        reportExportNotes(result);
        console.warning("this page carries the content of a document somebody else wrote;"
                + " open it as you would any file from a stranger. See docs/rendering.md");
        return result.html().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] pdfOf(SemanticDocument document, Registry registry, RenderOptions options) {
        Rendering rendering = pdf(document, registry, options, console);
        reportNotPrinted(rendering.notPrinted(), "on the pages", console);
        return rendering.pdf();
    }

    /**
     * Returns the options a rendering of this run starts from: the language, the paper, and
     * the bounds of this run on the pages of the PDF and on the bytes of the HTML page.
     *
     * <p>{@code esj view} renders with the same options, so that the files it writes beside
     * its page are the files this command writes for the same document.
     *
     * @param console  the streams and the options of this run
     * @param language the language of the rendering
     * @param size     the paper of the PDF
     * @return the options
     */
    static RenderOptions options(Console console, RenderLanguage language, PageSize size) {
        return RenderOptions.defaults().withLanguage(language).withPageSize(size)
                .withMaxPages(console.options().bounds().maxRenderPages())
                .withMaxHtmlBytes(console.options().bounds().maxOutputBytes());
    }

    /**
     * Renders the HTML page of a document, refusing a document of an edition the vendored
     * stylesheets do not render, and says nothing about what did not reach it: the caller
     * does, in the place it reports to.
     *
     * @param document the document
     * @param registry the registry of its edition
     * @param options  the options of the rendering
     * @param console  the streams and the options of this run
     * @return the page, with the report of the export it went through
     * @throws CliException where the edition is not rendered, a bound of this run was
     *                      reached, or the document cannot be rendered
     */
    static RenderResult html(SemanticDocument document, Registry registry,
                             RenderOptions options, Console console) {
        Registry stylesheets = Registry.en16931WithXrechnung();
        if (!stylesheets.describes(document.semanticModel())) {
            throw Editions.refuse(document, "the vendored visualization stylesheets render "
                    + stylesheets.semanticModel());
        }
        return render(() -> new HtmlRenderer(registry).renderWithReport(document, options),
                Bound.OUTPUT_BYTES, console);
    }

    /**
     * Writes a document as text, as {@code --text} writes it, held to the bound of this run
     * on the bytes it writes.
     *
     * @param document the document
     * @param registry the registry of its edition
     * @param language the language of the labels, the dates and the numbers
     * @param columns  how many characters a line takes
     * @param details  whether the text closes with further details
     * @param console  the streams and the options of this run
     * @return the text, in UTF-8
     * @throws CliException where the text is longer than the bound of this run
     */
    static byte[] text(SemanticDocument document, Registry registry, RenderLanguage language,
                       int columns, FurtherDetails details, Console console) {
        InvoiceText.Written written = InvoiceText.render(document, registry, language, columns,
                details == FurtherDetails.ALL);
        byte[] rendering = written.text().getBytes(StandardCharsets.UTF_8);
        long bound = console.options().bounds().maxOutputBytes();
        if (rendering.length > bound) {
            throw CliException.limit("the text is " + rendering.length + " bytes, more than the "
                    + bound + " bytes this run was given, so it was not written"
                    + console.options().bounds().hint(Bound.OUTPUT_BYTES));
        }
        reportNotPrinted(written.notPrinted(), "in the text", console);
        return rendering;
    }

    /**
     * Returns how many characters a line of the text takes: {@code --width} where it was
     * given, the {@code COLUMNS} of the environment where that is a number of 60 or more
     * — a terminal narrower than that is better served by the default than by a text squeezed
     * into it — and {@link InvoiceText#DEFAULT_WIDTH} otherwise.
     *
     * @param width   the {@code --width} of the command line, or {@code null}
     * @param console the streams and the options of this run, with its environment
     * @return the width
     * @throws CliException where {@code --width} is out of bounds
     */
    static int textWidth(Integer width, Console console) {
        if (width != null) {
            if (width < InvoiceText.MIN_WIDTH || width > InvoiceText.MAX_WIDTH) {
                throw CliException.input("--width takes a number of characters from "
                        + InvoiceText.MIN_WIDTH + " to " + InvoiceText.MAX_WIDTH + ", not "
                        + width);
            }
            return width;
        }
        return console.options().environment("COLUMNS").map(String::strip).map(value -> {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                return 0;
            }
        }).filter(value -> value >= 60 && value <= InvoiceText.MAX_WIDTH)
                .orElse(InvoiceText.DEFAULT_WIDTH);
    }

    /**
     * Renders the PDF of a document.
     *
     * @param document the document
     * @param registry the registry of its edition
     * @param options  the options of the rendering
     * @param console  the streams and the options of this run
     * @return the PDF, and the values of the document that are not on its pages
     * @throws CliException where a bound of this run was reached, the template does not
     *                      fit the document, or the document cannot be rendered
     */
    static Rendering pdf(SemanticDocument document, Registry registry, RenderOptions options,
                         Console console) {
        return render(() -> new PdfRenderer(registry).renderWithReport(document, options),
                Bound.RENDER_PAGES, console);
    }

    /**
     * Says on the error stream which terms of the document the letter leaves out, once each,
     * and how to have them printed. The list of such terms is closed and short, so the line
     * is as well. It says nothing where everything is printed.
     *
     * @param left    the values left out
     * @param where   where they are not, as the sentence says it
     * @param console the streams and the options of this run
     */
    private static void reportNotPrinted(List<NotPrinted> left, String where,
                                         Console console) {
        if (left.isEmpty()) {
            return;
        }
        String terms = left.stream().map(one -> one.path().term()).distinct()
                .collect(Collectors.joining(", "));
        console.information(left.size() + (left.size() == 1 ? " value is" : " values are")
                + " not " + where + ": " + terms
                + " (--details all prints " + (left.size() == 1 ? "it" : "them") + ")");
    }

    /**
     * Reads a branded template, and turns a template that is not one into an answer about
     * the command line rather than about the invoice.
     *
     * <p>A template belongs to the party that renders: it is configuration of this run and
     * not something a sender wrote, so a template that cannot be read leaves with
     * {@link ExitCode#INPUT} and the sentence of the renderer, which names the member of
     * the file it is about.
     */
    static RenderTemplate branded(String file) {
        try {
            return RenderTemplate.read(Path.of(file));
        } catch (TemplateException e) {
            throw CliException.input("cannot use the render template " + file + ": "
                    + e.getMessage(), e);
        }
    }

    /**
     * Runs a renderer and turns a document it refuses into an answer about the document.
     *
     * <p>A document of an edition of the semantic model this build does not describe is a
     * property of the input and not a defect of the tool, so it leaves with
     * {@link ExitCode#INPUT} and one line rather than as an internal error.
     *
     * <p>A rendering that runs past a bound of this run is the other way round — the pages
     * of the PDF, or the bytes of the HTML page, which is held to {@code --max-output-bytes}
     * as every other document this tool writes is: a bound of the run and no verdict on the
     * document, so it leaves with {@link ExitCode#LIMIT} like every other limit, and nothing
     * is written.
     *
     * <p>So is a value whose content is not of the shape its semantic data type asks for.
     * The HTML rendering is produced by a stylesheet that reads a typed value as the type
     * says, and content that is not a lexical form of that type stops it. That is a
     * statement about the document and not a defect of this tool either, and the message
     * of the engine underneath names the value, so it is passed on as it stands. A
     * document is read before it is rendered but not validated, and {@code esj validate}
     * is the command that says what is wrong with such a value.
     *
     * @param <T>       what the rendering produces
     * @param rendering the rendering to run
     * @param bound     the bound of this run the rendering is held to
     * @param console   the streams and the options of this run
     * @return what it produced
     */
    private static <T> T render(Supplier<T> rendering, Bound bound, Console console) {
        try {
            // A bound of this run, and no statement about the invoice: the same document
            // renders where more is allowed. The sentence that says how to raise it is the
            // one every other bound of this tool uses.
            return LimitRefusal.during(limit -> limit.getMessage()
                    + console.options().bounds().hint(bound), rendering);
        } catch (TemplateException e) {
            throw CliException.input("cannot render this document on this template: "
                    + e.getMessage(), e);
        } catch (IllegalArgumentException e) {
            throw CliException.input("cannot render this document: " + e.getMessage(), e);
        } catch (RenderContentException e) {
            throw CliException.input("cannot render this document: "
                    + e.getCause().getMessage(), e);
        }
    }

    /**
     * Reports what the export to the XR representation left behind.
     *
     * <p>The HTML rendering goes through that representation, so a value the representation
     * has no place for is a value the page does not show. Saying so is the difference between
     * a rendering a reader can rely on and one that quietly omits.
     */
    private void reportExportNotes(RenderResult result) {
        List<ExportNote> notes = result.report().notes();
        if (notes.isEmpty()) {
            return;
        }
        console.warning(notes.size() + (notes.size() == 1 ? " value of" : " values of")
                + " the document did not reach the HTML rendering");
        int printed = 0;
        for (ExportNote note : notes) {
            if (!console.options().verbose() && printed == NOTE_LINES) {
                console.diagnostic("  ... and " + (notes.size() - printed)
                        + " more; run with --verbose for all of them");
                return;
            }
            console.diagnostic("  " + note);
            printed++;
        }
    }

    /** Returns whether an option was written on this command line. */
    private boolean given(String option) {
        return spec.commandLine().getParseResult().hasMatchedOption(option);
    }

    /** Returns the language of a {@code --lang} token. */
    static RenderLanguage language(String token) {
        if ("de".equals(token)) {
            return RenderLanguage.GERMAN;
        }
        if ("en".equals(token)) {
            return RenderLanguage.ENGLISH;
        }
        throw CliException.input("--lang takes de or en, not '" + token + "'");
    }

    /**
     * Returns the page layout of a {@code --layout} token.
     *
     * <p>A layout the caller names wins over the one the template names, which is what a
     * caller who writes it on the command line means by writing it there.
     */
    private static Layout layout(String token) {
        for (Layout value : Layout.values()) {
            if (value.name().equalsIgnoreCase(token)) {
                return value;
            }
        }
        throw CliException.input("--layout takes generic or letter, not '" + token + "'");
    }

    /** Returns the choice of a {@code --details} token, which is the word a template writes. */
    static FurtherDetails details(String token) {
        return switch (token) {
            case "none" -> FurtherDetails.NONE;
            case "all" -> FurtherDetails.ALL;
            default -> throw CliException.input("--details takes none or all, not '" + token
                    + "'");
        };
    }

    /** Returns the look of a {@code --mark} token, which is the word a template writes. */
    private static InvoiceMark mark(String token) {
        return switch (token) {
            case "framed" -> InvoiceMark.FRAMED;
            case "plain" -> InvoiceMark.PLAIN;
            case "none" -> InvoiceMark.OMIT;
            default -> throw CliException.input("--mark takes framed, plain or none, not '"
                    + token + "'");
        };
    }
}

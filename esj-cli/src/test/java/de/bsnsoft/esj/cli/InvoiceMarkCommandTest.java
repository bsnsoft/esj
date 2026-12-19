package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The mark of a hybrid invoice from the command line: who decides how it is drawn, and which
 * documents it is left out of.
 *
 * <p>{@code esj render --embed} makes a statement for its caller, so the half of this test
 * that matters is the one about the documents: an attached invoice {@code esj validate} does
 * not call valid, or one that does not carry all of the document, leaves the mark out, and the
 * run says so and changes nothing else. What the mark looks like and where it stands is
 * checked in {@code esj-render}.
 */
class InvoiceMarkCommandTest {

    private static final String EXAMPLE = "examples/standard-invoice.esj.json";

    private static final String TEMPLATES = "examples/templates/";

    private static final String EXTENSION = "conformance/kosit/business-cases/extension/";

    /** What every warning about a mark that was left out begins with. */
    private static final String LEFT_OUT = "warning: the mark of a hybrid invoice was left out,"
            + " because the attached invoice ";

    private static final String MORE = "; esj validate over the written file says more";

    /** What a run says whose letter leaves something out. */
    private static final String NOT_ON_THE_PAGES = "info: 5 values are not on the pages: BT-24,"
            + " BT-49, BT-56, BT-57, BT-58 (--details all prints them)\n";

    @TempDir
    private Path directory;

    /** One command writes the pages, the invoice into them, and the mark that says so. */
    @Test
    void aHybridInvoiceCarriesTheMarkInAFrame() {
        String invoice = Fixtures.file(directory, EXAMPLE);

        Cli.Run unnamed = embed(invoice);
        assertEquals(NOT_ON_THE_PAGES, unnamed.err(), "no word about the mark");
        assertTrue(marked(unnamed.out()), "the mark is on the first page");
        assertArrayEquals(embed(invoice, "--mark", "framed").out(), unnamed.out(),
                "in a frame, which is the default");

        Cli.Run plain = embed(invoice, "--mark", "plain");
        assertTrue(marked(plain.out()), "without a frame the words are the same");
        assertFalse(Arrays.equals(unnamed.out(), plain.out()), "and the page is another one");

        assertFalse(marked(embed(invoice, "--mark", "none").out()), "and none is none");
        assertTrue(marked(embed(invoice, "--layout", "generic").out()),
                "the generic layout carries it too");
    }

    /**
     * The link over the mark is an annotation, and an annotation is one of the places a PDF
     * can carry a file in. This one carries none: {@code inspect} and {@code validate} say of
     * the file what they say of the one without a mark, apart from its length and its digest.
     */
    @Test
    void theLinkOfTheMarkIsNoAttachmentAndNoFinding() throws IOException {
        String invoice = Fixtures.file(directory, EXAMPLE);
        byte[] marked = embed(invoice).out();
        byte[] without = embed(invoice, "--mark", "none").out();
        try (PDDocument document = Loader.loadPDF(marked)) {
            assertEquals("Link", document.getPage(0).getAnnotations().get(0).getSubtype(),
                    "the mark brings an annotation");
        }

        for (String command : List.of("inspect", "validate")) {
            List<String> said = new ArrayList<>();
            for (byte[] pdf : List.of(marked, without)) {
                Cli.Run run = Cli.run(command, Fixtures.write(directory, "hybrid.pdf", pdf));
                assertEquals(command.equals("validate") ? ExitCode.SUCCESS
                        : ExitCode.INDETERMINATE, run.exitCode(), run.err());
                said.add(run.text().replace(String.valueOf(pdf.length), "<length>"));
            }
            assertEquals(said.get(1), said.get(0), command);
        }
    }

    /** The word of the command line wins over the one of the template. */
    @Test
    void theCommandLineWinsOverTheTemplate() {
        String invoice = Fixtures.file(directory, EXAMPLE);
        String none = template("none");
        String plain = template("plain");

        assertFalse(marked(embed(invoice, "--template", none).out()), "the template says none");
        assertTrue(marked(embed(invoice, "--template", none, "--mark", "framed").out()),
                "and the command line framed");
        assertArrayEquals(embed(invoice, "--mark", "plain").out(),
                embed(invoice, "--template", plain).out(), "the template says plain");
        assertFalse(marked(embed(invoice, "--template", plain, "--mark", "none").out()),
                "and the command line none");

        Path examples = Fixtures.directory(directory, TEMPLATES);
        assertTrue(marked(embed(invoice, "--template",
                examples.resolve("letter.json").toString()).out()), "the example letter");
    }

    @Test
    void aWordItDoesNotKnowIsRefused() {
        Cli.Run refused = Cli.run("render", Fixtures.file(directory, EXAMPLE), "--embed", "cii",
                "--mark", "stamp", "--out", "-");

        assertEquals(ExitCode.INPUT, refused.exitCode());
        assertTrue(refused.err().contains("--mark takes framed, plain or none, not 'stamp'"),
                refused.err());
    }

    /**
     * A rendering nothing is embedded into carries no mark, whatever the command line or the
     * template says, and a run that asks for one is told so.
     */
    @Test
    void aRenderingWithoutAnInvoiceInItIsNeverMarked() {
        String invoice = Fixtures.file(directory, EXAMPLE);
        for (List<String> form : List.of(List.<String>of(), List.of("--html"),
                List.of("--text"))) {
            Cli.Run without = render(invoice, form.toArray(String[]::new));
            List<String> asking = new ArrayList<>(form);
            asking.addAll(List.of("--mark", "plain"));
            Cli.Run with = render(invoice, asking.toArray(String[]::new));

            assertArrayEquals(without.out(), with.out(), form + ": the same rendering");
            assertTrue(with.err().contains("this run embeds nothing; the rendering is the same"),
                    form + ": " + with.err());
            assertFalse(without.err().contains("--mark"), form + ": " + without.err());
        }
        Cli.Run pages = render(invoice);
        assertFalse(marked(pages.out()), "the pages alone");
        assertArrayEquals(pages.out(), render(invoice, "--template", template("framed")).out(),
                "and the pages alone on a template that asks for the mark");
    }

    /**
     * The mark says that the file carries the invoice to EN 16931, and an amount due that is
     * not the sum of the totals is no invoice to EN 16931. Everything else of the run stays:
     * the file is the one {@code --mark none} writes, and the exit code is 0.
     */
    @Test
    void aWrongSumLeavesTheMarkOutAndNothingElse() {
        String wrong = changed("\"/BG-22/BT-115\": \"2915.5\"", "\"/BG-22/BT-115\": \"2900\"");

        Cli.Run run = embed(wrong);
        assertEquals(LEFT_OUT + "is not valid: BR-CO-16" + MORE + "\n" + NOT_ON_THE_PAGES,
                run.err());
        assertFalse(marked(run.out()), "no mark on it");

        Cli.Run without = embed(wrong, "--mark", "none");
        assertArrayEquals(without.out(), run.out(), "and the file is the one without a mark");
        assertEquals(NOT_ON_THE_PAGES, without.err(),
                "a run that draws no mark weighs nothing");
        assertEquals(NOT_ON_THE_PAGES, embed(wrong, "--template", template("none")).err(),
                "nor does one whose template says so");
        assertFalse(marked(embed(wrong, "--mark", "framed").out()),
                "asking for the mark does not make it true");
    }

    /** A value that is not of its type counts as a broken rule does. */
    @Test
    void aValueOfTheWrongFormLeavesTheMarkOutToo() {
        String wrong = changed("\"/BT-9\": \"2026-03-05\"", "\"/BT-9\": \"2026-02-30\"");

        Cli.Run run = embed(wrong);
        assertTrue(run.err().startsWith(LEFT_OUT + "is not valid: CII-DT-097"), run.err());
        assertFalse(marked(run.out()), "no mark on it");
    }

    /**
     * The profile a document names has rules of its own, and they count. An XRechnung without
     * the buyer reference is an invoice to EN 16931 and no XRechnung: nothing but the
     * Schematron of that profile says so, and {@code esj validate} refuses the file over it.
     */
    @Test
    void aRuleOfTheNamedProfileLeavesTheMarkOut() {
        assertTrue(marked(embed(xrechnung(true)).out()), "an XRechnung carries the mark");

        Cli.Run run = embed(xrechnung(false));

        assertTrue(run.err().startsWith(LEFT_OUT + "is not valid: BR-DE-15" + MORE + "\n"),
                run.err());
        assertFalse(marked(run.out()), "no mark on it");
        assertEquals(ExitCode.VALIDATION, validated(run.out()).exitCode());
    }

    /**
     * An attachment that lost a part of the document is not the invoice the pages show, even
     * where it is valid: a cross industry invoice has room for one preceding invoice.
     */
    @Test
    void anInvoiceTheSyntaxDoesNotHoldWholeIsNotMarked() {
        String two = changed("\"/BG-4/BT-27\"", "\"/BG-3/0/BT-25\": \"RE-2026-0017\","
                + " \"/BG-3/1/BT-25\": \"RE-2026-0021\", \"/BG-4/BT-27\"");

        Cli.Run run = embed(two);

        assertTrue(run.err().startsWith(LEFT_OUT + "does not carry all of the document;"
                + " left behind: /BG-3/1/BT-25\n"), run.err());
        assertFalse(marked(run.out()), "no mark on it");
        assertEquals(ExitCode.SUCCESS, validated(run.out()).exitCode(), "valid, and half of it");
    }

    /**
     * The check is a service to the page, so it never costs the page: where it runs into a
     * bound of the run, here the one on the bytes of an XML, the mark is left out and the rest
     * of the run is the one without it.
     */
    @Test
    void aCheckThatReachesALimitCostsTheMarkAndNotTheRendering() {
        String invoice = Fixtures.file(directory, EXAMPLE);

        Cli.Run run = embed(invoice, "--max-input-bytes", "8k");

        assertEquals(LEFT_OUT + "was not checked to the end within the limits of this run" + MORE
                + "\n" + NOT_ON_THE_PAGES, run.err());
        assertArrayEquals(embed(invoice, "--mark", "none").out(), run.out());
    }

    /** However much is wrong with a document, the warning stays one line of a few names. */
    @Test
    void theWarningNamesABoundedNumberOfRules() {
        Cli.Run run = embed(Fixtures.file(directory,
                "examples/invalid/arithmetic-mismatch.esj.json"));

        assertEquals(LEFT_OUT + "is not valid: BR-48, BR-CO-16, BR-CO-25,"
                + " BR-CO-26, BR-Z-02 and 1 more" + MORE + "\n"
                + "info: 1 value is not on the pages: BT-24 (--details all prints it)\n",
                run.err());
    }

    /**
     * The levels are the ones the profile of BT-24 has for a cross industry invoice, which
     * is what is attached. The XRechnung extension profile lets an invoice with third party
     * payments break the sum of BR-CO-16 in one syntax and not in the other: the cross
     * industry invoice that does so is valid and carries the mark. The UBL invoice of the same
     * profile states those payments, which have no place in a cross industry invoice, and what
     * is left of it breaks the sum.
     */
    @Test
    void theLevelsAreTheOnesOfTheAttachedSyntax() {
        Cli.Run levelled = extended("04.05a-INVOICE_uncefact.xml");
        assertFalse(levelled.err().contains("the mark of a hybrid invoice"), levelled.err());
        assertTrue(marked(levelled.out()), "the rule is no fatal one of this profile");
        assertEquals(ExitCode.SUCCESS, validated(levelled.out()).exitCode(),
                "and the file is valid");

        Cli.Run strict = extended("05.01a-INVOICE_ubl.xml");
        assertTrue(strict.err().contains(LEFT_OUT + "does not carry all of the document; left"
                + " behind: /BG-DEX-09/0/BT-DEX-001,"), strict.err());
        assertFalse(marked(strict.out()), "no mark on it");
        assertEquals(ExitCode.VALIDATION, validated(strict.out()).exitCode(),
                "a file this tool then calls invalid");
    }

    /**
     * A term its registry keeps out of every syntax is no loss. The run that loads the registry
     * knows that and draws the mark; the one that does not sees terms that stayed behind.
     */
    @Test
    void aTermLeftBehindByDesignIsNoLoss() {
        String gross = Fixtures.file(directory, "examples/b2c-gross.esj.json");

        assertTrue(marked(embed(gross, "--extension", "b2c").out()), "by design");

        Cli.Run run = embed(gross);
        assertTrue(run.err().contains(LEFT_OUT + "does not carry all of the document; left"
                + " behind: /BT-B2C-010, "), run.err());
        assertFalse(marked(run.out()), "no mark on it");
    }

    /** A document no container can be declared for is refused without a word of the mark. */
    @Test
    void aDocumentThatCannotBeEmbeddedIsRefusedAsBefore() {
        String unnamed = changed("\"/BG-2/BT-24\": \"urn:cen.eu:en16931:2017\"",
                "\"/BG-2/BT-24\": \"urn:example:no-profile\"");

        Cli.Run refused = Cli.run("render", unnamed, "--embed", "cii", "--out", "-");
        assertEquals(ExitCode.INPUT, refused.exitCode(), refused.err());
        assertFalse(refused.err().contains("mark"), refused.err());
    }

    /** Embeds an instance of the extension profile with the registry it needs. */
    private Cli.Run extended(String instance) {
        return embed(Fixtures.write(directory, instance, Fixtures.bytes(EXTENSION + instance)),
                "--extension", "xrechnung");
    }

    /** Runs {@code esj validate} over a hybrid invoice, with the extension it carries. */
    private Cli.Run validated(byte[] pdf) {
        return Cli.run("validate", Fixtures.write(directory, "written.pdf", pdf),
                "--extension", "xrechnung");
    }

    /** Runs {@code esj render --embed cii} to the standard output, which has to succeed. */
    private static Cli.Run embed(String invoice, String... more) {
        List<String> options = new ArrayList<>(List.of("--embed", "cii"));
        options.addAll(List.of(more));
        return render(invoice, options.toArray(String[]::new));
    }

    private static Cli.Run render(String invoice, String... more) {
        List<String> command = new ArrayList<>(List.of("render", invoice, "--out", "-"));
        command.addAll(List.of(more));
        Cli.Run run = Cli.runWith(Map.of(), command.toArray(String[]::new));
        assertEquals(ExitCode.SUCCESS, run.exitCode(), command + ": " + run.err());
        return run;
    }

    /** Writes the standard example with one of its members replaced. */
    private String changed(String member, String with) {
        String text = Fixtures.text(EXAMPLE);
        assertTrue(text.contains(member), "the example carries " + member);
        return Fixtures.write(directory, "changed.esj.json",
                text.replace(member, with).getBytes(StandardCharsets.UTF_8));
    }

    /** Writes the standard example as an XRechnung, with its buyer reference or without. */
    private String xrechnung(boolean reference) {
        return Fixtures.write(directory, "xrechnung.esj.json", Fixtures.text(EXAMPLE)
                .replace("\"/BG-2/BT-24\": \"urn:cen.eu:en16931:2017\"",
                        "\"/BG-2/BT-23\": \"urn:fdc:peppol.eu:2017:poacc:billing:01:1.0\","
                                + " \"/BG-2/BT-24\": \"urn:cen.eu:en16931:2017#compliant"
                                + "#urn:xeinkauf.de:kosit:xrechnung_3.0\"")
                .replace(reference ? "" : "\"/BT-10\": \"KOST-4711\",", "")
                .getBytes(StandardCharsets.UTF_8));
    }

    /** Writes a template that says nothing but how the mark is drawn. */
    private String template(String mark) {
        return Fixtures.write(directory, "mark-" + mark + ".json",
                ("{\"template\": \"esj-render-template/0.1\", \"mark\": \"" + mark + "\"}")
                        .getBytes(StandardCharsets.UTF_8));
    }

    /** Tells whether the first page of a rendering carries the words of the mark. */
    static boolean marked(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(1);
            return stripper.getText(document).contains("EN 16931:2017 via ESJ");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

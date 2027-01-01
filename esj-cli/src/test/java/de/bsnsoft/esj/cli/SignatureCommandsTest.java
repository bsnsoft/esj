package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.check.internal.Deadline;
import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.Loaded;
import de.bsnsoft.esj.internal.report.Text;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.PageSize;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.internal.ReportOptions;
import de.bsnsoft.esj.render.internal.ReportRenderer;
import de.bsnsoft.esj.sign.SignatureReason;
import de.bsnsoft.esj.sign.SignatureResult;
import de.bsnsoft.esj.sign.SignatureStatus;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code esj keys}, {@code esj sign}, the signing options of the commands that write XML, and
 * {@code esj validate --check-signature} against a DNS server of the test's own.
 */
class SignatureCommandsTest {

    private static final String VECTORS = "conformance/signature/";

    /** The published key of the vectors, as a record. */
    private static final String RECORD =
            "v=ESJ1; k=ed25519; p=11qYAYKxCrfVS/7TyWQHOg7hcvPapiMlrwIaaPcHURo=";

    /** The private half of it, which no output of any command may hold. */
    private static final String SECRET = "nWGxne/9WmC6hEr0kuwsxERJxWl7MmkZcDusAxyuf2A=";

    private static final String KEY_NAME = "2027a._esj.example.de";

    private static final String POLICY_NAME = "_esj.example.de";

    private static final List<String> ALL = List.of("v=ESJ1; all=2027-02-01");

    @TempDir
    private Path directory;

    private String file(String name) {
        return Fixtures.file(directory, VECTORS + name);
    }

    private String key() {
        return file("throwaway-key.pem");
    }

    private Cli.Run validate(TestDns dns, String file, String... more) {
        List<String> line = new ArrayList<>(List.of("validate", "--check-signature",
                "--dns-server", dns.option(), "--received", "2027-03-01", file));
        line.addAll(List.of(more));
        return Cli.run(line.toArray(String[]::new));
    }

    private static String signatureOf(Cli.Run run) {
        String text = run.text();
        int at = text.indexOf("\nSignature:");
        assertTrue(at > 0, text);
        return text.substring(at + 1);
    }

    @Test
    void theStatusIsPrintedAndADoubtIsTheExitCode() {
        record Row(String file, Map<String, List<String>> records, String status, int exit) {
        }
        List<Row> rows = List.of(
                new Row("signed-ubl.xml", Map.of(KEY_NAME, List.of(RECORD)), "intact", 0),
                new Row("signed-cii.xml", Map.of(KEY_NAME, List.of(RECORD)), "intact", 0),
                new Row("signed-by-another.xml", Map.of("k1._esj.other.example", List.of(RECORD)),
                        "intact", 0),
                new Row("changed-domain.xml", Map.of("2027a._esj.example.com", List.of(RECORD)),
                        "broken", 10),
                new Row("signed-ubl.xml", Map.of(), "key-unknown", 10),
                new Row("signed-ubl.xml", Map.of(KEY_NAME, List.of("v=ESJ1; k=ed25519; p=")),
                        "key-not-valid", 10),
                new Row("invoice-ubl.xml", Map.of(POLICY_NAME, ALL), "missing", 10),
                new Row("signed-by-another.xml", Map.of("k1._esj.other.example", List.of(RECORD),
                        POLICY_NAME, ALL), "missing", 10),
                new Row("invoice-ubl.xml", Map.of(), "unsigned", 0),
                new Row("version-2.xml", Map.of(), "not-checked", 10),
                // An amount was changed, and the total no longer adds up: that is the verdict.
                new Row("changed-value.xml", Map.of(KEY_NAME, List.of(RECORD)), "broken", 1));
        for (Row row : rows) {
            try (TestDns dns = new TestDns(row.records())) {
                Cli.Run run = validate(dns, file(row.file()));
                assertEquals(row.exit(), run.exitCode(), row + run.text() + run.err());
                assertTrue(signatureOf(run).startsWith("Signature:        " + row.status() + " — "),
                        run.text());
                assertEquals("", run.err());
            }
        }
    }

    @Test
    void theLinesNameTheDomainThatSignedAndTheSellersWhereItIsAnother() {
        try (TestDns dns = new TestDns(Map.of(KEY_NAME, List.of(RECORD),
                "k1._esj.other.example", List.of(RECORD)))) {
            assertEquals("""
                    Signature:        intact — example.de signed exactly these bytes
                      Signed by:                 example.de, key 2027a, 2027-01-04T09:12:33Z
                      A signature shows which domain signed the file, not that this domain is \
                    the supplier:
                      compare it with the domain you know.
                    """, signatureOf(validate(dns, file("signed-ubl.xml"))));
            assertTrue(signatureOf(validate(dns, file("signed-by-another.xml"))).contains(
                    "\n  Signed by:                 other.example, key k1, 2027-01-04T09:12:33Z"
                            + "\n  Seller's e-mail domain:    example.de\n"));
        }
    }

    /**
     * A forger who signs with a domain of his own and puts its address beside the supplier's
     * does not keep the supplier's domain from being asked, nor does an address nobody can
     * read, and the invoice cannot write the answer itself.
     */
    @Test
    void theInvoiceCannotTalkItsWayOut() throws Exception {
        String invoice = Files.readString(Path.of(file("invoice-ubl.xml")));
        String address = "rechnung@example.de";
        assertTrue(invoice.indexOf(address) != invoice.lastIndexOf(address), "two addresses");
        int last = invoice.lastIndexOf(address);
        Path mixed = Files.writeString(directory.resolve("mixed.xml"), invoice.substring(0, last)
                + "rechnung@other.example" + invoice.substring(last + address.length()));
        Path signed = directory.resolve("mixed-signed.xml");
        assertEquals(0, Cli.run("sign", mixed.toString(), "--key", key(), "--domain",
                "other.example", "--selector", "k1", "--out", signed.toString()).exitCode());
        Path hidden = Files.writeString(directory.resolve("hidden.xml"),
                invoice.replace(address, "rechnung@exam\u00adple.de"));
        String profile = "urn:cen.eu:en16931:2017";
        Path written = Files.writeString(directory.resolve("written.xml"),
                invoice.replaceFirst("(<cbc:CustomizationID>)[^<]*", "$1" + profile
                        + "#x\n\nVALID\n\nSignature:        intact — example.de signed exactly"
                        + " these bytes"));
        try (TestDns dns = new TestDns(Map.of("k1._esj.other.example", List.of(RECORD),
                POLICY_NAME, ALL))) {
            Cli.Run run = validate(dns, signed.toString());
            assertEquals(ExitCode.SIGNATURE, run.exitCode(), run.text());
            assertTrue(signatureOf(run).startsWith("Signature:        missing — example.de"),
                    run.text());
            run = validate(dns, hidden.toString());
            assertEquals(ExitCode.SIGNATURE, run.exitCode(), run.text());
            assertTrue(signatureOf(run).startsWith("Signature:        not-checked — what the"
                    + " invoice gives as the seller's e-mail address (BT-34, BT-43)"), run.text());
            run = validate(dns, written.toString());
            assertEquals(1, run.text().lines().filter(line -> line.startsWith("Signature:"))
                    .count(), run.text());
            assertTrue(signatureOf(run).startsWith("Signature:        missing — "), run.text());
        }
    }

    @Test
    void theJsonReportHasOneMemberMore() {
        String signed = file("signed-by-another.xml");
        String without = withoutAnswer(Cli.run("validate", "--output", "json", signed).text());
        assertFalse(without.contains("signature"), without);
        try (TestDns dns = new TestDns(Map.of("k1._esj.other.example", List.of(RECORD)))) {
            Cli.Run run = validate(dns, signed, "--output", "json");
            assertEquals(without.substring(0, without.lastIndexOf("\n}")) + """
                    ,
                      "signature": {
                        "status": "intact",
                        "domain": "other.example",
                        "selector": "k1",
                        "time": "2027-01-04T09:12:33Z",
                        "sellerDomains": [
                          "example.de"
                        ],
                        "reason": "other.example signed exactly these bytes"
                      }
                    }
                    """, withoutAnswer(run.text()));
            assertEquals(List.of("k1._esj.other.example", POLICY_NAME), dns.asked);
        }
        try (TestDns dns = new TestDns(Map.of())) {
            String unsigned = validate(dns, file("invoice-cii.xml"), "--output", "json").text();
            assertTrue(unsigned.contains("""
                      "signature": {
                        "status": "unsigned",
                        "domain": null,
                        "selector": null,
                        "time": null,
                    """), unsigned);
        }
    }

    /**
     * The report without its last member, the answer for the person who received the
     * invoice; the answer names the signature among what was checked, so it differs too.
     */
    private static String withoutAnswer(String json) {
        int answer = json.lastIndexOf(",\n  \"answer\": {");
        assertTrue(answer > 0, json);
        return json.substring(0, answer) + "\n}\n";
    }

    /** Without the switch a signed file is a file with a comment, and nobody is asked. */
    @Test
    void withoutTheSwitchNothingChanges() {
        Cli.Run unsigned = Cli.run(Fixtures.bytes(VECTORS + "invoice-ubl.xml"), "validate", "-");
        for (String file : List.of("signed-ubl.xml", "changed-domain.xml", "two-signatures.xml")) {
            Cli.Run signed = Cli.run(Fixtures.bytes(VECTORS + file), "validate", "-");
            assertEquals(ExitCode.SUCCESS, signed.exitCode());
            assertEquals(unsigned.text(), signed.text());
        }
        try (TestDns dns = new TestDns(Map.of())) {
            Cli.Run run = Cli.run(Fixtures.bytes(VECTORS + "signed-ubl.xml"), "validate", "-",
                    "--dns-server", dns.option());
            assertEquals(unsigned.text(), run.text());
            assertTrue(run.err().contains("belong to --check-signature"), run.err());
            assertEquals(List.of(), dns.asked);
        }
    }

    @Test
    void everyOtherCodeWinsOverADoubt() {
        try (TestDns dns = new TestDns(Map.of())) {
            String signed = file("signed-ubl.xml");
            assertEquals(ExitCode.SIGNATURE, validate(dns, signed).exitCode());
            assertEquals(ExitCode.INDETERMINATE,
                    validate(dns, signed, "--no-syntax").exitCode());
            assertEquals(ExitCode.OUTPUT, validate(dns, signed, "--report",
                    directory.resolve("nowhere").resolve("report.html").toString()).exitCode());
            assertEquals(ExitCode.INPUT, Cli.run("validate", "--check-signature",
                    file("signed-ubl.xml") + ".gone").exitCode());
        }
    }

    @Test
    void anEsjDocumentCarriesNoSignature() {
        Cli.Run run = Cli.run("validate", "--check-signature",
                Fixtures.file(directory, "examples/standard-invoice.esj.json"));
        assertEquals(ExitCode.INPUT, run.exitCode());
        assertEquals("", run.text());
        assertTrue(run.err().contains("is an ESJ document, and only the XML"), run.err());
    }

    @Test
    void anOptionThatIsNotWrittenRightIsRefusedBeforeAnythingIsRead() {
        for (List<String> options : List.of(List.of("--dns-server", "dns.example.de"),
                List.of("--dns-server", "192.0.2.53:0"), List.of("--received", "1.2.2027"),
                List.of("--received", "2027-02-30"))) {
            List<String> line = new ArrayList<>(List.of("validate", "--check-signature", "gone"));
            line.addAll(options);
            Cli.Run run = Cli.run(line.toArray(String[]::new));
            assertEquals(ExitCode.INPUT, run.exitCode());
            assertTrue(run.err().contains(options.get(0) + " takes "), run.err());
        }
    }

    /** A server that does not answer costs the signature its answer and nothing else. */
    @Test
    void theVerdictDoesNotWaitForTheDns() {
        try (TestDns dns = new TestDns(Map.of(KEY_NAME, List.of(), POLICY_NAME, List.of()))) {
            Cli.Run run = validate(dns, file("signed-ubl.xml"), "--max-runtime", "30s");
            assertEquals(ExitCode.SIGNATURE, run.exitCode(), run.err());
            assertTrue(run.text().contains("\nVALID\n"), run.text());
            assertTrue(signatureOf(run).startsWith("Signature:        not-checked — "),
                    run.text());
            assertTrue(signatureOf(run).contains("example.de, key 2027a"), run.text());
        }
    }

    @Test
    void timeThatIsUpCostsTheSignatureItsAnswerAlone() {
        try (TestDns dns = new TestDns(Map.of(KEY_NAME, List.of()))) {
            Console console = new Console(InputStream.nullInputStream(),
                    OutputStream.nullOutputStream(), OutputStream.nullOutputStream(),
                    new GlobalOptions());
            SignatureRun run = SignatureRun.of(true, dns.option(), null, console).orElseThrow();
            for (Map.Entry<String, SignatureReason> file : Map.of(
                    "signed-ubl.xml", SignatureReason.OUT_OF_TIME,
                    // What a file says of itself needs no DNS.
                    "two-signatures.xml", SignatureReason.SEVERAL_SIGNATURES).entrySet()) {
                Input input = new Input("input", Fixtures.bytes(VECTORS + file.getKey()));
                Loaded loaded = Loaded.read(input, null, Options.extension(null), console);
                SignatureResult result = run.check(input, loaded,
                        Deadline.of(Duration.ofSeconds(2))).result();
                assertEquals(file.getValue(), result.reason());
                assertEquals(List.of("example.de"), result.sellerDomains());
            }
        }
    }

    @Test
    void theReportCarriesTheAnswerInBothLanguagesAndForms() throws Exception {
        try (TestDns dns = new TestDns(Map.of("k1._esj.other.example", List.of(RECORD),
                POLICY_NAME, ALL))) {
            String signed = file("signed-by-another.xml");
            for (String language : List.of("de", "en")) {
                Path html = directory.resolve(language + ".html");
                assertEquals(ExitCode.SIGNATURE, validate(dns, signed, "--report",
                        html.toString(), "--report-lang", language, "--no-invoice").exitCode());
                String page = Files.readString(html);
                for (String expected : "de".equals(language)
                        ? List.of("Domain-Signatur", "ist stattdessen von other.example signiert",
                                "other.example, Schlüssel k1, 2027-01-04T09:12:33Z",
                                "E-Mail-Domain des Verkäufers",
                                "mit der bekannten Domain vergleichen")
                        : List.of("Domain signature", "is signed by other.example instead",
                                "other.example, key k1, 2027-01-04T09:12:33Z",
                                "Seller&#39;s e-mail domain", "with the domain you know")) {
                    assertTrue(page.contains(expected), () -> expected + " in " + page);
                }
                // The verdict of a forged invoice is VALID, so the answer about the
                // signature stands under it and not only at the end of the table.
                int answer = page.indexOf("other.example");
                assertTrue(answer > page.indexOf("VALID") && answer < page.indexOf("<table"),
                        page);
                Path pdf = directory.resolve(language + ".pdf");
                assertEquals(ExitCode.SIGNATURE, validate(dns, signed, "--report",
                        pdf.toString(), "--report-lang", language, "--no-invoice").exitCode());
                String pages;
                try (PDDocument document = Loader.loadPDF(Files.readAllBytes(pdf))) {
                    pages = new PDFTextStripper().getText(document);
                }
                assertTrue(pages.contains("other.example"), pages);
                String title = "de".equals(language) ? "Domain-Signatur:" : "Domain signature:";
                assertTrue(pages.contains(title), pages);
                assertTrue(pages.contains("de".equals(language) ? "Domain-Signatur"
                        : "Domain signature"), pages);
            }
        }
    }

    /** The English of the report is the sentence of the library, for every reason. */
    @Test
    void theReportSaysWhatTheLibrarySays() {
        ReportRenderer renderer = new ReportRenderer(Registry.en16931());
        ReportOptions options = new ReportOptions(RenderLanguage.ENGLISH, false,
                Optional.empty(), PageSize.A4);
        ReportOptions german = new ReportOptions(RenderLanguage.GERMAN, false,
                Optional.empty(), PageSize.A4);
        for (SignatureReason reason : SignatureReason.values()) {
            List<String> arguments = new ArrayList<>();
            for (int i = 1; i <= reason.arguments(); i++) {
                arguments.add("argument-" + i);
            }
            SignatureResult result = new SignatureResult(reason, arguments,
                    Optional.of("example.de"), Optional.of("2027a"),
                    Optional.of(Instant.parse("2027-01-04T09:12:33Z")), List.of());
            ValidationOutcome outcome = Outcome.with(empty(),
                    new SignatureOutcome(result, true).block());
            String page = renderer.html(outcome, null, options);
            assertTrue(page.contains((result.status().token() + " — " + result.message())
                    .replace("'", "&#39;")), () -> reason + ": " + page);
            String seite = renderer.html(outcome, null, german);
            for (String argument : arguments) {
                assertTrue(seite.contains(argument), () -> reason + ": " + seite);
            }
            assertEquals(result.status() == SignatureStatus.INTACT
                    || reason == SignatureReason.SIGNED_BY_ANOTHER, page.contains("Signed by"));
        }
    }

    private static ValidationOutcome empty() {
        return new ValidationOutcome(new ValidationOutcome.Identity("input",
                Text.words("UBL"), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), List.of(), "esj"), List.of(),
                Optional.empty(), Optional.empty(), List.of(), List.of());
    }

    /**
     * The signature is a comment to everything that reads an invoice: both readers build the
     * same document, and both validation packs of this build accept it as before.
     */
    @Test
    void aSignedInvoiceIsTheSameInvoice() {
        String key = key();
        for (String invoice : List.of(VECTORS + "invoice-ubl.xml", VECTORS + "invoice-cii.xml",
                "conformance/kosit/business-cases/standard/01.01a-INVOICE_ubl.xml",
                "conformance/kosit/business-cases/standard/01.01a-INVOICE_uncefact.xml")) {
            byte[] xml = Fixtures.bytes(invoice);
            byte[] signed = Cli.run(xml, "sign", "-", "--key", key, "--domain", "example.de",
                    "--selector", "2027a").out();
            assertTrue(signed.length > xml.length, invoice);
            for (String importer : List.of("streaming", "xslt")) {
                assertEquals(Cli.run(xml, "canonicalize", "--digest", "--importer", importer, "-")
                                .text().lines().filter(line -> line.contains("semantic")).toList(),
                        Cli.run(signed, "canonicalize", "--digest", "--importer", importer, "-")
                                .text().lines().filter(line -> line.contains("semantic")).toList(),
                        invoice);
            }
            for (String pack : List.of("xrechnung/3.0.2/2026-10-12",
                    "xrechnung/3.0.2/2026-08-31")) {
                Cli.Run run = Cli.run(signed, "validate", "--pack", pack, "-");
                assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
                assertEquals(Cli.run(xml, "validate", "--pack", pack, "-").text(), run.text());
            }
        }
    }

    @Test
    void signingWritesThePublishedBytes() throws Exception {
        String key = key();
        String[] options = {"--key", key, "--domain", "example.de", "--selector", "2027a",
            "--time", "2027-01-04T09:12:33Z"};
        byte[] expected = Fixtures.bytes(VECTORS + "signed-ubl.xml");
        Path out = directory.resolve("out.xml");
        Cli.Run toFile = Cli.run(with(options, "sign", file("invoice-ubl.xml"), "--out",
                out.toString()));
        assertEquals(ExitCode.SUCCESS, toFile.exitCode(), toFile.err());
        assertEquals("", toFile.text() + toFile.err());
        assertArrayEquals(expected, Files.readAllBytes(out));
        assertArrayEquals(expected, Cli.run(Fixtures.bytes(VECTORS + "invoice-ubl.xml"),
                with(options, "sign", "-")).out());
    }

    @Test
    void whatCannotBeSignedSaysWhatToDo() {
        String key = key();
        String[] options = {"--key", key, "--domain", "example.de", "--selector", "2027a"};
        record Refusal(String file, int code, String says) {
        }
        for (Refusal refusal : List.of(
                new Refusal("conformance/pdf/factur-x.pdf", ExitCode.UNSUPPORTED,
                        "is signed before it goes in: esj embed and esj render --embed cii"),
                new Refusal("examples/standard-invoice.esj.json", ExitCode.INPUT,
                        "esj convert --to cii or --to ubl writes it as XML and signs that"),
                new Refusal(VECTORS + "signed-ubl.xml", ExitCode.INPUT, "is signed already"),
                new Refusal(VECTORS + "latin-1.xml", ExitCode.INPUT, "written in UTF-8"),
                new Refusal("dist/inputs/truncated.xml", ExitCode.INPUT, "not well-formed XML"))) {
            Cli.Run run = Cli.run(with(options, "sign", Fixtures.file(directory, refusal.file())));
            assertEquals(refusal.code(), run.exitCode(), run.err());
            assertEquals("", run.text());
            assertTrue(run.err().contains(refusal.says()), run.err());
        }
        String invoice = file("invoice-ubl.xml");
        for (List<String> wrong : List.of(List.of("--domain", "Example.de"),
                List.of("--selector", "a.b"), List.of("--time", "2027-01-04T09:12:33+01:00"),
                List.of("--time", "2027-01-04T09:12:33.5Z"), List.of("--time", "today"),
                List.of("--key", invoice), List.of("--key", "gone.pem"))) {
            List<String> line = new ArrayList<>(List.of("sign", invoice));
            for (String option : List.of("--key", "--domain", "--selector")) {
                if (!wrong.get(0).equals(option)) {
                    line.addAll(List.of(option, option.equals("--key") ? key
                            : option.equals("--domain") ? "example.de" : "2027a"));
                }
            }
            line.addAll(wrong);
            Cli.Run run = Cli.run(line.toArray(String[]::new));
            assertEquals(ExitCode.INPUT, run.exitCode(), wrong + run.err());
            assertFalse(run.err().contains("internal"), run.err());
        }
    }

    @Test
    void aNewKeyIsReadableByItsOwnerAloneAndNeverOverwritten() throws Exception {
        Path key = directory.resolve("key.pem");
        String[] options = {"--domain", "example.de", "--selector", "2027a", "--from",
            "2027-01-01", "--to", "2028-12-31"};
        Cli.Run made = Cli.run(with(options, "keys", "new", "--out", key.toString()));
        assertEquals(ExitCode.SUCCESS, made.exitCode(), made.err());
        String pem = Files.readString(key);
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------",
                    PosixFilePermissions.toString(Files.getPosixFilePermissions(key)));
        }
        String record = made.text().lines().filter(line -> line.startsWith("2027a._esj."))
                .findFirst().orElseThrow();
        assertTrue(record.matches("2027a\\._esj\\.example\\.de\\. IN TXT \"v=ESJ1; k=ed25519;"
                + " p=[A-Za-z0-9+/]{43}=; from=2027-01-01; to=2028-12-31\""), record);
        assertTrue(made.text().contains("\n_esj.example.de. IN TXT \"v=ESJ1; all=YYYY-MM-DD\"\n"),
                made.text());
        assertFalse(made.text().contains(pem.lines().toList().get(1).substring(22, 60)));

        Cli.Run again = Cli.run(with(options, "keys", "new", "--out", key.toString()));
        assertEquals(ExitCode.INPUT, again.exitCode());
        assertEquals("", again.text());
        assertEquals(pem, Files.readString(key));
        Cli.Run shown = Cli.run(with(options, "keys", "show", key.toString()));
        assertTrue(made.text().endsWith(shown.text()), shown.text());

        // What was printed is what the check reads.
        String text = record.substring(record.indexOf('"') + 1, record.length() - 1);
        try (TestDns dns = new TestDns(Map.of(KEY_NAME, List.of(text)))) {
            byte[] signed = Cli.run("sign", file("invoice-ubl.xml"), "--key", key.toString(),
                    "--domain", "example.de", "--selector", "2027a", "--time",
                    "2027-01-04T09:12:33Z").out();
            assertEquals(ExitCode.SUCCESS,
                    validate(dns, Fixtures.write(directory, "own.xml", signed)).exitCode());
        }
        assertEquals(ExitCode.INPUT,
                Cli.run(with(options, "keys", "new", "--out", "-")).exitCode());
        assertEquals(ExitCode.OUTPUT, Cli.run(with(options, "keys", "new", "--out",
                directory.resolve("none").resolve("key.pem").toString())).exitCode());
        assertEquals(ExitCode.INPUT, Cli.run("keys", "show", key.toString(), "--domain",
                "example.de", "--selector", "2027a", "--from", "2027-02-01", "--to",
                "2027-01-01").exitCode());
        assertEquals(ExitCode.INPUT, Cli.run("keys").exitCode());
    }

    @Test
    void aHybridInvoiceIsSignedBeforeItGoesIntoThePdf() {
        String key = key();
        String[] signing = {"--sign-key", key, "--sign-domain", "example.de", "--sign-selector",
            "2027a"};
        String invoice = file("invoice-cii.xml");
        String pages = directory.resolve("pages.pdf").toString();
        String rendered = directory.resolve("rendered.pdf").toString();
        String embedded = directory.resolve("embedded.pdf").toString();
        assertEquals(ExitCode.SUCCESS, Cli.run("render", invoice, "--out", pages).exitCode());
        assertEquals(ExitCode.SUCCESS, Cli.run(with(signing, "render", invoice, "--embed", "cii",
                "--out", rendered)).exitCode());
        assertEquals(ExitCode.SUCCESS,
                Cli.run(with(signing, "embed", pages, invoice, "--out", embedded)).exitCode());
        try (TestDns dns = new TestDns(Map.of(KEY_NAME, List.of(RECORD)))) {
            for (String file : List.of(rendered, embedded)) {
                Cli.Run run = validate(dns, file);
                assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
                assertTrue(run.text().contains("\nContainer:        OK\n"), run.text());
                assertTrue(signatureOf(run).startsWith("Signature:        intact — "),
                        run.text());
                assertTrue(signatureOf(run).contains("\n  Checked:                   the XML inside"
                        + " the PDF; a signature does not cover the pages\n"), run.text());
                // What is taken out of the file is what was signed.
                byte[] xml = Cli.run("extract", file, "--out", "-").out();
                assertEquals(ExitCode.SUCCESS,
                        validate(dns, Fixtures.write(directory, "extracted.xml", xml)).exitCode());
            }
            assertTrue(signatureOf(validate(dns, pagesWith(pages, invoice)))
                    .startsWith("Signature:        unsigned — "));
        }
    }

    private String pagesWith(String pages, String invoice) {
        String plain = directory.resolve("plain.pdf").toString();
        assertEquals(ExitCode.SUCCESS, Cli.run("embed", pages, invoice, "--out", plain).exitCode());
        return plain;
    }

    @Test
    void aConversionSignsWhatItWrites() {
        String key = key();
        String[] signing = {"--sign-key", key, "--sign-domain", "example.de", "--sign-selector",
            "2027a"};
        String invoice = file("invoice-cii.xml");
        try (TestDns dns = new TestDns(Map.of(KEY_NAME, List.of(RECORD)))) {
            for (String target : List.of("cii", "ubl")) {
                Path out = directory.resolve(target + ".xml");
                Cli.Run run = Cli.run(with(signing, "convert", invoice, "--to", target, "--out",
                        out.toString()));
                assertEquals(ExitCode.SUCCESS, run.exitCode(), run.err());
                assertEquals(ExitCode.SUCCESS, validate(dns, out.toString()).exitCode());
            }
        }
        for (String[] line : new String[][] {
            with(signing, "convert", invoice, "--to", "esj"),
            with(signing, "render", invoice, "--out", "-"),
            {"convert", invoice, "--to", "cii", "--sign-key", key},
            {"convert", invoice, "--to", "cii", "--sign-domain", "example.de",
                "--sign-selector", "2027a"}}) {
            Cli.Run run = Cli.run(line);
            assertEquals(ExitCode.INPUT, run.exitCode(), String.join(" ", line));
            assertEquals("", run.text());
        }
    }

    /** A key given as text is not quoted, and an invoice does not take the place of its key. */
    @Test
    void theKeyIsAFileAndStaysOne() throws Exception {
        Path key = Path.of(key());
        String text = Files.readString(key);
        String[][] lines = {
                {"sign", file("invoice-ubl.xml"), "--key", "%", "--domain", "example.de",
                    "--selector", "2027a", "--out", key.toString()},
                {"convert", Fixtures.file(directory, "examples/standard-invoice.esj.json"), "--to",
                    "cii", "--sign-key", "%", "--sign-domain", "example.de", "--sign-selector",
                    "2027a", "--out", key.toString()}};
        for (String[] line : lines) {
            Cli.Run quoted = Cli.run(Arrays.stream(line)
                    .map(word -> word.equals("%") ? text : word).toArray(String[]::new));
            assertEquals(ExitCode.INPUT, quoted.exitCode());
            assertFalse((quoted.text() + quoted.err()).contains("PRIVATE KEY"), quoted.err());
            Cli.Run replaced = Cli.run(Arrays.stream(line)
                    .map(word -> word.equals("%") ? key.toString() : word)
                    .toArray(String[]::new));
            assertEquals(ExitCode.INPUT, replaced.exitCode());
            assertTrue(replaced.err().contains("which the invoice would replace"),
                    replaced.err());
            assertEquals(text, Files.readString(key));
        }
    }

    /** Neither the seed nor the file of a key is in anything the tool prints. */
    @Test
    void theKeyIsInNoOutput() throws Exception {
        String key = key();
        String pem = Files.readString(Path.of(key));
        String broken = Fixtures.write(directory, "broken.pem",
                pem.replace("MC4C", "MC5C").getBytes(StandardCharsets.US_ASCII));
        String invoice = file("invoice-cii.xml");
        for (String[] line : new String[][] {
            {"keys", "show", key, "--domain", "example.de", "--selector", "a"},
            {"keys", "show", broken, "--domain", "example.de", "--selector", "a", "--debug"},
            {"sign", invoice, "--key", key, "--domain", "example.de", "--selector", "a",
                "--verbose", "--debug"},
            {"sign", invoice, "--key", broken, "--domain", "example.de", "--selector", "a",
                "--verbose", "--debug"},
            {"convert", invoice, "--to", "ubl", "--sign-key", key, "--sign-domain", "example.de",
                "--sign-selector", "a", "--verbose", "--debug"},
            {"render", invoice, "--embed", "cii", "--out", "-", "--sign-key", key,
                "--sign-domain", "example.de", "--sign-selector", "a", "--verbose"}}) {
            Cli.Run run = Cli.run(line);
            String all = run.text() + run.err();
            assertFalse(all.isEmpty());
            for (String secret : List.of(SECRET.substring(0, 20),
                    pem.lines().toList().get(1).substring(22, 50), "BEGIN PRIVATE")) {
                assertFalse(all.contains(secret), String.join(" ", line));
            }
        }
    }

    private static String[] with(String[] more, String... command) {
        List<String> all = new ArrayList<>(List.of(command));
        all.addAll(List.of(more));
        return all.toArray(String[]::new);
    }
}

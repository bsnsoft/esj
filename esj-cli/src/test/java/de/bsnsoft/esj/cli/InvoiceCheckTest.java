package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.check.CheckOptions;
import de.bsnsoft.esj.check.CheckReason;
import de.bsnsoft.esj.check.CheckResult;
import de.bsnsoft.esj.check.InvoiceCheck;
import de.bsnsoft.esj.check.InvoiceCheckException;
import de.bsnsoft.esj.check.OfficialArtefacts;
import de.bsnsoft.esj.sign.DomainRecords;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Holds {@link InvoiceCheck} to {@code esj validate --output json}: over the conformance
 * corpus, a hybrid PDF and the ESJ examples, the library and the command give the same
 * verdict, the same reasons, the same two facts and the same number of findings.
 */
class InvoiceCheckTest {

    /** One check, read once and used for every document, as a caller would. */
    private static final InvoiceCheck CHECK = InvoiceCheck.with(CheckOptions.defaults());

    /** The documents both are run over, as resources of the test class path. */
    static List<String> documents() {
        List<String> documents = new ArrayList<>();
        for (String instance : Fixtures.corpus()) {
            documents.add("conformance/kosit/" + instance);
        }
        documents.add("conformance/pdf/factur-x.pdf");
        documents.addAll(examples());
        return documents;
    }

    private static List<String> examples() {
        try (Stream<Path> files = Files.list(Path.of(InvoiceCheckTest.class
                .getResource("/examples").toURI()))) {
            return files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".esj.json"))
                    .sorted()
                    .map(name -> "examples/" + name)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("documents")
    void answersAsTheCommandAnswers(String resource) {
        byte[] bytes = Fixtures.bytes(resource);
        Cli.Run run = Cli.run(bytes, "validate", "-", "--output", "json");
        Map<?, ?> json = (Map<?, ?>) Oracle.json(run.out());
        CheckResult result = CHECK.check(bytes);

        assertEquals(Optional.ofNullable(json.get("verdict")),
                result.verdict().map(Enum::name), resource + ": verdict");
        List<String> reasons = new ArrayList<>();
        for (Object reason : (List<?>) json.get("reasons")) {
            Map<?, ?> row = (Map<?, ?>) reason;
            reasons.add(row.get("component") + "/" + row.get("cause"));
        }
        assertEquals(reasons, result.reasons().stream()
                .map(reason -> reason.component() + "/" + reason.cause()).toList(),
                resource + ": reasons");
        Map<?, ?> conformance = (Map<?, ?>) json.get("conformance");
        assertEquals(conformance == null ? null : conformance.get("core"),
                result.core().map(state -> state.token()).orElse(null), resource + ": core");
        Map<?, ?> profile = conformance == null ? null : (Map<?, ?>) conformance.get("profile");
        assertEquals(profile == null ? null : profile.get("status"),
                result.profile().map(facts -> facts.state().token()).orElse(null),
                resource + ": profile");
        assertEquals(profile == null ? null : profile.get("id"),
                result.profile().flatMap(facts -> facts.id()).orElse(null),
                resource + ": profile identifier");
        assertEquals(count(json), result.findings().size(), resource + ": findings");
    }

    /** Counts the findings of every block of the JSON output. */
    private static int count(Map<?, ?> json) {
        int count = 0;
        count += findings(json.get("container"));
        count += findings(json.get("xml"));
        count += findings(json.get("syntax"));
        Map<?, ?> written = (Map<?, ?>) json.get("written");
        count += findings(written.get("syntax"));
        Map<?, ?> layers = (Map<?, ?>) json.get("layers");
        for (String layer : List.of("l1", "l2", "l3")) {
            count += findings(layers.get(layer));
        }
        count += findings(json.get("rules"));
        return count;
    }

    private static int findings(Object block) {
        if (block == null) {
            return 0;
        }
        return ((List<?>) ((Map<?, ?>) block).get("findings")).size();
    }

    @Test
    void readsTheInvoiceAndComparesThePagesOfAPdf() {
        CheckResult result = CHECK.check(Fixtures.bytes("conformance/pdf/factur-x.pdf"));
        assertTrue(result.document().isPresent(), "the invoice was read");
        assertTrue(result.pages().isPresent(), "the pages were compared");
        assertTrue(result.signature().isEmpty(), "no signature was asked for");
        assertTrue(result.limit().isEmpty());
    }

    /**
     * The page of a letter heads the delivery date in its line of references; where the XML
     * names another day, the result says which day the page names.
     */
    @Test
    void theResultSaysWhatThePageNamesInPlaceOfAValue(@org.junit.jupiter.api.io.TempDir
                                                      Path directory) throws IOException {
        String example = Fixtures.text("examples/standard-invoice.esj.json");
        String moved = example.replace("\"/BG-13/BT-72\": \"2026-01-30\"",
                "\"/BG-13/BT-72\": \"2026-01-29\"");
        assertFalse(moved.equals(example));
        Path original = directory.resolve("original.esj.json");
        Path other = directory.resolve("other.esj.json");
        Files.writeString(original, example);
        Files.writeString(other, moved);
        String page = directory.resolve("page.pdf").toString();
        String hybrid = directory.resolve("hybrid.pdf").toString();
        Cli.Run rendered = Cli.run("render", original.toString(), "--layout", "letter",
                "--out", page);
        assertEquals(ExitCode.SUCCESS, rendered.exitCode(), rendered.err());
        Cli.Run embedded = Cli.run("embed", page, other.toString(), "--out", hybrid,
                "--no-page-check");
        assertEquals(ExitCode.SUCCESS, embedded.exitCode(), embedded.err());
        CheckResult result = CHECK.check(Files.readAllBytes(Path.of(hybrid)));
        de.bsnsoft.esj.pdf.PageCheck delivery = result.pages().orElseThrow().values().stream()
                .filter(check -> check.kind() == de.bsnsoft.esj.pdf.PageCheck.Kind.DELIVERY_DATE)
                .findFirst().orElseThrow();
        assertEquals(de.bsnsoft.esj.pdf.PageCheck.Status.MISSING, delivery.status());
        assertEquals(List.of("2026-01-30"), delivery.onPage().stream()
                .map(de.bsnsoft.esj.pdf.PageReading::value).toList());
    }

    @Test
    void leavesWhatTheOptionsLeaveOut() {
        InvoiceCheck fast = InvoiceCheck.with(CheckOptions.defaults()
                .withOfficialArtefacts(OfficialArtefacts.NONE)
                .withPageCheck(false));
        byte[] pdf = Fixtures.bytes("conformance/pdf/factur-x.pdf");
        Cli.Run run = Cli.run(pdf, "validate", "-", "--no-syntax", "--no-page-check",
                "--output", "json");
        Map<?, ?> json = (Map<?, ?>) Oracle.json(run.out());
        CheckResult result = fast.check(pdf);
        assertEquals(json.get("verdict"), result.verdict().orElseThrow().name());
        assertTrue(result.pages().isEmpty());
        assertTrue(result.reasons().stream().map(CheckReason::component).toList()
                .contains("syntax-binding"), result.reasons().toString());
    }

    @Test
    void checksTheSignatureOnlyWhereAskedAndOnlyOfXml() {
        InvoiceCheck signed = InvoiceCheck.with(CheckOptions.defaults()
                .withSignatureCheck(name -> DomainRecords.Answer.absent()));
        byte[] xml = Fixtures.bytes("conformance/kosit/" + Fixtures.corpus().get(0));
        assertTrue(CHECK.check(xml).signature().isEmpty(), "not asked for");
        assertTrue(signed.check(xml).signature().isPresent(), "asked for, over XML");
        assertTrue(signed.check(Fixtures.bytes(examples().get(0))).signature().isEmpty(),
                "an ESJ document carries no signature");
    }

    @Test
    void namesBytesThatAreNoKindOfInvoice() {
        InvoiceCheckException refused = assertThrows(InvoiceCheckException.class,
                () -> CHECK.check("nothing to see here".getBytes(StandardCharsets.UTF_8)));
        assertEquals(InvoiceCheckException.Reason.UNKNOWN_KIND, refused.reason());
    }

    @Test
    void namesXmlThatIsNotWellFormed() {
        byte[] invoice = Fixtures.bytes("conformance/kosit/" + Fixtures.corpus().get(0));
        byte[] cut = Arrays.copyOf(invoice, invoice.length / 2);
        InvoiceCheckException refused = assertThrows(InvoiceCheckException.class,
                () -> CHECK.check(cut));
        assertEquals(InvoiceCheckException.Reason.NOT_WELL_FORMED, refused.reason(),
                refused.getMessage());
    }

    @Test
    void namesAPdfWithoutAnInvoice() {
        InvoiceCheckException refused = assertThrows(InvoiceCheckException.class,
                () -> CHECK.check(TestPdfs.builder().build()));
        assertEquals(InvoiceCheckException.Reason.NO_INVOICE_IN_PDF, refused.reason());
    }

    @Test
    void namesAPdfWithSeveralInvoices() {
        byte[] ubl = Fixtures.bytes("conformance/kosit/" + instance("_ubl.xml"));
        byte[] cii = Fixtures.bytes("conformance/kosit/" + instance("_uncefact.xml"));
        byte[] both = TestPdfs.builder()
                .attach("factur-x.xml", cii)
                .attach("xrechnung.xml", ubl)
                .build();
        InvoiceCheckException refused = assertThrows(InvoiceCheckException.class,
                () -> CHECK.check(both));
        assertEquals(InvoiceCheckException.Reason.SEVERAL_INVOICES, refused.reason());
    }

    @Test
    void answersABoundWithoutAVerdict() {
        InvoiceCheck small = InvoiceCheck.with(CheckOptions.defaults().withMaxXmlBytes(64));
        CheckResult result = small.check(
                Fixtures.bytes("conformance/kosit/" + Fixtures.corpus().get(0)));
        assertTrue(result.verdict().isEmpty(), "a bound gives no verdict");
        assertTrue(result.limit().isPresent(), "and names what it met");
        assertFalse(result.limit().orElseThrow().outOfTime());
    }

    @Test
    void refusesAPackItCannotFind() {
        assertThrows(IllegalArgumentException.class, () -> InvoiceCheck.with(
                CheckOptions.defaults().withPack("no-such-pack/1.0/2020-01-01")));
    }

    /** Returns a corpus instance in one syntax. */
    private static String instance(String... endings) {
        for (String instance : Fixtures.corpus()) {
            for (String ending : endings) {
                if (instance.endsWith(ending)) {
                    return instance;
                }
            }
        }
        throw new IllegalStateException("the corpus has no instance ending in "
                + List.of(endings));
    }
}

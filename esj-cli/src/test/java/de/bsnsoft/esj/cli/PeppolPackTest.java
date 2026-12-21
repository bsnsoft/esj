package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.bsnsoft.esj.syntax.PackFetcher;
import de.bsnsoft.esj.syntax.PackRecipe;
import de.bsnsoft.esj.syntax.PackRecipes;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The Peppol BIS Billing 3.0 pack end to end, through the command line: {@code esj packs
 * fetch} over the network, then {@code esj validate --packs} over OpenPeppol's own examples
 * and over documents made from one of them by one change each.
 *
 * <p>A document whose specification identifier (BT-24) names no profile of the pack is not
 * judged by it at all, and that is the answer for the last kind of change: the identifier
 * is how the engine chooses a pack and the rule sets in it, so {@code PEPPOL-EN16931-R004},
 * which asks for that identifier, can only fire on a document the pack is never chosen for.
 * Such a document stays {@code INDETERMINATE} with the bundled pack and with the Peppol
 * pack named by {@code --pack}; the rule itself is held by OpenPeppol's own unit tests in
 * {@code PeppolUnitTestsTest}.
 *
 * <p>It runs only with {@code -Desj.network=true}: nothing of OpenPeppol is in this
 * repository, so the pack and the documents are fetched at test time, each document weighed
 * against the digest {@code conformance/peppol/README.md} records for it. Without the
 * property the test is skipped with a message naming it, and the build stays offline.
 */
class PeppolPackTest {

    private static final String PROPERTY = "esj.network";

    /** The examples each release publishes in {@code rules/examples/}. */
    private static final Map<String, Integer> EXAMPLES = Map.of(
            "peppol-bis-billing-3.0.20", 9,
            "peppol-bis-billing-3.0.21", 10,
            "peppol-bis-billing-3.0.22", 10,
            "peppol-bis-billing-3.1.0", 10);

    /** The heading of the README under which the files of one recipe are listed. */
    private static final Pattern HEADING = Pattern.compile("^### `([a-z0-9.-]+)`$");

    private static final String PEPPOL =
            "urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0";

    /** One line of the checksum block: a lowercase digest, two spaces, a relative path. */
    private static final Pattern CHECKSUM = Pattern.compile("^([0-9a-f]{64})  (\\S.*)$");

    /** A rule identifier as the text report prints a finding. */
    private static final Pattern FINDING = Pattern.compile("^ {4}(\\S+) \\[fatal\\]");

    /** What fetching the identifier of the pack says about the release after the default. */
    private static final String LATER = "  this build also carries a later release, fetched by"
            + " its own name: peppol-bis-billing-3.1.0, mandatory from 2027-02-22"
            + System.lineSeparator();

    @TempDir
    Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"peppol-bis-billing-3.0.20", "peppol-bis-billing-3.0.21",
            "peppol-bis-billing-3.0.22", "peppol-bis-billing-3.1.0"})
    void fetchesThePackAndJudgesOpenPeppolsExamplesAndBrokenDocuments(String recipe)
            throws Exception {
        assumeNetwork();
        PackRecipe chosen = PackRecipes.named(recipe);
        String identity = chosen.identity();
        Path packs = directory.resolve("packs");
        StringBuilder ledger = new StringBuilder();

        // The release in force is fetched by the identifier of its pack, which is how the
        // documentation fetches it; every other one by the name of its recipe.
        String asked = PackRecipes.isDefault(chosen) ? chosen.id() : recipe;
        long start = System.nanoTime();
        Cli.Run fetched = Cli.run("packs", "fetch", asked, "--into", packs.toString());
        Duration fetchTime = Duration.ofNanos(System.nanoTime() - start);
        assertEquals(ExitCode.SUCCESS, fetched.exitCode(), fetched.text() + fetched.err());
        assertTrue(fetched.text().startsWith(identity + " written to "), fetched.text());
        assertEquals(PackRecipes.isDefault(chosen), fetched.text().contains(LATER),
                "whoever asks by the identifier is told of the release after it: "
                        + fetched.text());
        ledger.append("esj packs fetch ").append(fetchTime.toMillis()).append(" ms\n");

        Cli.Run again = Cli.run("packs", "fetch", recipe, "--into", packs.toString());
        assertEquals(ExitCode.SUCCESS, again.exitCode(), again.err());
        assertTrue(again.text().startsWith(identity + " is already, unchanged, in "),
                again.text());

        Cli.Run listed = Cli.run("packs", "list", "--packs", packs.toString());
        assertTrue(listed.text().contains(identity + System.lineSeparator()), listed.text());
        assertTrue(listed.text().contains("peppol-ubl-schematron (schematron-xslt,"
                + " LicenseRef-OpenPeppol)"), listed.text());
        assertTrue(listed.text().contains("; in a pack directory above"), listed.text());

        Map<String, Integer> verdicts = new TreeMap<>();
        for (String example : files(recipe).keySet()) {
            if (!example.startsWith("rules/examples/")) {
                continue;
            }
            Path file = write(example, fetch(recipe, example));
            long run = System.nanoTime();
            Cli.Run validated = Cli.run("validate", "--packs", packs.toString(),
                    file.toString());
            ledger.append(example).append(": exit ").append(validated.exitCode()).append(", ")
                    .append((System.nanoTime() - run) / 1_000_000).append(" ms\n");
            assertTrue(validated.text().contains("(pack " + identity + ", from "),
                    example + " is judged by the Peppol pack: " + validated.text());
            verdicts.put(example, validated.exitCode());
            assertEquals(ExitCode.SUCCESS, validated.exitCode(),
                    example + " is valid by its publisher's rules and by this tool's:\n"
                            + validated.text() + validated.err());
        }
        assertEquals(EXAMPLES.get(recipe), verdicts.size(),
                "every example of the release was run");

        String base = new String(fetch(recipe, "rules/examples/base-example.xml"),
                StandardCharsets.UTF_8);
        Map<String, String> mutations = new LinkedHashMap<>();
        // Each change is found by the structure of UBL rather than by the text of the
        // example, so that no part of a document of OpenPeppol stands in this file.
        mutations.put("no invoice number (BT-1)",
                first(base, "(</cbc:ProfileID>\\s*<cbc:ID>)[^<]*(</cbc:ID>)", "$1$2"));
        mutations.put("VAT category code X on the line",
                first(base, "(<cac:ClassifiedTaxCategory>\\s*<cbc:ID>)S(</cbc:ID>)", "$1X$2"));
        mutations.put("VAT category S with the exemption reason VATEX-EU-G",
                first(base, "(<cac:TaxSubtotal>(?:(?!</cac:TaxSubtotal>).)*?<cac:TaxCategory>"
                        + "\\s*<cbc:ID>S</cbc:ID>\\s*<cbc:Percent>[^<]*</cbc:Percent>)",
                        "$1<cbc:TaxExemptionReasonCode>VATEX-EU-G</cbc:TaxExemptionReasonCode>"));
        mutations.put("a business process no Peppol process names (BT-23)",
                first(base, "(<cbc:ProfileID>)[^<]*(</cbc:ProfileID>)",
                        "$1urn:example:process$2"));
        // What fires, from the artefacts of the pack and the native rules together: an
        // identifier both engines report is listed once. A code outside the code list is a
        // rule of EN 16931 that the pack runs; a category the exemption reason contradicts
        // is a rule of Peppol's own.
        Map<String, List<String>> expected = Map.of(
                "no invoice number (BT-1)", List.of("BR-02", "PEPPOL-EN16931-R008"),
                "VAT category code X on the line", List.of("BR-CL-18", "BR-S-08"),
                "VAT category S with the exemption reason VATEX-EU-G",
                List.of("BR-S-10", "PEPPOL-EN16931-P0104"),
                "a business process no Peppol process names (BT-23)",
                List.of("PEPPOL-EN16931-R007"));
        int index = 0;
        for (Map.Entry<String, String> mutation : mutations.entrySet()) {
            Path file = directory.resolve("mutation-" + ++index + ".xml");
            Files.writeString(file, mutation.getValue(), StandardCharsets.UTF_8);
            Cli.Run validated = Cli.run("validate", "--packs", packs.toString(),
                    file.toString());
            List<String> fatal = fatal(validated.text());
            ledger.append(mutation.getKey()).append(": exit ").append(validated.exitCode())
                    .append(", fatal ").append(fatal).append('\n');
            assertEquals(ExitCode.VALIDATION, validated.exitCode(), validated.text());
            assertEquals(expected.get(mutation.getKey()),
                    fatal.stream().distinct().sorted().toList(),
                    mutation.getKey() + ": " + validated.text());
        }

        String unknown = first(base, "(<cbc:CustomizationID>)" + Pattern.quote(PEPPOL),
                "$1urn:cen.eu:en16931:2017#compliant#urn:example:cius:1.0");
        Path unknownFile = directory.resolve("mutation-unknown-cius.xml");
        Files.writeString(unknownFile, unknown, StandardCharsets.UTF_8);
        Cli.Run automatic = Cli.run("validate", "--packs", packs.toString(),
                unknownFile.toString());
        Cli.Run named = Cli.run("validate", "--packs", packs.toString(), "--pack", identity,
                unknownFile.toString());
        ledger.append("a specification identifier no pack knows (BT-24): exit ")
                .append(automatic.exitCode()).append(" (")
                .append(automatic.text().contains("(pack xrechnung/3.0.2/2026-10-12)")
                        ? "bundled pack" : "?")
                .append("), with --pack ").append(identity).append(": exit ")
                .append(named.exitCode()).append('\n');
        assertEquals(ExitCode.INDETERMINATE, automatic.exitCode(), automatic.text());
        assertEquals(ExitCode.INDETERMINATE, named.exitCode(), named.text());
        assertTrue(named.text().matches("(?s).*  Peppol UBL Schematron: +skipped: it"
                + " validates no document of the profile this one names\\R.*"), named.text());

        Path out = Path.of("target", "peppol-evidence");
        Files.createDirectories(out);
        Files.writeString(out.resolve("cli-" + recipe + ".txt"), ledger.toString(),
                StandardCharsets.UTF_8);
        System.out.println(ledger);
    }

    /**
     * Two releases side by side, over the example 3.0.22 publishes. Its GLNs have more than
     * the thirteen digits 3.1.0 asks for, so the two releases judge it differently and the
     * verdict shows which one ran.
     */
    @Test
    void theNewestReleaseJudgesWhereTwoAreFetchedAndPackNamesTheOther() throws Exception {
        assumeNetwork();
        Path packs = directory.resolve("packs");
        String inForce = "peppol-bis-billing/3.0/3.0.22";
        String newest = "peppol-bis-billing/3.0/3.1.0";
        Path example = write("rules/examples/base-example.xml",
                fetch("peppol-bis-billing-3.0.22", "rules/examples/base-example.xml"));

        assertEquals(ExitCode.SUCCESS, Cli.run("packs", "fetch", "peppol-bis-billing",
                "--into", packs.toString()).exitCode());
        Cli.Run alone = Cli.run("validate", "--packs", packs.toString(), example.toString());
        assertEquals(ExitCode.SUCCESS, alone.exitCode(), alone.text());
        assertTrue(alone.text().contains("(pack " + inForce + ", from "), alone.text());

        assertEquals(ExitCode.SUCCESS, Cli.run("packs", "fetch", "peppol-bis-billing-3.1.0",
                "--into", packs.toString()).exitCode());
        Cli.Run both = Cli.run("validate", "--packs", packs.toString(), example.toString());
        assertEquals(ExitCode.VALIDATION, both.exitCode(), both.text());
        assertTrue(both.text().contains("(pack " + newest + ", from "), both.text());
        assertEquals(List.of("PEPPOL-COMMON-R040"),
                fatal(both.text()).stream().distinct().toList(), both.text());

        Cli.Run named = Cli.run("validate", "--packs", packs.toString(), "--pack", inForce,
                example.toString());
        assertEquals(ExitCode.SUCCESS, named.exitCode(), named.text());
        assertTrue(named.text().contains("(pack " + inForce + ", from "), named.text());
    }

    private static void assumeNetwork() {
        assumeTrue(Boolean.getBoolean(PROPERTY), "skipped: this test fetches the Peppol BIS"
                + " Billing 3.0 artefacts and OpenPeppol's examples at test time; run the"
                + " build with -D" + PROPERTY + "=true to include it");
    }

    /** Returns the rule identifiers of the fatal findings a text report lists. */
    private static List<String> fatal(String text) {
        List<String> codes = new ArrayList<>();
        for (String line : text.split("\\R")) {
            Matcher matcher = FINDING.matcher(line);
            if (matcher.find()) {
                codes.add(matcher.group(1));
            }
        }
        return codes;
    }

    /**
     * Replaces the first match of a pattern, which may span lines, failing where there is
     * none.
     */
    private static String first(String text, String pattern, String replacement) {
        Matcher matcher = Pattern.compile(pattern, Pattern.DOTALL).matcher(text);
        assertTrue(matcher.find(), "base-example.xml has a match for " + pattern);
        return matcher.replaceFirst(replacement);
    }

    private Path write(String path, byte[] bytes) throws IOException {
        Path file = directory.resolve(path.substring(path.lastIndexOf('/') + 1));
        Files.write(file, bytes);
        return file;
    }

    /**
     * Returns the files {@code conformance/peppol/README.md} lists for one recipe, path to
     * SHA-256.
     */
    private static Map<String, String> files(String recipe) {
        Map<String, String> files = new TreeMap<>();
        String current = null;
        for (String line : Fixtures.text("conformance/peppol/README.md").split("\\R")) {
            Matcher heading = HEADING.matcher(line);
            if (heading.matches()) {
                current = heading.group(1);
                continue;
            }
            Matcher matcher = CHECKSUM.matcher(line);
            if (matcher.matches() && recipe.equals(current)) {
                files.put(matcher.group(2), matcher.group(1));
            }
        }
        return files;
    }

    /** Fetches one listed file from the tag or commit of the recipe and weighs it. */
    private static byte[] fetch(String recipe, String path) throws IOException {
        String digest = files(recipe).get(path);
        assertNotNull(digest, "conformance/peppol/README.md lists " + path + " for " + recipe);
        URI url = PackRecipes.named(recipe).url(path);
        byte[] bytes = PackFetcher.https("esj-test", Duration.ofSeconds(60))
                .get(url, 8L * 1024 * 1024);
        assertEquals(digest, sha256(bytes), url + " is the file the README records");
        return bytes;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}

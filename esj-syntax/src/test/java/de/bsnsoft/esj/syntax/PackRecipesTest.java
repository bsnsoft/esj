package de.bsnsoft.esj.syntax;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The recipes this build carries: that the index and the packaged files agree, and that
 * every recipe is one {@code esj packs fetch} can follow — without fetching anything.
 */
class PackRecipesTest {

    private static final String PEPPOL = "peppol-bis-billing-3.0.20";

    /** The release OpenPeppol had not tagged when its recipe was written. */
    private static final String PEPPOL_UNTAGGED = "peppol-bis-billing-3.0.21";

    /** The release the identifier of the pack stands for. */
    private static final String PEPPOL_DEFAULT = "peppol-bis-billing-3.0.22";

    private static final String PEPPOL_NEWEST = "peppol-bis-billing-3.1.0";

    private static final String PEPPOL_PROFILE =
            "urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0";

    @Test
    void theIndexNamesEveryPackagedRecipe() throws IOException, URISyntaxException {
        URL url = PackRecipesTest.class.getResource("/" + Packs.ROOT + "/"
                + PackRecipes.DIRECTORY);
        Set<String> packaged = new TreeSet<>();
        URI uri = url.toURI();
        if ("jar".equals(uri.getScheme())) {
            try (FileSystem jar = FileSystems.newFileSystem(uri, Map.of())) {
                packaged.addAll(names(jar.getPath("/" + Packs.ROOT + "/"
                        + PackRecipes.DIRECTORY)));
            }
        } else {
            packaged.addAll(names(Path.of(uri)));
        }

        assertEquals(packaged, new TreeSet<>(PackRecipes.index()));
    }

    @Test
    void carriesThePeppolRecipePinnedToItsTag() {
        PackRecipe recipe = PackRecipes.named(PEPPOL);

        assertEquals("peppol-bis-billing/3.0/3.0.20", recipe.identity());
        assertEquals("v3.0.20", recipe.tag().orElseThrow());
        assertEquals("tag v3.0.20", recipe.revision());
        assertEquals(URI.create("https://raw.githubusercontent.com/OpenPEPPOL/"
                + "peppol-bis-invoice-3/v3.0.20/rules/sch/PEPPOL-EN16931-UBL.sch"),
                recipe.url("rules/sch/PEPPOL-EN16931-UBL.sch"));
        assertEquals(List.of("rules/sch/CEN-EN16931-UBL.sch", "rules/sch/CEN-EN16931-CII.sch",
                        "rules/sch/PEPPOL-EN16931-UBL.sch", "rules/sch/PEPPOL-EN16931-CII.sch"),
                recipe.schematron().stream().map(PackRecipe.Schematron::file).toList());
        assertTrue(recipe.schematron().stream()
                        .filter(rule -> rule.name().startsWith("peppol-"))
                        .allMatch(rule -> rule.license().equals("LicenseRef-OpenPeppol")),
                "the Peppol rule sets are named as what they are: no open-source licence");
    }

    @Test
    void carriesThePeppolRecipeOfAReleaseWithoutATagPinnedToItsCommit() {
        PackRecipe recipe = PackRecipes.named(PEPPOL_UNTAGGED);

        assertEquals("peppol-bis-billing/3.0/3.0.21", recipe.identity());
        assertTrue(recipe.tag().isEmpty(), "OpenPeppol had tagged no 3.0.21 then");
        assertEquals("806866bd2bd91d7e9623b68f08164e8fbe9e67a0", recipe.commit());
        assertEquals("commit 806866bd2bd91d7e9623b68f08164e8fbe9e67a0 (branch 2026-Q2-QA2)",
                recipe.revision());
        assertEquals(URI.create("https://raw.githubusercontent.com/OpenPEPPOL/"
                + "peppol-bis-invoice-3/806866bd2bd91d7e9623b68f08164e8fbe9e67a0/rules/sch/"
                + "PEPPOL-EN16931-CII.sch"), recipe.url("rules/sch/PEPPOL-EN16931-CII.sch"));
        assertEquals(List.of("cen/1.3.16", "cen/1.3.16", "peppol/3.0.21", "peppol/3.0.21"),
                recipe.schematron().stream().map(PackRecipe.Schematron::directory).toList());
    }

    @Test
    void carriesThePeppolRecipesOfTaggedReleasesPinnedToTheirCommits() {
        PackRecipe inForce = PackRecipes.named(PEPPOL_DEFAULT);
        assertEquals("peppol-bis-billing/3.0/3.0.22", inForce.identity());
        assertEquals("3.0.22", inForce.tag().orElseThrow());
        assertEquals("commit 38d693d71d28d813781323a6ca97324edcc4d239 (tag 3.0.22)",
                inForce.revision());
        assertEquals("38d693d71d28d813781323a6ca97324edcc4d239", inForce.treeish());
        assertEquals(URI.create("https://raw.githubusercontent.com/OpenPEPPOL/"
                + "peppol-bis-invoice-3/38d693d71d28d813781323a6ca97324edcc4d239/rules/sch/"
                + "PEPPOL-EN16931-UBL.sch"), inForce.url("rules/sch/PEPPOL-EN16931-UBL.sch"));

        PackRecipe newest = PackRecipes.named(PEPPOL_NEWEST);
        assertEquals("peppol-bis-billing/3.0/3.1.0", newest.identity());
        assertEquals("commit 35f81dfd97a01043af84e4c546686fd6ff824877 (tag 3.1.0)",
                newest.revision());
        assertEquals(List.of("cen/1.3.17", "cen/1.3.17", "peppol/3.1.0", "peppol/3.1.0"),
                newest.schematron().stream().map(PackRecipe.Schematron::directory).toList());
    }

    @Test
    void theIdentifierOfThePackNamesTheReleaseInForceAndNotTheNewest() {
        PackRecipe inForce = PackRecipes.named("peppol-bis-billing");
        PackRecipe newest = PackRecipes.named(PEPPOL_NEWEST);

        assertEquals(PEPPOL_DEFAULT, inForce.name());
        assertTrue(PackRecipes.isDefault(inForce));
        assertFalse(PackRecipes.isNewest(inForce));
        assertEquals(List.of(newest), PackRecipes.later(inForce),
                "what a reader of the default is told about");
        assertTrue(PackRecipes.isNewest(newest));
        assertFalse(PackRecipes.isDefault(newest));
        assertEquals(List.of(), PackRecipes.later(newest));
        assertEquals(List.of(PEPPOL_UNTAGGED, PEPPOL_DEFAULT, PEPPOL_NEWEST),
                PackRecipes.later(PackRecipes.named(PEPPOL)).stream()
                        .map(PackRecipe::name).toList(), "the earliest release first");
    }

    @Test
    void statesTheDayAReleaseBecomesMandatoryWhereItsPublisherDoes() {
        assertEquals(Optional.of("2026-02-23"), PackRecipes.named(PEPPOL).mandatoryFrom());
        assertEquals(Optional.of("2026-08-17"),
                PackRecipes.named(PEPPOL_UNTAGGED).mandatoryFrom());
        assertEquals(Optional.empty(), PackRecipes.named(PEPPOL_DEFAULT).mandatoryFrom(),
                "the release notes of the hotfix state none");
        assertEquals(Optional.of("2027-02-22"),
                PackRecipes.named(PEPPOL_NEWEST).mandatoryFrom());

        String recipe = text(PEPPOL_NEWEST);
        for (String day : List.of("2027-02-30", "22.02.2027", "2027-02", "")) {
            assertThrows(PackException.class, () -> PackRecipe.read(recipe.replace(
                    "\"mandatoryFrom\": \"2027-02-22\"", "\"mandatoryFrom\": \"" + day + "\"")
                    .getBytes(StandardCharsets.UTF_8), "day " + day), day);
        }
    }

    @Test
    void ordersReleasesByTheirParts() {
        List<String> releases = new ArrayList<>(List.of("3.0.21", "3.0.9", "3.0.10",
                "3.0.20", "2026-10-15", "2026-08-31", "3.0"));
        releases.sort(Releases.ORDER);
        assertEquals(List.of("3.0", "3.0.9", "3.0.10", "3.0.20", "3.0.21", "2026-08-31",
                "2026-10-15"), releases);
    }

    @Test
    void refusesARecipeItDoesNotCarry() {
        PackException refused = assertThrows(PackException.class,
                () -> PackRecipes.named("peppol"));
        assertTrue(refused.getMessage().contains(PEPPOL), refused.getMessage());
    }

    @Test
    void everyRecipeMakesAPackThisBuildCanComplete() {
        for (PackRecipe recipe : PackRecipes.bundled()) {
            assertFalse(Packs.bundled().stream()
                            .anyMatch(pack -> pack.directory().equals(recipe.identity())),
                    recipe + " makes a pack that is not also bundled");
            for (PackRecipe.Copy copy : recipe.copies()) {
                Pack pack = Packs.bundled(copy.pack());
                assertTrue(pack.components().stream()
                                .anyMatch(component -> component.name().equals(copy.component())),
                        recipe + " copies " + copy + ", which is bundled");
            }
            Set<String> paths = new HashSet<>();
            for (PackRecipe.Schematron rule : recipe.schematron()) {
                assertTrue(paths.add(rule.source()), rule.source() + " is written once");
                assertTrue(paths.add(rule.compiled()), rule.compiled() + " is written once");
                assertTrue(rule.bytes() > 0 && rule.sha256().matches("[0-9a-f]{64}"),
                        rule.file() + " is pinned");
                assertTrue(recipe.url(rule.file()).toString().startsWith(
                        recipe.base().toString()), rule.file() + " stays below the base");
            }
            assertTrue(recipe.base().toString().contains("/" + recipe.treeish() + "/"),
                    recipe + " fetches by its commit, or by its tag");
            assertFalse(recipe.branch().isPresent() && recipe.base().toString()
                            .contains("/" + recipe.branch().orElseThrow() + "/"),
                    recipe + " never fetches by a branch");
        }
    }

    @Test
    void thePeppolRecipeBringsRulesForThePeppolProfileOnly() {
        PackRecipe recipe = PackRecipes.named(PEPPOL);

        assertTrue(recipe.bringsRulesFor(InvoiceSyntax.UBL_INVOICE, PEPPOL_PROFILE));
        assertTrue(recipe.bringsRulesFor(InvoiceSyntax.UBL_CREDIT_NOTE, PEPPOL_PROFILE));
        assertTrue(recipe.bringsRulesFor(InvoiceSyntax.CII, PEPPOL_PROFILE));
        assertFalse(recipe.bringsRulesFor(InvoiceSyntax.UBL_INVOICE, "urn:cen.eu:en16931:2017"),
                "the EN 16931 rules alone are what a bundled pack already brings");
        assertFalse(recipe.bringsRulesFor(InvoiceSyntax.UBL_INVOICE, ExamplePacks.XRECHNUNG));
        assertEquals(PEPPOL_DEFAULT, PackRecipes.bringingRulesFor(InvoiceSyntax.UBL_INVOICE,
                PEPPOL_PROFILE).orElseThrow().name(), "the release in force is the one named");
    }

    @Test
    void refusesARecipeThatFetchesOverPlainHttpOrOutOfItsBase() {
        String recipe = text(PEPPOL);

        assertThrows(PackException.class, () -> PackRecipe.read(recipe.replace(
                "\"base\": \"https://", "\"base\": \"http://")
                .getBytes(StandardCharsets.UTF_8), "plain http"));
        assertThrows(PackException.class, () -> PackRecipe.read(recipe.replace(
                "\"file\": \"rules/sch/CEN-EN16931-UBL.sch\"",
                "\"file\": \"../rules/sch/CEN-EN16931-UBL.sch\"")
                .getBytes(StandardCharsets.UTF_8), "out of the base"));
        assertThrows(PackException.class, () -> PackRecipe.read(recipe.replace(
                "bdcbb7b702cce55c7f8c789bef0cb9bebf6d376140c1776e683bd6d9bc0ad331", "abc")
                .getBytes(StandardCharsets.UTF_8), "no digest"));
    }

    @Test
    void refusesARecipeWithoutATagThatFetchesByABranch() {
        String recipe = text(PEPPOL_UNTAGGED);
        PackRecipe.read(recipe.getBytes(StandardCharsets.UTF_8), "as carried");

        PackException refused = assertThrows(PackException.class, () -> PackRecipe.read(
                recipe.replace("peppol-bis-invoice-3/806866bd2bd91d7e9623b68f08164e8fbe9e67a0/",
                        "peppol-bis-invoice-3/2026-Q2-QA2/")
                        .getBytes(StandardCharsets.UTF_8), "by branch"));
        assertTrue(refused.getMessage().contains("below the commit"), refused.getMessage());
        assertThrows(PackException.class, () -> PackRecipe.read(recipe.replace(
                "\"commit\": \"806866bd2bd91d7e9623b68f08164e8fbe9e67a0\"",
                "\"commit\": \"806866bd\"").getBytes(StandardCharsets.UTF_8),
                "short commit"));
    }

    @Test
    void refusesARecipeThatFetchesBelowNeitherItsCommitNorItsTag() {
        String recipe = text(PEPPOL_NEWEST);
        String commit = "peppol-bis-invoice-3/35f81dfd97a01043af84e4c546686fd6ff824877/";

        assertEquals("tag 3.1.0", PackRecipe.read(recipe.replace(commit,
                "peppol-bis-invoice-3/3.1.0/").getBytes(StandardCharsets.UTF_8), "by tag")
                .revision());
        PackException refused = assertThrows(PackException.class, () -> PackRecipe.read(
                recipe.replace(commit, "peppol-bis-invoice-3/master/")
                        .getBytes(StandardCharsets.UTF_8), "by branch"));
        assertTrue(refused.getMessage().contains("nor below the tag 3.1.0"),
                refused.getMessage());
    }

    /** Returns the text of a packaged recipe. */
    private static String text(String recipe) {
        return new String(Corpus.bytes("/" + Packs.ROOT + "/recipes/" + recipe + ".json"),
                StandardCharsets.UTF_8);
    }

    private static List<String> names(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - ".json".length()))
                    .toList();
        }
    }
}

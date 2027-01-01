package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.syntax.Pack;
import de.bsnsoft.esj.syntax.PackCatalog;
import de.bsnsoft.esj.syntax.PackException;
import de.bsnsoft.esj.syntax.PackSelection;
import de.bsnsoft.esj.syntax.Packs;
import de.bsnsoft.esj.syntax.ProfileLevels;
import de.bsnsoft.esj.syntax.SyntaxOptions;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Which validation packs a run of {@code esj validate} or {@code esj inspect} takes: the one
 * {@code --pack} named, or the choice by profile among the bundled packs and the ones of the
 * pack directories named by {@code ESJ_PACKS} and {@code --packs}.
 *
 * <p>The two are one value because every place that needs a pack needs the same answer:
 * the syntax engine over the input, the same engine over the XML an ESJ document is written
 * to, and the level tables the native rules are counted with. A run that asked one of them
 * with the pack directories and another without would judge one invoice by two sets of
 * rules.
 *
 * @param named       the pack {@code --pack} named, or {@code null} where the document
 *                    chooses
 * @param catalog     the packs the document chooses among
 * @param asPublished whether {@code --as-published} keeps every finding at the level its
 *                    artefact gives it, known defects included
 * @param schemaOnly  whether {@code --schema-only} runs the schema of the syntax alone
 */
public record PackChoice(Pack named, PackCatalog catalog, boolean asPublished, boolean schemaOnly) {

    /** The environment variable that names pack directories. */
    public static final String ENVIRONMENT = "ESJ_PACKS";

    /**
     * Refuses a missing catalog.
     *
     * @param named       the pack {@code --pack} named, or {@code null} where the document
     *                    chooses
     * @param catalog     the packs the document chooses among
     * @param asPublished whether every finding keeps the level its artefact gives it
     * @param schemaOnly  whether the schema of the syntax runs alone
     */
    public PackChoice {
        Objects.requireNonNull(catalog, "catalog");
    }

    /**
     * Returns this choice with the two switches of the syntax engine set.
     *
     * @param published whether every finding keeps the level its artefact gives it
     * @param schema    whether the schema of the syntax runs alone
     * @return the choice
     */
    public PackChoice with(boolean published, boolean schema) {
        return new PackChoice(named, catalog, published, schema);
    }

    /**
     * Reads what the command line and the environment say about packs.
     *
     * <p>The pack directories are the entries of {@code ESJ_PACKS}, separated as the
     * platform separates a path list, followed by every {@code --packs}; an empty entry is
     * passed over. {@code --pack} is read afterwards: a directory holding a
     * {@code pack.json} is that pack, anything else is the identity of a pack of the
     * catalog — bundled, or found in one of those directories.
     *
     * @param pack    the value of {@code --pack}, or {@code null}
     * @param packs   the values of {@code --packs}, in order
     * @param context the streams and the environment of the run
     * @return the choice
     * @throws CheckException if a directory or a pack cannot be read
     */
    public static PackChoice of(String pack, List<String> packs, Context context) {
        PackCatalog catalog = catalog(packs, context);
        if (pack == null) {
            return new PackChoice(null, catalog, false, false);
        }
        try {
            Path directory = Path.of(pack);
            return new PackChoice(Files.isDirectory(directory)
                    ? Packs.fromDirectory(directory)
                    : catalog.find(pack), catalog, false, false);
        } catch (InvalidPathException | PackException e) {
            throw CheckException.input("--pack " + pack + ": " + e.getMessage(), e);
        }
    }

    /**
     * Reads the pack directories of {@code ESJ_PACKS} and of {@code --packs} into a
     * catalog beside the bundled packs.
     *
     * @param packs   the values of {@code --packs}, in order
     * @param context the streams and the environment of the run
     * @return the catalog
     * @throws CheckException if a directory cannot be read
     */
    public static PackCatalog catalog(List<String> packs, Context context) {
        List<Path> directories = new ArrayList<>();
        String named = context.environment(ENVIRONMENT).orElse("");
        for (String entry : named.split(File.pathSeparator, -1)) {
            if (!entry.isBlank()) {
                directories.add(path(entry, ENVIRONMENT));
            }
        }
        for (String entry : packs == null ? List.<String>of() : packs) {
            directories.add(path(entry, "--packs"));
        }
        try {
            return PackCatalog.withDirectories(directories);
        } catch (PackException e) {
            throw CheckException.input("the validation packs cannot be read: " + e.getMessage()
                    + (named.isBlank() ? "" : " (" + ENVIRONMENT + " is " + named + ")"), e);
        }
    }

    /**
     * Returns the pack {@code --pack} named.
     *
     * @return the pack, or an empty optional where the document chooses
     */
    public Optional<Pack> pack() {
        return Optional.ofNullable(named);
    }

    /**
     * Returns the options of the syntax engine with this choice in them.
     *
     * @param options the options to start from
     * @return the options
     */
    public SyntaxOptions apply(SyntaxOptions options) {
        SyntaxOptions withPacks = options.withPacks(catalog).withAsPublished(asPublished)
                .withSchemaOnly(schemaOnly);
        return named == null ? withPacks : withPacks.withPack(named);
    }

    /**
     * Returns what applies to a document of a syntax and a profile.
     *
     * @param syntax  the syntax of the document
     * @param profile the customization identifier it names
     * @return the selection
     * @throws PackException if the pack cannot be read, or the choice is ambiguous
     */
    public PackSelection select(InvoiceSyntax syntax, String profile) {
        return named == null ? catalog.select(syntax, profile) : named.select(syntax, profile);
    }

    /**
     * Returns what the profile a document names makes of the rules of the packs.
     *
     * <p>The verdict of {@code esj validate} is made on those levels whichever engine
     * raised a rule, so the lookup is here rather than inside the syntax engine: a
     * specification that levels {@code BR-CL-13} down for its own profile has levelled the
     * rule, not the artefact that reports it, and the native pack reports the same
     * identifier over the same invoice.
     *
     * <p>Where the input is XML the table of its syntax answers, which is the table the
     * syntax engine ran with; where the document was never XML there is no syntax to
     * choose one by, and only what every table of the profile agrees on is taken
     * ({@link ProfileLevels}).
     *
     * @param syntax  what the input was written in
     * @param profile the customization identifier the document names in BT-24
     * @return the levels, which level nothing where the document names no profile or the
     *         pack has no table for it
     * @throws CheckException if the pack cannot be read
     */
    public ProfileLevels levels(InputSyntax syntax, String profile) {
        if (profile.isEmpty()) {
            return ProfileLevels.none();
        }
        try {
            return syntax.invoiceSyntax()
                    .map(xr -> named == null
                            ? catalog.levels(xr, profile)
                            : ProfileLevels.of(named, xr, profile))
                    .orElseGet(() -> named == null
                            ? catalog.levels(profile)
                            : ProfileLevels.of(named, profile));
        } catch (PackException e) {
            throw CheckException.input("the validation pack cannot be read: "
                    + e.getMessage(), e);
        }
    }

    /**
     * Tells whether the findings against the core model leave the verdict open for a
     * document of this profile: it names an extension of EN 16931 that the chosen pack
     * carries no rules for ({@link PackSelection#unknownExtension()}), or, for an XML input,
     * another edition of it ({@link PackSelection#unknownEdition()}), and {@code --pack}
     * named no pack.
     *
     * <p>A pack the caller named is a request to be judged by its rules, so its findings
     * decide as found; that is the way to ask strictly for the core model. The syntax engine
     * makes the same choice from the same selection, so the artefacts, the structural layers
     * and the native rules of one run use one measure.
     *
     * <p>Where the document was never XML, there is no syntax to select by, and the answer is
     * yes only where it is yes for every syntax: a pack that carries rules for the extension
     * in one syntax has rules for it. Such a document states its edition in
     * {@code semanticModel} and is measured by that one, so an edition in BT-24 opens nothing.
     *
     * @param syntax  what the input was written in
     * @param profile the customization identifier the document names in BT-24
     * @return whether the findings against the core model are reported and do not decide
     */
    public boolean coreFindingsOpen(InputSyntax syntax, String profile) {
        if (named != null || profile.isEmpty()) {
            return false;
        }
        try {
            return syntax.invoiceSyntax()
                    .map(xr -> catalog.select(xr, profile))
                    .map(chosen -> chosen.unknownExtension() || chosen.unknownEdition())
                    .orElseGet(() -> Arrays.stream(InvoiceSyntax.values())
                            .allMatch(xr -> catalog.select(xr, profile).unknownExtension()));
        } catch (PackException e) {
            // The catalog refuses a choice only where several packs recognize the profile,
            // so the extension is one some pack has rules for.
            return false;
        }
    }

    private static Path path(String entry, String source) {
        try {
            return Path.of(entry);
        } catch (InvalidPathException e) {
            throw CheckException.input(source + " names " + entry + ", which is not a path", e);
        }
    }
}

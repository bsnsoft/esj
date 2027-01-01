package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.xr.XrImporter;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * What one run of the syntax engine is allowed to do.
 *
 * <p>Two of the three are limits, and a limit is policy rather than a property of a
 * document: a caller who reads invoices from strangers sets them low and refuses a
 * document rather than spending minutes on it, and a caller who processes its own
 * archive raises them. Reaching either of them ends the run in a
 * {@link EsjLimitException} and not in a verdict, so a document nobody managed to
 * check never reads as an invalid one.
 *
 * <p>Instances are immutable; every {@code with} method returns a new one.
 */
public final class SyntaxOptions {

    /**
     * The largest input a run accepts unless it is told otherwise: the bound the importer
     * of this project reads within, four mebibytes. It is taken from there rather than
     * written again, because a document the validator accepts and the importer refuses,
     * or the other way round, is a difference nobody asked for. An EN 16931 invoice is a
     * small document, and the cost of the artefacts does not grow with the size of the
     * input in a straight line.
     */
    private static final long DEFAULT_MAX_INPUT_BYTES = XrImporter.defaultMaxInputBytes();

    /**
     * How long a run may take unless it is told otherwise: five minutes.
     *
     * <p>It is a ceiling and not a budget. An ordinary invoice is validated in well under
     * a second, and a default this far above that is there for the document that is
     * pathological rather than for the one that is large; a caller that wants a tight
     * answer sets a tight number.
     */
    private static final Duration DEFAULT_MAX_RUNTIME = Duration.ofMinutes(5);

    private static final SyntaxOptions DEFAULTS = new SyntaxOptions(null, null,
            DEFAULT_MAX_INPUT_BYTES, DEFAULT_MAX_RUNTIME, false, false);

    private final Pack pack;
    /** The catalog to choose among, {@code null} for the bundled one, read when asked. */
    private final PackCatalog packs;
    private final long maxInputBytes;
    private final Duration maxRuntime;
    private final boolean asPublished;
    private final boolean schemaOnly;

    private SyntaxOptions(Pack pack, PackCatalog packs, long maxInputBytes,
                          Duration maxRuntime, boolean asPublished, boolean schemaOnly) {
        this.pack = pack;
        this.packs = packs;
        this.maxInputBytes = maxInputBytes;
        this.maxRuntime = maxRuntime;
        this.asPublished = asPublished;
        this.schemaOnly = schemaOnly;
    }

    /**
     * Returns the options a run uses unless it is given others: the bundled pack that
     * recognizes the profile of the document ({@link PackCatalog#bundled()}), four
     * mebibytes of input and five minutes. The accessors say why.
     *
     * @return the default options
     */
    public static SyntaxOptions defaults() {
        return DEFAULTS;
    }

    /**
     * Returns the pack this run uses, or an empty optional where the run chooses one of
     * the bundled packs by the profile of the document.
     *
     * @return the pack
     */
    public Optional<Pack> pack() {
        return Optional.ofNullable(pack);
    }

    /**
     * Returns the packs this run chooses among where it was given no single pack: the
     * bundled ones unless {@link #withPacks(PackCatalog)} named others beside them.
     *
     * @return the catalog
     */
    public PackCatalog packs() {
        return packs == null ? PackCatalog.bundled() : packs;
    }

    /**
     * Returns the largest input this run accepts, in bytes; by default the bound the
     * importer of this project reads within, four mebibytes. It is taken from there rather
     * than written again, because a document the validator accepts and the importer
     * refuses, or the other way round, is a difference nobody asked for. An EN 16931
     * invoice is a small document, and the cost of the artefacts does not grow with the
     * size of the input in a straight line.
     *
     * @return the bound
     */
    public long maxInputBytes() {
        return maxInputBytes;
    }

    /**
     * Returns how long this run may take; five minutes by default.
     *
     * <p>It is a ceiling and not a budget. An ordinary invoice is validated in well under
     * a second, and a default this far above that is there for the document that is
     * pathological rather than for the one that is large; a caller that wants a tight
     * answer sets a tight number.
     *
     * @return the bound
     */
    public Duration maxRuntime() {
        return maxRuntime;
    }

    /**
     * Returns options that run one pack rather than choosing among the bundled ones.
     * A pack named this way decides by its findings even where the document names an
     * extension it carries no rules for: naming it asks strictly for the core model
     * (see {@link SyntaxReport#coreFindingsOpen()}).
     *
     * @param pack the pack to run
     * @return the new options
     * @throws NullPointerException if {@code pack} is {@code null}
     */
    public SyntaxOptions withPack(Pack pack) {
        return new SyntaxOptions(Objects.requireNonNull(pack, "pack"), packs,
                maxInputBytes, maxRuntime, asPublished, schemaOnly);
    }

    /**
     * Returns options that choose among the packs of a catalog — the bundled packs and the
     * ones of the pack directories it was read from — by the profile of the document. A
     * pack named with {@link #withPack(Pack)} still takes precedence over the choice.
     *
     * @param packs the packs to choose among
     * @return the new options
     * @throws NullPointerException if {@code packs} is {@code null}
     */
    public SyntaxOptions withPacks(PackCatalog packs) {
        return new SyntaxOptions(pack, Objects.requireNonNull(packs, "packs"),
                maxInputBytes, maxRuntime, asPublished, schemaOnly);
    }

    /**
     * Returns options with another bound on the input.
     *
     * @param maxInputBytes the largest input to accept, in bytes
     * @return the new options
     * @throws IllegalArgumentException if the bound is not positive
     */
    public SyntaxOptions withMaxInputBytes(long maxInputBytes) {
        if (maxInputBytes <= 0) {
            throw new IllegalArgumentException("an input bound is a positive number of bytes");
        }
        return new SyntaxOptions(pack, packs, maxInputBytes, maxRuntime, asPublished,
                schemaOnly);
    }

    /**
     * Returns options with another bound on the time.
     *
     * @param maxRuntime how long a run may take
     * @return the new options
     * @throws IllegalArgumentException if the bound is not positive
     * @throws NullPointerException     if {@code maxRuntime} is {@code null}
     */
    public SyntaxOptions withMaxRuntime(Duration maxRuntime) {
        Objects.requireNonNull(maxRuntime, "maxRuntime");
        if (maxRuntime.isZero() || maxRuntime.isNegative()) {
            throw new IllegalArgumentException("a time bound is a positive duration");
        }
        return new SyntaxOptions(pack, packs, maxInputBytes, maxRuntime, asPublished,
                schemaOnly);
    }

    /**
     * Tells whether the findings of a rule keep the level its artefact gave them where the
     * pack records a known defect of that rule ({@link Pack#knownDefects()}); by default
     * they do not.
     *
     * <p>A comparison with another tool that runs the same artefacts asks for this, so that
     * both read the same findings at the same levels. The findings of a defect are named in
     * {@link SyntaxReport#knownDefects()} either way.
     *
     * @return whether the rules run as they were published
     */
    @Preview
    public boolean asPublished() {
        return asPublished;
    }

    /**
     * Returns options under which the findings of a rule with a known defect keep, or lose,
     * the level their artefact gave them where the condition of the defect holds.
     *
     * @param asPublished whether the rules run as they were published
     * @return the new options
     */
    @Preview
    public SyntaxOptions withAsPublished(boolean asPublished) {
        return new SyntaxOptions(pack, packs, maxInputBytes, maxRuntime, asPublished,
                schemaOnly);
    }

    /**
     * Tells whether a run checks the XML and the schema of its syntax and leaves the rule
     * sets out; by default it does not.
     *
     * <p>The schema alone says whether a document is in the format at all, and it is read
     * as a stream. The rule sets need the whole document as a tree, which is what costs
     * the memory and the time on a very large file. A run that leaves them out reaches
     * {@code INVALID} on a schema error and {@code INDETERMINATE} otherwise, and every rule
     * set it left out is listed with
     * {@link SkippedComponent.Reason#SKIPPED_BY_CALLER}.
     *
     * @return whether the rule sets are left out
     */
    @Preview
    public boolean schemaOnly() {
        return schemaOnly;
    }

    /**
     * Returns options that run, or do not run, the rule sets of the pack beside the schema.
     *
     * @param schemaOnly whether the rule sets are left out
     * @return the new options
     */
    @Preview
    public SyntaxOptions withSchemaOnly(boolean schemaOnly) {
        return new SyntaxOptions(pack, packs, maxInputBytes, maxRuntime, asPublished,
                schemaOnly);
    }
}

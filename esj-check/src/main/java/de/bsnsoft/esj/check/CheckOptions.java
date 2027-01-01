package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.json.Limits;
import de.bsnsoft.esj.sign.DomainRecords;
import de.bsnsoft.esj.syntax.SyntaxOptions;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * What an {@link InvoiceCheck} runs, and within which bounds.
 *
 * <p>{@link #defaults()} runs what {@code esj validate} runs without options: the official
 * artefacts in full, the native rules, the structural layers up to the cardinality layer and
 * the comparison with the pages of a PDF, within the bounds of {@code --limits default}. One
 * thing differs: the pack directories of the environment variable {@code ESJ_PACKS} are not
 * read, because a library reads no environment; {@link #withPackDirectories} names them.
 *
 * <p>Instances are immutable; every {@code with} method returns a new one.
 */
@Preview
public final class CheckOptions {

    private static final CheckOptions DEFAULTS = new CheckOptions(true, OfficialArtefacts.FULL,
            false, List.of(), null, List.of(), true, null, null,
            SyntaxOptions.defaults().maxRuntime(), false, null, null, null);

    private final boolean nativeRules;
    private final OfficialArtefacts officialArtefacts;
    private final boolean asPublished;
    private final List<Path> packDirectories;
    private final String pack;
    private final List<String> extensions;
    private final boolean pageCheck;
    private final DomainRecords signatureRecords;
    private final LocalDate received;
    private final Duration maxRuntime;
    private final boolean largeLimits;
    private final Long maxXmlBytes;
    private final Long maxPdfBytes;
    private final Limits readerLimits;

    private CheckOptions(boolean nativeRules,
                         OfficialArtefacts officialArtefacts,
                         boolean asPublished,
                         List<Path> packDirectories,
                         String pack,
                         List<String> extensions,
                         boolean pageCheck,
                         DomainRecords signatureRecords,
                         LocalDate received,
                         Duration maxRuntime,
                         boolean largeLimits,
                         Long maxXmlBytes,
                         Long maxPdfBytes,
                         Limits readerLimits) {
        this.nativeRules = nativeRules;
        this.officialArtefacts = officialArtefacts;
        this.asPublished = asPublished;
        this.packDirectories = List.copyOf(packDirectories);
        this.pack = pack;
        this.extensions = List.copyOf(extensions);
        this.pageCheck = pageCheck;
        this.signatureRecords = signatureRecords;
        this.received = received;
        this.maxRuntime = maxRuntime;
        this.largeLimits = largeLimits;
        this.maxXmlBytes = maxXmlBytes;
        this.maxPdfBytes = maxPdfBytes;
        this.readerLimits = readerLimits;
    }

    /**
     * Returns the options {@code esj validate} runs with when it is given none.
     *
     * @return the defaults
     */
    public static CheckOptions defaults() {
        return DEFAULTS;
    }

    /**
     * Returns these options with the native business rules of EN 16931 on or off, as
     * {@code --rules en16931} and {@code --rules none}. Default: on.
     *
     * @param run whether they run
     * @return the new options
     */
    public CheckOptions withNativeRules(boolean run) {
        return new CheckOptions(run, officialArtefacts, asPublished, packDirectories, pack,
                extensions, pageCheck, signatureRecords, received, maxRuntime, largeLimits,
                maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with another share of the official artefacts. Default:
     * {@link OfficialArtefacts#FULL}.
     *
     * @param artefacts how much of them runs
     * @return the new options
     */
    public CheckOptions withOfficialArtefacts(OfficialArtefacts artefacts) {
        return new CheckOptions(nativeRules, Objects.requireNonNull(artefacts, "artefacts"),
                asPublished, packDirectories, pack, extensions, pageCheck, signatureRecords,
                received, maxRuntime, largeLimits, maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with every finding of an official artefact kept at the level it
     * was published with, as {@code --as-published}. Without it, a finding that a pack names
     * as a known defect of the published rule is a warning. Default: off.
     *
     * @param published whether the published levels are kept
     * @return the new options
     */
    public CheckOptions withAsPublished(boolean published) {
        return new CheckOptions(nativeRules, officialArtefacts, published, packDirectories,
                pack, extensions, pageCheck, signatureRecords, received, maxRuntime,
                largeLimits, maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with pack directories, as {@code --packs}: every
     * {@code <id>/<version>/<release>/pack.json} below them joins the bundled packs.
     *
     * @param directories the directories, in the order they are searched
     * @return the new options
     */
    public CheckOptions withPackDirectories(List<Path> directories) {
        List<Path> copied = new ArrayList<>();
        for (Path directory : directories) {
            copied.add(Objects.requireNonNull(directory, "directory"));
        }
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, copied, pack,
                extensions, pageCheck, signatureRecords, received, maxRuntime, largeLimits,
                maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with one pack named, as {@code --pack}: a directory that holds
     * a {@code pack.json}, or the identity of a bundled pack or of one in a pack directory.
     * Without it, the pack that recognizes the profile of the invoice runs.
     *
     * @param named the directory or the identity, or {@code null} for none
     * @return the new options
     */
    public CheckOptions withPack(String named) {
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                named, extensions, pageCheck, signatureRecords, received, maxRuntime,
                largeLimits, maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with extension registries loaded, as {@code --extension}, so
     * that their terms are checked rather than reported as not checked.
     *
     * @param names {@code xrechnung}, {@code b2c}, or both
     * @return the new options
     */
    public CheckOptions withExtensions(List<String> names) {
        List<String> copied = new ArrayList<>();
        for (String name : names) {
            copied.add(Objects.requireNonNull(name, "name"));
        }
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, copied, pageCheck, signatureRecords, received, maxRuntime, largeLimits,
                maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with the comparison with the pages of a PDF on or off, as
     * {@code --no-page-check}. It changes neither the verdict nor anything else of the
     * result but {@link CheckResult#pages()}. Default: on.
     *
     * @param check whether the pages are compared
     * @return the new options
     */
    public CheckOptions withPageCheck(boolean check) {
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, extensions, check, signatureRecords, received, maxRuntime, largeLimits,
                maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with the domain signature checked, as {@code --check-signature}.
     * The answer is in {@link CheckResult#signature()} and weighs nothing for the verdict.
     * Default: not checked.
     *
     * @param records what the domains publish, for example
     *                {@link de.bsnsoft.esj.sign.DnsRecords#system()}
     * @return the new options
     */
    public CheckOptions withSignatureCheck(DomainRecords records) {
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, extensions, pageCheck, Objects.requireNonNull(records, "records"),
                received, maxRuntime, largeLimits, maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with the day the invoices arrived, as {@code --received}: the
     * day against which a key is valid and which decides whether an invoice should be
     * signed. Default: the day of each check.
     *
     * @param day the day
     * @return the new options
     */
    public CheckOptions withReceived(LocalDate day) {
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, extensions, pageCheck, signatureRecords,
                Objects.requireNonNull(day, "day"), maxRuntime, largeLimits, maxXmlBytes,
                maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with another time limit over the whole check, as
     * {@code --max-runtime}. Default: that of the official artefacts.
     *
     * @param limit the time, more than zero
     * @return the new options
     * @throws IllegalArgumentException if the time is zero or less
     */
    public CheckOptions withMaxRuntime(Duration limit) {
        Objects.requireNonNull(limit, "limit");
        if (limit.isZero() || limit.isNegative()) {
            throw new IllegalArgumentException("the time limit must be more than zero, not "
                    + limit);
        }
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, extensions, pageCheck, signatureRecords, received, limit, largeLimits,
                maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with the bounds of {@code --limits large} or
     * {@code --limits default}, before the bounds set one by one. Default: off.
     *
     * @param large whether the large profile applies
     * @return the new options
     */
    public CheckOptions withLargeLimits(boolean large) {
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, extensions, pageCheck, signatureRecords, received, maxRuntime, large,
                maxXmlBytes, maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with another bound on the bytes of an XML invoice, as
     * {@code --max-input-bytes}; it bounds an invoice inside a PDF as well.
     *
     * @param bytes the bound, more than zero
     * @return the new options
     * @throws IllegalArgumentException if the bound is zero or less
     */
    public CheckOptions withMaxXmlBytes(long bytes) {
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, extensions, pageCheck, signatureRecords, received, maxRuntime,
                largeLimits, positive(bytes), maxPdfBytes, readerLimits);
    }

    /**
     * Returns these options with another bound on the bytes of a PDF, as
     * {@code --max-pdf-bytes}.
     *
     * @param bytes the bound, more than zero
     * @return the new options
     * @throws IllegalArgumentException if the bound is zero or less
     */
    public CheckOptions withMaxPdfBytes(long bytes) {
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, extensions, pageCheck, signatureRecords, received, maxRuntime,
                largeLimits, maxXmlBytes, positive(bytes), readerLimits);
    }

    /**
     * Returns these options with other bounds on what is read into the semantic model: the
     * size of the document, the number of values, the length of a string and the rest of
     * the bounds of the specification, section 12.2.
     *
     * @param limits the bounds
     * @return the new options
     */
    public CheckOptions withReaderLimits(Limits limits) {
        return new CheckOptions(nativeRules, officialArtefacts, asPublished, packDirectories,
                pack, extensions, pageCheck, signatureRecords, received, maxRuntime,
                largeLimits, maxXmlBytes, maxPdfBytes, Objects.requireNonNull(limits, "limits"));
    }

    /**
     * Tells whether the native business rules run.
     *
     * @return whether they run
     */
    public boolean nativeRules() {
        return nativeRules;
    }

    /**
     * Returns how much of the official artefacts runs.
     *
     * @return the share
     */
    public OfficialArtefacts officialArtefacts() {
        return officialArtefacts;
    }

    /**
     * Tells whether every finding of an official artefact keeps its published level.
     *
     * @return whether it does
     */
    public boolean asPublished() {
        return asPublished;
    }

    /**
     * Returns the pack directories.
     *
     * @return the directories, in the order they are searched
     */
    public List<Path> packDirectories() {
        return packDirectories;
    }

    /**
     * Returns the pack that was named.
     *
     * @return the directory or the identity, or an empty optional
     */
    public Optional<String> pack() {
        return Optional.ofNullable(pack);
    }

    /**
     * Returns the extension registries that are loaded.
     *
     * @return their names
     */
    public List<String> extensions() {
        return extensions;
    }

    /**
     * Tells whether the pages of a PDF are compared with the invoice.
     *
     * @return whether they are
     */
    public boolean pageCheck() {
        return pageCheck;
    }

    /**
     * Returns what the domains publish, where the signature is checked.
     *
     * @return the records, or an empty optional where no signature is checked
     */
    public Optional<DomainRecords> signatureRecords() {
        return Optional.ofNullable(signatureRecords);
    }

    /**
     * Returns the day the invoices arrived, where one was set.
     *
     * @return the day, or an empty optional for the day of each check
     */
    public Optional<LocalDate> received() {
        return Optional.ofNullable(received);
    }

    /**
     * Returns the time limit over the whole check.
     *
     * @return the time
     */
    public Duration maxRuntime() {
        return maxRuntime;
    }

    /**
     * Tells whether the bounds of {@code --limits large} apply.
     *
     * @return whether they do
     */
    public boolean largeLimits() {
        return largeLimits;
    }

    /**
     * Returns the bound on the bytes of an XML invoice, where one was set.
     *
     * @return the bound, or empty for that of the profile
     */
    public OptionalLong maxXmlBytes() {
        return maxXmlBytes == null ? OptionalLong.empty() : OptionalLong.of(maxXmlBytes);
    }

    /**
     * Returns the bound on the bytes of a PDF, where one was set.
     *
     * @return the bound, or empty for that of the profile
     */
    public OptionalLong maxPdfBytes() {
        return maxPdfBytes == null ? OptionalLong.empty() : OptionalLong.of(maxPdfBytes);
    }

    /**
     * Returns the bounds on what is read into the semantic model, where they were set.
     *
     * @return the bounds, or empty for those of the profile
     */
    public Optional<Limits> readerLimits() {
        return Optional.ofNullable(readerLimits);
    }

    private static long positive(long bytes) {
        if (bytes <= 0) {
            throw new IllegalArgumentException("a bound must be more than zero, not " + bytes);
        }
        return bytes;
    }
}

package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.validate.ValidationStatus;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import de.bsnsoft.esj.xr.internal.XmlFrontDoor;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.sf.saxon.s9api.XdmNode;

/**
 * Validates a UBL 2.1 or UN/CEFACT CII invoice against the official validation artefacts
 * of its profile.
 *
 * <p>Three blocks run, in this order, and the first one that fails is the last one that
 * runs:
 *
 * <ol>
 *   <li><strong>XML.</strong> Well-formedness with the parser of {@code XmlFrontDoor} —
 *       no document type declaration, no external entity, no XInclude — and the encoding
 *       the document declares against the bytes it carries. A document that is not
 *       well-formed has no elements to validate, and one whose encoding is not what it
 *       says has no text to read, so neither goes on to the schema.</li>
 *   <li><strong>XSD.</strong> The schema modules of the syntax, from the pack. A document
 *       that is not valid against its own schema does not go on to the rules: an element
 *       in a place the schema forbids makes every rule that looks for it say something
 *       about a document nobody sent.</li>
 *   <li><strong>Schematron.</strong> The compiled rule sets of the pack that apply to the
 *       document's syntax and profile — the EN 16931 artefacts of CEN/TC 434 and the
 *       artefacts of the core invoice usage specification the document names — run as
 *       data, and their report turned into findings.</li>
 * </ol>
 *
 * <p>The answer is a {@link SyntaxReport}: a verdict, the findings in a deterministic
 * order, and what ran and what did not with the reason. Two runs over the same bytes with
 * the same pack produce the same verdict, the same findings in the same order and the
 * same rule identifiers. One thing in a report is not this module's to fix: the sentence
 * of a schema finding comes from the validator of the platform, which writes it in the
 * default locale of the virtual machine and ignores the property that asks it for
 * another, so an application whose reports travel between machines fixes that locale for
 * its process as the {@code esj} command line does.
 *
 * <p>What this engine does not do is decide anything itself. Every rule is the
 * publisher's, every message is the publisher's wording, and both levels a finding
 * carries are the publishers' too: {@link SyntaxFinding#flag()} is the flag the artefact
 * set on the rule, and {@link SyntaxFinding#severity()} is what the core invoice usage
 * specification of the document says a rule of that name means for a document of its own
 * profile, which is the flag unless that specification levels it itself. The findings are
 * about the document's binding to its XML syntax; they are a layer of their own and are
 * never presented as conformance to the ESJ format, which layers L1 to L3 of the
 * specification define.
 *
 * <h2>An extension this run has no rules for</h2>
 *
 * <p>A document whose BT-24 names an extension of EN 16931 that no rule set of the chosen
 * pack is written for ({@link PackSelection#unknownExtension()}) is still checked against
 * the rule sets of the core model, which apply to it by a pattern. Their findings are
 * reported and do not decide: every fatal one is levelled to a warning, its flag stays the
 * artefact's, and {@link SyntaxReport#coreFindingsOpen()} says so. The verdict is then
 * {@code INDETERMINATE}. The XML and the schema of the syntax still decide. A pack named
 * with {@link SyntaxOptions#withPack(Pack)} is a request to be judged by its rules, and its
 * findings decide as found.
 *
 * <h2>Known defects of published rules</h2>
 *
 * <p>A pack may record that one of its published rules refuses what EN 16931 allows
 * ({@link Pack#knownDefects()}). A fatal finding of such a rule is levelled to a warning
 * where the condition of the defect holds at the node the finding is about, and only there;
 * another violation of the same rule in the same document stays fatal. The flag stays the
 * artefact's, and {@link SyntaxReport#knownDefects()} names each such finding with its
 * defect. {@link SyntaxOptions#withAsPublished(boolean)} keeps the level of the artefact.
 *
 * <h2>The schema alone</h2>
 *
 * <p>{@link SyntaxOptions#withSchemaOnly(boolean)} runs the check of the XML and the schema
 * of the syntax and leaves the rule sets out. The document is then read as a stream and
 * never built as a tree, so the memory stays near that of a streaming read. The verdict is
 * {@code INVALID} on a schema error and {@code INDETERMINATE} otherwise.
 *
 * <h2>Limits</h2>
 *
 * <p>A run reaches a verdict or it raises an exception; it never reports a limit as an
 * invalid document. An input larger than {@link SyntaxOptions#maxInputBytes()} and a run
 * still going at {@link SyntaxOptions#maxRuntime()} both raise an
 * {@link EsjLimitException}, which names the bound as {@code maxInputBytes} or
 * {@code maxRuntime}, and a document of a syntax no pack binds raises
 * {@link SyntaxNotSupportedException}.
 *
 * <h2>Cost</h2>
 *
 * <p>Compiling the schema library and the rule sets is the expensive part and does not
 * depend on the document, so each artefact is compiled once per process and shared from
 * there. A process that validates one invoice and exits pays it; a process that validates
 * many pays it once, and {@link SyntaxReport#ran()} reports both halves separately so
 * that the difference is visible rather than assumed.
 */
public final class SyntaxValidator {

    private SyntaxValidator() {
        throw new AssertionError("no instances");
    }

    /**
     * Validates a document with the default options.
     *
     * @param xml the bytes of the document
     * @return the report
     * @throws EsjLimitException           if a limit of {@link SyntaxOptions#defaults()}
     *                                     was reached
     * @throws SyntaxNotSupportedException if no pack binds this document
     * @throws PackException               if a pack cannot be read or run
     * @throws NullPointerException        if {@code xml} is {@code null}
     */
    public static SyntaxReport validate(byte[] xml) {
        return validate(xml, SyntaxOptions.defaults());
    }

    /**
     * Validates a document.
     *
     * @param xml     the bytes of the document
     * @param options what this run is allowed to do
     * @return the report
     * @throws EsjLimitException           if a limit of the options was reached, in which
     *                                     case the document has no verdict
     * @throws SyntaxNotSupportedException if the root element belongs to no syntax the
     *                                     standard binds, or the pack carries nothing
     *                                     that applies to it
     * @throws PackException               if a pack cannot be read or run
     * @throws NullPointerException        if an argument is {@code null}
     */
    public static SyntaxReport validate(byte[] xml, SyntaxOptions options) {
        Objects.requireNonNull(xml, "xml");
        Objects.requireNonNull(options, "options");
        if (xml.length > options.maxInputBytes()) {
            throw new EsjLimitException("the document is " + xml.length + " bytes long,"
                    + " and this run was given " + options.maxInputBytes()
                    + ", so it has no verdict", new EsjLimitException.Bound("maxInputBytes",
                    options.maxInputBytes(), "bytes"));
        }
        long start = System.nanoTime();
        Budget budget = Budget.of(options.maxRuntime());

        // A run without the rule sets needs no tree of the document: the schema reads the
        // bytes as a stream, and so does the check of the XML here.
        XdmNode document;
        InvoiceSyntax syntax;
        String customizationId;
        List<SyntaxFinding> findings;
        if (options.schemaOnly()) {
            XmlCheck.Scan scanned = budget.call("reading the document",
                    () -> XmlCheck.scan(xml));
            if (scanned.root().isEmpty()) {
                return report(scanned.findings(), List.of(), List.of(), Optional.empty(), "",
                        Optional.empty(), Optional.empty(), false, false, false, List.of(),
                        start);
            }
            String[] root = scanned.root().orElseThrow();
            syntax = InvoiceSyntax.of(root[0], root[1]).orElseThrow(() ->
                    notSupported(root[1]));
            document = null;
            customizationId = scanned.customizationId();
            findings = new ArrayList<>(scanned.findings());
        } else {
            XmlCheck.Result parsed = budget.call("reading the document",
                    () -> XmlCheck.check(xml));
            if (parsed.document().isEmpty()) {
                return report(parsed.findings(), List.of(), List.of(), Optional.empty(), "",
                        Optional.empty(), Optional.empty(), false, false, false, List.of(),
                        start);
            }
            document = parsed.document().get();
            XdmNode root = XmlFrontDoor.rootElement(document);
            syntax = XmlFrontDoor.detect(root).orElseThrow(() ->
                    notSupported(root.getNodeName().getLocalName()));
            customizationId = Profiles.customizationId(root, syntax);
            findings = new ArrayList<>(parsed.findings());
        }
        PackSelection selection = options.pack()
                .map(pack -> pack.select(syntax, customizationId))
                .orElseGet(() -> options.packs().select(syntax, customizationId));
        if (selection.applied().isEmpty()) {
            throw new SyntaxNotSupportedException("the pack " + selection.pack().directory()
                    + " carries no artefact for a " + Syntaxes.title(syntax)
                    + " of this profile");
        }

        // A pack the caller named is a request to be judged by its rules, so it is the way to
        // ask strictly for the core model; only a pack the document chose leaves an unknown
        // extension open.
        boolean coreOpen = options.pack().isEmpty() && selection.unknownExtension();
        List<ComponentRun> ran = new ArrayList<>();
        List<SkippedComponent> skipped = new ArrayList<>(selection.skipped());
        List<KnownDefectFinding> defects = new ArrayList<>();
        Pack pack = selection.pack();

        boolean schemaValid = true;
        for (PackComponent component : selection.applied(ComponentRole.XSD)) {
            String entry = component.entry(Syntaxes.token(syntax)).orElseThrow();
            XsdCheck.Result result =
                    XsdCheck.run(xml, pack, component, entry, syntax, budget);
            findings.addAll(result.findings());
            ran.add(new ComponentRun(component.name(), Engine.XSD, result.duration(),
                    result.compilation(), false));
            schemaValid &= result.findings().stream().noneMatch(SyntaxFinding::fatal);
        }

        for (PackComponent component : selection.applied(ComponentRole.SCHEMATRON_XSLT)) {
            if (document == null) {
                skipped.add(new SkippedComponent(component.name(),
                        SkippedComponent.Reason.SKIPPED_BY_CALLER,
                        "the caller asked for the schema alone (--schema-only)"));
                continue;
            }
            if (!schemaValid) {
                skipped.add(new SkippedComponent(component.name(),
                        SkippedComponent.Reason.SCHEMA_INVALID,
                        "the document is not valid against the schema of its syntax, and a"
                        + " rule set run over it would describe a document nobody sent"));
                continue;
            }
            String entry = component.entry(Syntaxes.token(syntax)).orElseThrow();
            SchematronCheck.Result result = SchematronCheck.run(document, pack, component,
                    entry, selection.levels(), budget);
            List<KnownDefect> known = pack.knownDefects().stream()
                    .filter(defect -> defect.component().equals(component.name())).toList();
            List<SyntaxFinding> found = budget.call("the known defects of " + entry,
                    () -> KnownDefects.apply(document, result.findings(), known,
                            options.asPublished(), defects));
            findings.addAll(coreOpen && selection.appliesByPattern(component)
                    ? open(found) : found);
            ran.add(new ComponentRun(component.name(), Engine.SCHEMATRON, result.duration(),
                    result.compilation(), result.stopped()));
        }

        return report(findings, ran, skipped, Optional.of(syntax), customizationId,
                Optional.of(pack), selection.profileNote(),
                selection.profileRulesSkipped(), selection.profileRulesMissing(), coreOpen,
                defects, start);
    }

    private static SyntaxNotSupportedException notSupported(String localName) {
        return new SyntaxNotSupportedException("the root element of this document is "
                + localName + ", and the standard binds"
                + " only UBL Invoice, UBL CreditNote and CrossIndustryInvoice");
    }

    /**
     * Returns findings of a rule set of the core model with every fatal one levelled to a
     * warning, for a document that names an extension this run has no rules for.
     *
     * <p>A warning rather than information, because nobody here knows whether the extension
     * allows what the rule forbids: the reader is to look at it. The flag stays the
     * artefact's, so the finding still says what the rule set itself made of it.
     */
    private static List<SyntaxFinding> open(List<SyntaxFinding> findings) {
        List<SyntaxFinding> open = new ArrayList<>(findings.size());
        for (SyntaxFinding finding : findings) {
            open.add(!finding.fatal() ? finding : new SyntaxFinding(finding.engine(),
                    finding.category(), Severity.WARNING, finding.flag(), finding.code(),
                    finding.message(), finding.location(), finding.line(), finding.column(),
                    finding.packId(), finding.packVersion(), finding.packRelease(),
                    finding.component()));
        }
        return open;
    }

    private static SyntaxReport report(List<SyntaxFinding> findings,
                                       List<ComponentRun> ran,
                                       List<SkippedComponent> skipped,
                                       Optional<InvoiceSyntax> syntax,
                                       String customizationId,
                                       Optional<Pack> pack,
                                       Optional<String> profileNote,
                                       boolean profileRulesSkipped,
                                       boolean profileRulesMissing,
                                       boolean coreFindingsOpen,
                                       List<KnownDefectFinding> knownDefects,
                                       long start) {
        List<SyntaxFinding> ordered = new ArrayList<>(findings);
        ordered.sort(SyntaxFinding.ORDER);
        // A finding of a defect that the open levelling made a warning as well is listed as
        // the report lists it, so that the pair names the finding a reader sees.
        List<KnownDefectFinding> defects = new ArrayList<>();
        for (KnownDefectFinding defect : knownDefects) {
            SyntaxFinding listed = defect.finding();
            for (SyntaxFinding finding : ordered) {
                if (sameButLevel(finding, listed)) {
                    listed = finding;
                    break;
                }
            }
            defects.add(new KnownDefectFinding(listed, defect.defect()));
        }
        defects.sort((one, two) -> SyntaxFinding.ORDER.compare(one.finding(), two.finding()));
        boolean byCaller = skipped.stream().anyMatch(component ->
                component.reason() == SkippedComponent.Reason.SKIPPED_BY_CALLER);
        return new SyntaxReport(verdict(ordered, profileRulesMissing || byCaller), syntax,
                customizationId, pack, ordered, ran,
                skipped, profileNote, profileRulesSkipped, profileRulesMissing,
                Duration.ofNanos(System.nanoTime() - start), coreFindingsOpen, defects);
    }

    private static boolean sameButLevel(SyntaxFinding one, SyntaxFinding two) {
        return one.engine() == two.engine() && one.code().equals(two.code())
                && one.location().equals(two.location()) && one.message().equals(two.message())
                && one.component().equals(two.component()) && one.flag() == two.flag();
    }

    /**
     * Derives the verdict from what was found and from what was left out.
     *
     * <p>A fatal finding outranks everything: a defect found is a defect whatever else did
     * not run. Where nothing fatal was found, a rule set the document asked for and this
     * pack does not carry leaves the answer open rather than affirmative — the engine has
     * not looked at what that specification requires, and a caller that read the affirmative
     * would be told that rules nobody ran were satisfied.
     */
    private static ValidationStatus verdict(List<SyntaxFinding> findings,
            boolean rulesNotRun) {
        if (findings.stream().anyMatch(SyntaxFinding::fatal)) {
            return ValidationStatus.INVALID;
        }
        return rulesNotRun ? ValidationStatus.INDETERMINATE : ValidationStatus.VALID;
    }
}

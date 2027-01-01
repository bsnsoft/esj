package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.imports.ImportReport;
import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.sign.SignatureResult;
import de.bsnsoft.esj.validate.ValidationStatus;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a check of one input found: the verdict, why it is indeterminate where it is, the two
 * facts about the core model and the profile, every finding, and the document that was read.
 *
 * <p>The verdict follows the rule of {@code esj validate}: {@link ValidationStatus#VALID}
 * only where the complete check for that kind of input ran and found nothing fatal. A check
 * that met a bound or ran out of time has no verdict; {@link #limit()} then names what it
 * met.
 */
@Preview
public final class CheckResult {

    private final Optional<ValidationStatus> verdict;
    private final List<CheckReason> reasons;
    private final Optional<RuleState> core;
    private final Optional<ProfileFacts> profile;
    private final List<CheckFinding> findings;
    private final Optional<SemanticDocument> document;
    private final Optional<PageCheckReport> pages;
    private final Optional<SignatureResult> signature;
    private final Optional<CheckLimit> limit;
    private final Answer answer;
    private final ImportReport imported;

    CheckResult(Optional<ValidationStatus> verdict,
                List<CheckReason> reasons,
                Optional<RuleState> core,
                Optional<ProfileFacts> profile,
                List<CheckFinding> findings,
                Optional<SemanticDocument> document,
                Optional<PageCheckReport> pages,
                Optional<SignatureResult> signature,
                Optional<CheckLimit> limit,
                Answer answer,
                ImportReport imported) {
        this.verdict = Objects.requireNonNull(verdict, "verdict");
        this.reasons = List.copyOf(reasons);
        this.core = Objects.requireNonNull(core, "core");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.findings = List.copyOf(findings);
        this.document = Objects.requireNonNull(document, "document");
        this.pages = Objects.requireNonNull(pages, "pages");
        this.signature = Objects.requireNonNull(signature, "signature");
        this.limit = Objects.requireNonNull(limit, "limit");
        this.answer = Objects.requireNonNull(answer, "answer");
        this.imported = Objects.requireNonNull(imported, "imported");
    }

    /**
     * Returns the verdict.
     *
     * @return {@code VALID}, {@code INVALID} or {@code INDETERMINATE}, or an empty optional
     *         where a bound or the time limit stopped the check
     */
    public Optional<ValidationStatus> verdict() {
        return verdict;
    }

    /**
     * Returns the parts of the complete check that did not run, and why. The list is
     * non-empty exactly where the verdict is {@code INDETERMINATE}, and where a bound stopped
     * a check after the input was read.
     *
     * @return the reasons
     */
    public List<CheckReason> reasons() {
        return reasons;
    }

    /**
     * Returns whether the invoice meets the rules of the core model of EN 16931.
     *
     * @return the state, or an empty optional where the check has no verdict
     */
    public Optional<RuleState> core() {
        return core;
    }

    /**
     * Returns whether the invoice meets the rules of the profile it names.
     *
     * @return the profile and its state, or an empty optional where the check has no verdict
     */
    public Optional<ProfileFacts> profile() {
        return profile;
    }

    /**
     * Returns every finding: of the container, of the XML as bytes, of the official
     * artefacts, of the structural layers and of the native rules, in that order.
     *
     * @return the findings
     */
    public List<CheckFinding> findings() {
        return findings;
    }

    /**
     * Returns the semantic document that was read from the input.
     *
     * @return the document, or an empty optional where none could be read
     */
    public Optional<SemanticDocument> document() {
        return document;
    }

    /**
     * Returns whether the values of the invoice stand on the pages of the PDF it came out
     * of.
     *
     * @return the comparison, or an empty optional where the input was no PDF, where the
     *         check was left out and where the invoice could not be read
     */
    public Optional<PageCheckReport> pages() {
        return pages;
    }

    /**
     * Returns what the check of the domain signature found.
     *
     * @return the answer, or an empty optional where no signature check was asked for, and
     *         for an ESJ document, which is no XML and carries no signature
     */
    public Optional<SignatureResult> signature() {
        return signature;
    }

    /**
     * Returns the bound the check met, or the time limit that ran out.
     *
     * @return what was met, or an empty optional where the check ran to its end
     */
    public Optional<CheckLimit> limit() {
        return limit;
    }

    /**
     * Returns the answer for the person who received the invoice: is there something to do?
     * It is derived from the facts above and changes none of them.
     *
     * @return the answer
     */
    public Answer answer() {
        return answer;
    }

    /**
     * Returns what the reading of the file noticed: a value it left out, a line it did not
     * count, a term no registry knows. The command line prints the same notes to its error
     * stream. They say how the document came to be what it is; they are no finding on the
     * invoice and no point of the answer.
     *
     * @return the notes of the importer, empty for an ESJ document and where nothing was read
     */
    public ImportReport imported() {
        return imported;
    }

    @Override
    public String toString() {
        return "CheckResult[verdict=" + verdict.map(Enum::name).orElse("none")
                + ", findings=" + findings.size() + "]";
    }
}

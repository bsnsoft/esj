package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticType;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.internal.report.PageComparison;
import de.bsnsoft.esj.internal.report.Text;
import de.bsnsoft.esj.internal.report.ValidationOutcome;
import de.bsnsoft.esj.render.RenderLanguage;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * What a validation report says, once and for both forms it is written in.
 *
 * <p>The HTML page and the PDF are two layouts of one report, and the one thing that must
 * not differ between them is the content: a reader who is handed the PDF and a program
 * that is handed the page have to be looking at the same run. So every line of text that
 * is neither markup nor a coordinate is decided here — the labels, the identity rows, the
 * status of a check row, the head of a finding — and the two layouts only place them.
 *
 * <p>What came out of the run in somebody else's words travels unchanged. A verdict, a
 * rule identifier, a message of an artefact and the label a pack gives one of its
 * components are printed as the run wrote them; what the run wrote in this project's own
 * voice is a {@link Text.Phrased} sentence and is written in the language of the report,
 * which is what keeps a German report from being half English. What this class does do to
 * a text of the run is {@link Characters#plain(String)}: a control character that only
 * directs the reading order, or that a terminal reads as a command, would make a line of
 * the report read differently from the finding it stands for, which is the one thing a
 * report must not allow (the same rule both renderings of this module follow).
 *
 * <h2>A report is bounded</h2>
 *
 * <p>Nothing in a document bounds what it can produce: one invoice can carry a hundred
 * thousand findings, one finding can carry a message of ten megabytes, and the rendering
 * of an invoice of a few megabytes is larger again. A report is written after the verdict
 * is known and is the file somebody has to open, so it is bounded here rather than left to
 * the document: a finding list is cut with the remainder named, a text longer than
 * {@link #MAX_TEXT_CHARACTERS} is cut with the number of characters named, and an invoice
 * whose rendering would be larger than {@link #MAX_INVOICE_CHARACTERS} is left out of the
 * page with the sentence that says so and what to run instead — measured by
 * {@link #renderingCharacters(SemanticDocument)} before the rendering is made, because a
 * rendering that does not fit in the page does not fit in the heap either. Everything a bound cut is still
 * in {@code --output json}, which is the form that carries all of it.
 */
final class ReportContent {

    /**
     * How many findings of one block a report prints before it names the remainder.
     *
     * <p>The rows above the list carry the true counts, which are never cut, so a reader
     * of a report that reached the bound still has the number; what the bound saves is the
     * reader of a report about an invoice with ten thousand defects, for whom the
     * ten-thousandth article is of no use at all.
     */
    static final int MAX_FINDINGS = 200;

    /** How many characters of one message or one place a report prints. */
    static final int MAX_TEXT_CHARACTERS = 2_000;

    /** How many observations about a rendering of the invoice a report prints. */
    static final int MAX_EXPORT_NOTES = 20;

    /**
     * How large the rendering of an invoice may be for the page to carry it.
     *
     * <p>The HTML form writes the whole rendering into one attribute, escaped character by
     * character, so a rendering of a few megabytes becomes a file no browser opens
     * comfortably. A report about a large invoice is more useful without the invoice than
     * unopenable with it, and the sentence that stands in its place says where the invoice
     * is to be had.
     */
    static final int MAX_INVOICE_CHARACTERS = 2_000_000;

    /**
     * What the vendored visualization writes for one value of the document, beside the
     * characters of the value itself.
     *
     * <p>It is a measurement and not a guess: the visualization was run over generated
     * documents of 820, 4 020 and 8 020 values, whose own texts are a few characters each,
     * and wrote 1 483, 1 448 and 1 443 characters per value. The number here is rounded up
     * from those, so that the estimate the bound is applied to is never the smaller of the
     * two.
     */
    static final int CHARACTERS_PER_VALUE = 1_500;

    /**
     * Returns about how many characters the vendored visualization writes for a document,
     * without running it.
     *
     * <p>It is what {@link #MAX_INVOICE_CHARACTERS} is applied to, and it is applied
     * before the rendering rather than to it, because the rendering is the thing that does
     * not fit: sixteen thousand invoice lines are about a hundred and eighty megabytes of
     * characters, which is three hundred and seventy megabytes of heap, and a report that
     * measured them after making them would take the run down with it and lose a verdict
     * that had already been reached.
     *
     * <p>Two terms, because a document is large in two ways that do not follow from one
     * another: how many values it has — one invoice line is eight of them and costs about
     * {@link #CHARACTERS_PER_VALUE} characters apiece — and how long the values are, since
     * a value's own text is written into the page as it stands. A single value of a
     * megabyte is a page of a megabyte, in a document of twenty values.
     *
     * @param document the document the invoice section is about
     * @return the estimate, saturated at {@link Integer#MAX_VALUE}
     */
    static int renderingCharacters(SemanticDocument document) {
        long characters = 0;
        for (SemanticValue value : document.values().values()) {
            characters += CHARACTERS_PER_VALUE + value.content().length();
            if (characters >= Integer.MAX_VALUE) {
                return Integer.MAX_VALUE;
            }
        }
        return (int) characters;
    }

    private ReportContent() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the verdict of a run as the report writes it.
     *
     * <p>Neither the three states nor the word that stands for none of them is translated:
     * they are the words the tool writes in every one of its forms, and a second spelling
     * of one of them would be a second thing for a reader to look up.
     *
     * @param outcome what the run came to
     * @return the word, or {@link ValidationOutcome#NO_VERDICT} where the run reached none
     */
    static String verdict(ValidationOutcome outcome) {
        return outcome.verdict().map(Enum::name).orElse(ValidationOutcome.NO_VERDICT);
    }

    /**
     * Returns the verdicts of the subjects a run judged apart, as labelled lines.
     *
     * <p>A run over a container judged the file and the invoice inside it separately, and
     * the one word above them cannot say that a conformant container carries no EN 16931
     * invoice, or that a sound invoice sits in a file that is wrong about it. Both lines
     * are printed under the word for that reason, in both forms. Where a value of the
     * invoice is not on the pages of the PDF, a third line names it, and where its account
     * or an amount to pay was not compared with them, another says why: the word above says
     * nothing about the page, and this is where a reader would take it to.
     *
     * <p>What the check of a domain signature came to stands there as well, where the run was
     * asked for one. It is no part of the verdict, and a reader who sees {@code VALID} over a
     * forged invoice has to meet it before the end of the check table.
     *
     * @param outcome  what the run came to
     * @param language the language of the report
     * @return the lines, in report order, empty for a run with one subject and no check of a
     *         signature
     */
    static List<Line> subjects(ValidationOutcome outcome, RenderLanguage language) {
        return subjects(outcome, language, UnaryOperator.identity());
    }

    /**
     * Returns the verdicts of the subjects with each verdict word written as a page writes
     * it, which is how the page of {@code esj view} gives a reader the words of their own
     * language.
     *
     * @param outcome  what the run came to
     * @param language the language of the report
     * @param words    what a verdict word is written as
     * @return the lines, in report order: the subjects of a run that judged more than one,
     *         the comparison with the pages, the rules of the core model and of the profile,
     *         and the signature
     */
    static List<Line> subjects(ValidationOutcome outcome, RenderLanguage language,
                               UnaryOperator<String> words) {
        List<Line> lines = new ArrayList<>();
        for (ValidationOutcome.Subject subject : outcome.subjects()) {
            ReportWord label = switch (subject.judged()) {
                case CONTAINER -> ReportWord.SUBJECT_CONTAINER;
                case INVOICE -> ReportWord.SUBJECT_INVOICE;
            };
            String detail = subject.detail()
                    .map(text -> " (" + resolve(text, language) + ")").orElse("");
            lines.add(new Line(label.in(language), plain(words.apply(subject.verdict()))
                    + detail));
        }
        outcome.pages().flatMap(pages -> missing(pages, language))
                .ifPresent(names -> lines.add(new Line(
                        ReportWord.PAGES_MISMATCH.in(language), names)));
        outcome.pages().flatMap(pages -> open(pages, language))
                .ifPresent(what -> lines.add(new Line(
                        ReportWord.PAGES_OPEN.in(language), what)));
        outcome.conformance().ifPresent(facts -> {
            lines.add(new Line(ReportWord.CORE_RULES.in(language),
                    core(facts).in(language)));
            lines.add(new Line(ReportWord.PROFILE_RULES.in(language), profile(facts, language)));
        });
        outcome.blocks().stream()
                .filter(block -> block.kind() == ValidationOutcome.Block.Kind.SIGNATURE)
                .flatMap(block -> block.rows().stream().limit(1))
                .forEach(result -> lines.add(new Line(heading(
                        ValidationOutcome.Block.Kind.SIGNATURE, language),
                        status(result, language))));
        return List.copyOf(lines);
    }

    /**
     * Returns the words for the rules of the core model. A rule of the core model the profile
     * allows to be broken is what the profile was made for and not a fault of the invoice,
     * and the words say so. A broken rule that leaves the profile undecided is one of an
     * extension nobody here has rules for: for every other document it decides the profile
     * as well.
     */
    private static ReportWord core(ValidationOutcome.Conformance facts) {
        return switch (facts.core()) {
            case "met" -> ReportWord.RULES_MET;
            case "violated" -> switch (facts.profile()) {
                case "met" -> ReportWord.RULES_RELAXED;
                case "not-decided" -> ReportWord.RULES_PERHAPS_RELAXED;
                default -> ReportWord.RULES_VIOLATED;
            };
            default -> ReportWord.RULES_NOT_DECIDED;
        };
    }

    /** Returns the words for the rules of the profile, with the name of the profile. */
    private static String profile(ValidationOutcome.Conformance facts, RenderLanguage language) {
        ReportWord state = switch (facts.profile()) {
            case "met" -> ReportWord.RULES_MET;
            case "violated" -> ReportWord.RULES_VIOLATED;
            case "none" -> ReportWord.RULES_NO_PROFILE;
            default -> ReportWord.RULES_NOT_DECIDED;
        };
        if (state == ReportWord.RULES_NO_PROFILE) {
            return state.in(language);
        }
        return state.in(language) + facts.named()
                .map(name -> " — " + cut(plain(name), language)).orElse("");
    }

    /**
     * Returns the names of the values that are not on the pages of the PDF, each once.
     *
     * @param pages    the comparison
     * @param language the language of the report
     * @return the names separated by commas, empty where nothing is missing
     */
    static Optional<String> missing(PageComparison pages, RenderLanguage language) {
        List<PageComparison.Value> missing = pages.missing();
        return missing.isEmpty() ? Optional.empty()
                : Optional.of(missing.stream().map(value -> name(value.kind()).in(language))
                        .distinct().collect(Collectors.joining(", ")));
    }

    /**
     * Returns the identity of the run, as the label and value pairs the report prints.
     *
     * <p>A row whose value the run never had is left out rather than printed empty: there
     * is no semantic digest without a semantic document, and a line saying so would be a
     * line about this tool rather than about the invoice.
     *
     * <p>Three of the values come out of the document — the profile it names in BT-24, the
     * name the caller gave it, the syntax it turned out to be — so they are cut at
     * {@link #MAX_TEXT_CHARACTERS} like every other text of the run. The identity is the
     * block a reader trusts most and the one the PDF form repeats, and an element of a
     * stranger's invoice must not decide how long it is.
     *
     * @param outcome what the run came to
     * @param options the language, and the moment the caller passed
     * @return the rows, in report order
     */
    static List<Line> identity(ValidationOutcome outcome, ReportOptions options) {
        RenderLanguage language = options.language();
        ValidationOutcome.Identity identity = outcome.identity();
        List<Line> lines = new ArrayList<>();
        add(lines, ReportWord.INPUT, language, Optional.of(identity.input()));
        say(lines, ReportWord.SYNTAX, language, Optional.of(identity.syntax()));
        say(lines, ReportWord.READER, language, identity.reader());
        say(lines, ReportWord.SEMANTIC_MODEL, language, identity.semanticModel());
        add(lines, ReportWord.PROFILE, language, identity.profile());
        add(lines, ReportWord.INPUT_DIGEST, language, identity.inputSha256());
        add(lines, ReportWord.SEMANTIC_DIGEST, language, identity.semanticDigest());
        add(lines, ReportWord.DOCUMENT_DIGEST, language, identity.documentDigest());
        add(lines, ReportWord.SOURCE_DIGEST, language, identity.sourceSha256());
        boolean labelled = false;
        for (String pack : packs(identity)) {
            lines.add(new Line(labelled ? "" : ReportWord.PACKS.in(language),
                    cut(pack, language)));
            labelled = true;
        }
        add(lines, ReportWord.TOOL, language, Optional.of(identity.tool()));
        add(lines, ReportWord.TIME, language, options.time());
        return List.copyOf(lines);
    }

    /**
     * Returns one line per pack the run executed: what it was to the run, which pack it
     * was, and where it came from.
     *
     * @param identity the identity of the run
     * @return the lines, in the order the run lists the packs
     */
    static List<String> packs(ValidationOutcome.Identity identity) {
        List<String> lines = new ArrayList<>();
        for (ValidationOutcome.Pack pack : identity.packs()) {
            StringBuilder line = new StringBuilder(plain(pack.role())).append(": ")
                    .append(plain(pack.id())).append('/').append(plain(pack.version()));
            pack.release().ifPresent(release ->
                    line.append(", release ").append(plain(release)));
            pack.source().ifPresent(source -> line.append(" (").append(plain(source))
                    .append(')'));
            lines.add(line.toString());
        }
        return List.copyOf(lines);
    }

    /**
     * Returns the heading of one block.
     *
     * @param kind     which engine the block belongs to
     * @param language the language of the report
     * @return the heading
     */
    static String heading(ValidationOutcome.Block.Kind kind, RenderLanguage language) {
        return switch (kind) {
            case CONTAINER -> ReportWord.BLOCK_CONTAINER.in(language);
            case SYNTAX -> ReportWord.BLOCK_SYNTAX.in(language);
            case SEMANTIC -> ReportWord.BLOCK_SEMANTIC.in(language);
            case SIGNATURE -> ReportWord.BLOCK_SIGNATURE.in(language);
        };
    }

    /**
     * Returns what one row of the check table came to, as the report prints it.
     *
     * <p>Errors and warnings are counted apart, because only the first of them decides the
     * verdict and a row that added them together would make a document with two remarks
     * look like one with two defects.
     *
     * <p>A row that declares rather than checks carries its declaration alone. The status
     * column is what a reader skims, and a row that says {@code OK} where nothing was
     * checked reads as a check that passed.
     *
     * @param row      the row
     * @param language the language of the report
     * @return the status, with the reason a row that did not run carries
     */
    static String status(ValidationOutcome.Row row, RenderLanguage language) {
        Optional<String> detail = row.detail().map(text -> resolve(text, language));
        String tail = detail.map(text -> ": " + text).orElse("");
        return switch (row.status()) {
            case OK -> ReportWord.STATUS_OK.in(language) + tail;
            case SKIPPED -> ReportWord.STATUS_SKIPPED.in(language) + tail;
            case NOT_APPLICABLE -> ReportWord.STATUS_NOT_APPLICABLE.in(language) + tail;
            case NO_VERDICT -> ReportWord.STATUS_NO_VERDICT.in(language) + tail;
            case FOUND -> counted(row, language) + tail;
            case DECLARED -> detail.orElseGet(() -> ReportWord.STATUS_DECLARED.in(language));
            case STATED -> detail.orElse("");
        };
    }

    /** Returns "n errors, m warnings", leaving out the half that is zero. */
    private static String counted(ValidationOutcome.Row row, RenderLanguage language) {
        StringBuilder found = new StringBuilder();
        if (row.errors() > 0) {
            found.append(row.errors()).append(' ').append(row.errors() == 1
                    ? ReportWord.ERROR.in(language) : ReportWord.ERRORS.in(language));
        }
        if (row.warnings() > 0) {
            if (found.length() > 0) {
                found.append(", ");
            }
            found.append(row.warnings()).append(' ').append(row.warnings() == 1
                    ? ReportWord.WARNING.in(language) : ReportWord.WARNINGS.in(language));
        }
        return found.length() == 0 ? ReportWord.STATUS_OK.in(language) : found.toString();
    }

    /**
     * Returns the findings of one block that a report prints.
     *
     * <p>Where a block carries more than a report prints, what is printed is decided by
     * what a finding weighs and not by where it stands. One block can hold the
     * observations of two engines — the importer's warnings about what it could not carry
     * stand in front of the rules that decided the verdict — and a cut that took the first
     * two hundred of them would hand a reader a report that says {@code INVALID} and names
     * no error. So the heaviest are kept, ties going to the earlier finding, and they are
     * printed in the order the block has them: the order is the engines' and only the
     * choice is the report's.
     *
     * @param block the block
     * @return the findings, in the order the engines report them, cut at
     *         {@link #MAX_FINDINGS} by severity
     */
    static List<ValidationOutcome.Finding> findings(ValidationOutcome.Block block) {
        List<ValidationOutcome.Finding> findings = block.findings();
        if (findings.size() <= MAX_FINDINGS) {
            return findings;
        }
        List<Integer> order = new ArrayList<>();
        for (int index = 0; index < findings.size(); index++) {
            order.add(index);
        }
        order.sort(Comparator
                .comparingInt((Integer index) -> findings.get(index).severity().ordinal())
                .thenComparingInt(index -> index));
        List<Integer> kept = new ArrayList<>(order.subList(0, MAX_FINDINGS));
        Collections.sort(kept);
        List<ValidationOutcome.Finding> printed = new ArrayList<>();
        for (int index : kept) {
            printed.add(findings.get(index));
        }
        return List.copyOf(printed);
    }

    /**
     * Returns what a block says under its findings: how many were left out, and which of
     * them another engine of the same run reported as well.
     *
     * <p>The second sentence is what keeps a two-engine list readable. Over an XML input
     * the official artefacts and the native rules check the same rules of the standard and
     * both report what they find, so one defect can stand twice on one page; naming the
     * identifiers says which of the articles are one defect seen twice, without either
     * report being merged into the other.
     *
     * @param block    the block
     * @param language the language of the report
     * @return the sentences, in report order, empty where a block has nothing to add
     */
    static List<String> notes(ValidationOutcome.Block block, RenderLanguage language) {
        List<String> notes = new ArrayList<>();
        int left = block.findings().size() - MAX_FINDINGS;
        if (left > 0) {
            notes.add(ReportWord.MORE_FINDINGS.in(language,
                    List.of(Integer.toString(left))));
        }
        if (!block.alsoReported().isEmpty()) {
            notes.add(ReportWord.ALSO_REPORTED.in(language,
                    List.of(plain(String.join(", ", block.alsoReported())))));
        }
        return List.copyOf(notes);
    }

    /**
     * Returns what did not reach a rendering of the invoice, one line each.
     *
     * <p>The lines are the exporter's own, because they name a path of the document and a
     * reason of the representation, and the list is cut for the reason every list of a
     * report is cut: one document can leave a thousand values behind, and the thousandth
     * line helps nobody. {@code esj render} over the same document prints all of them.
     *
     * @param notes    the lines, as the exporter wrote them
     * @param language the language of the report
     * @return the lines a report prints, with the remainder named where there is one
     */
    static List<String> exportNotes(List<String> notes, RenderLanguage language) {
        List<String> lines = new ArrayList<>();
        for (String note : notes) {
            if (lines.size() == MAX_EXPORT_NOTES) {
                lines.add(ReportWord.MORE_NOTES.in(language, List.of(
                        Integer.toString(notes.size() - MAX_EXPORT_NOTES))));
                break;
            }
            lines.add(cut(plain(note), language));
        }
        return List.copyOf(lines);
    }

    /**
     * Returns what a payment depends on and was not compared with the pages, and why. A
     * reader who pays has to know: nobody can say that the pages name it.
     *
     * @param pages    the comparison
     * @param language the language of the report
     * @return the names with the reason behind them, the reason alone where nothing was
     *         compared, empty where the file is a match or only something is missing
     */
    static Optional<String> open(PageComparison pages, RenderLanguage language) {
        return open(pages, pages.openPayment(), language);
    }

    private static Optional<String> open(PageComparison pages, List<PageComparison.Value> values,
                                         RenderLanguage language) {
        Map<PageComparison.Reason, Set<String>> names = new LinkedHashMap<>();
        if (compared(pages)) {
            for (PageComparison.Value value : values) {
                value.reason().ifPresent(why -> names
                        .computeIfAbsent(why, none -> new LinkedHashSet<>())
                        .add(name(value.kind()).in(language)));
            }
        }
        if (names.isEmpty()) {
            return pages.state() != PageComparison.State.NOT_COMPARED ? Optional.empty()
                    : pages.reason().map(why -> reason(why).in(language));
        }
        return Optional.of(names.entrySet().stream()
                .map(entry -> String.join(", ", entry.getValue()) + " ("
                        + reason(entry.getKey()).in(language) + ")")
                .collect(Collectors.joining("; ")));
    }

    /**
     * Returns the values of an invoice with what became of each on the pages of its PDF.
     *
     * @param pages    the comparison
     * @param language the language of the report
     * @return the lines, in report order
     */
    static List<PageLine> pages(PageComparison pages, RenderLanguage language) {
        List<PageLine> lines = new ArrayList<>();
        for (PageComparison.Value value : pages.values()) {
            lines.add(new PageLine(name(value.kind()).in(language),
                    shown(value, pages.currency(), language), result(value, pages, language),
                    value.pages().stream().map(String::valueOf)
                            .collect(Collectors.joining(", ")),
                    value.state(), also(value, language), value.minor()));
        }
        return List.copyOf(lines);
    }

    /**
     * Returns every finding of a run: those the verdict weighs, and those of the comparison
     * with the pages, which it does not. A reader is told of both, so a report that has
     * either does not say that nothing was found.
     *
     * @param outcome what the run came to
     * @return the findings, those of the pages last
     */
    static List<ValidationOutcome.Finding> findings(ValidationOutcome outcome) {
        List<ValidationOutcome.Finding> findings = new ArrayList<>(outcome.findings());
        outcome.pages().ifPresent(pages -> findings.addAll(pages.findings()));
        return findings;
    }

    /**
     * Returns the one sentence that stands in place of the list where nothing was compared.
     *
     * @param pages    the comparison
     * @param language the language of the report
     * @return the sentence, empty where at least one value was compared
     */
    static Optional<String> notCompared(PageComparison pages, RenderLanguage language) {
        if (compared(pages) || pages.reason().isEmpty()) {
            return Optional.empty();
        }
        String sentence = ReportWord.PAGES_NOT_COMPARED.in(language,
                List.of(reason(pages.reason().orElseThrow()).in(language)));
        return Optional.of(Character.toUpperCase(sentence.charAt(0))
                + sentence.substring(1) + ".");
    }

    /** Tells whether at least one value was compared. */
    private static boolean compared(PageComparison pages) {
        return pages.values().stream()
                .anyMatch(value -> value.state() != PageComparison.State.NOT_COMPARED);
    }

    /**
     * Returns what {@link #open} names beside an answer. The answer says itself that the PDF
     * has no readable text, and that the account is in a picture or cannot be read; the rest
     * is said here.
     *
     * @param pages    the comparison
     * @param language the language of the report
     * @return the names with the reason behind them, empty where the answer says it all
     */
    static Optional<String> openBesideAnswer(PageComparison pages, RenderLanguage language) {
        if (!compared(pages)) {
            return pages.reason().filter(ReportContent::unreadable).isPresent()
                    ? Optional.empty() : open(pages, language);
        }
        List<PageComparison.Value> left = pages.openPayment().stream().filter(value ->
                value.kind() != PageComparison.Kind.IBAN
                        || value.reason().filter(ReportContent::unreadable).isEmpty()).toList();
        return left.isEmpty() && !pages.openPayment().isEmpty() ? Optional.empty()
                : open(pages, left, language);
    }

    /** Tells whether a value was not compared because nobody can read it from the file. */
    private static boolean unreadable(PageComparison.Reason reason) {
        return switch (reason) {
            case NO_TEXT, UNREADABLE_TEXT, IN_A_PICTURE, FORM_FIELDS -> true;
            default -> false;
        };
    }

    /** Returns the name of a kind of value. */
    static ReportWord name(PageComparison.Kind kind) {
        return switch (kind) {
            case IBAN -> ReportWord.PAGES_IBAN;
            case INVOICE_NUMBER -> ReportWord.PAGES_NUMBER;
            case INVOICE_DATE -> ReportWord.PAGES_DATE;
            case NET_TOTAL -> ReportWord.PAGES_NET;
            case GROSS_TOTAL -> ReportWord.PAGES_GROSS;
            case AMOUNT_DUE -> ReportWord.PAGES_DUE;
            case VAT_TOTAL -> ReportWord.PAGES_VAT_TOTAL;
            case VAT_AMOUNT -> ReportWord.PAGES_VAT;
            case VAT_RATE -> ReportWord.PAGES_RATE;
            case DELIVERY_DATE -> ReportWord.PAGES_DELIVERY;
            case PERIOD_START -> ReportWord.PAGES_PERIOD_START;
            case PERIOD_END -> ReportWord.PAGES_PERIOD_END;
            case DUE_DATE -> ReportWord.PAGES_DUE_DATE;
        };
    }

    private static ReportWord reason(PageComparison.Reason reason) {
        return switch (reason) {
            case NO_TEXT -> ReportWord.PAGES_NO_TEXT;
            case UNREADABLE_TEXT -> ReportWord.PAGES_UNREADABLE;
            case BOUND -> ReportWord.PAGES_BOUND;
            case FAILED -> ReportWord.PAGES_FAILED;
            case NO_VALUES -> ReportWord.PAGES_NO_VALUES;
            case NOT_AN_IBAN -> ReportWord.PAGES_NOT_AN_IBAN;
            case NOT_A_VALUE -> ReportWord.PAGES_NOT_A_VALUE;
            case NO_PERCENT_SIGN -> ReportWord.PAGES_NO_PERCENT;
            case NO_CURRENCY -> ReportWord.PAGES_NO_CURRENCY;
            case NUMBER_BEFORE -> ReportWord.PAGES_NUMBER_BEFORE;
            case UNKNOWN_MONTH -> ReportWord.PAGES_MONTH;
            case IN_A_PICTURE -> ReportWord.PAGES_PICTURE;
            case FORM_FIELDS -> ReportWord.PAGES_FIELDS;
            case INVISIBLE -> ReportWord.PAGES_INVISIBLE;
            case PAYMENT_PERIOD -> ReportWord.PAGES_PAYMENT_PERIOD;
            case CASH_DISCOUNT -> ReportWord.PAGES_CASH_DISCOUNT;
            case NO_PAYMENT_PERIOD -> ReportWord.PAGES_NO_PAYMENT_PERIOD;
            case INVOICE_DAY -> ReportWord.PAGES_INVOICE_DAY;
            case MONTH -> ReportWord.PAGES_BY_MONTH;
            case IN_A_RANGE -> ReportWord.PAGES_IN_A_RANGE;
            case NO_OTHER_DATE -> ReportWord.PAGES_NO_OTHER_DATE;
        };
    }

    /** Returns a value as the invoice layouts write it: a reader compares it with the page. */
    private static String shown(PageComparison.Value value, String currency,
                                RenderLanguage language) {
        String shown = switch (value.kind()) {
            case IBAN -> LetterLayout.grouped(value.value());
            case INVOICE_NUMBER -> value.value();
            case INVOICE_DATE, DELIVERY_DATE, PERIOD_START, PERIOD_END, DUE_DATE ->
                    Formats.date(value.value(), language);
            // A number and its unit stay on one line: a no-break space between them.
            case VAT_RATE -> Formats.percentageAsWritten(value.value(), language)
                    .replace(" %", "\u00a0%");
            case NET_TOTAL, GROSS_TOTAL, AMOUNT_DUE, VAT_TOTAL, VAT_AMOUNT ->
                    Formats.value(SemanticType.AMOUNT, value.value(), language)
                            + (currency.isEmpty() ? "" : "\u00a0" + currency);
        };
        return cut(Characters.oneLine(plain(shown)), language);
    }

    private static String result(PageComparison.Value value, PageComparison pages,
                                 RenderLanguage language) {
        return switch (value.state()) {
            case MATCH -> value.reason().flatMap(how -> switch (how) {
                case MONTH -> Optional.of(ReportWord.PAGES_FOUND_MONTH.in(language));
                case IN_A_RANGE -> Optional.of(ReportWord.PAGES_FOUND_RANGE.in(language));
                case PAYMENT_PERIOD -> days(value, pages).map(days -> ReportWord
                        .PAGES_FOUND_DAYS.in(language, List.of(Long.toString(days))));
                default -> Optional.<String>empty();
            }).orElseGet(() -> ReportWord.PAGES_FOUND.in(language));
            case NOT_COMPARED -> ReportWord.PAGES_NOT_COMPARED.in(language, List.of(
                    value.reason().map(why -> reason(why).in(language)).orElse("–")));
            case MISMATCH -> value.others().isEmpty()
                    ? ReportWord.PAGES_MISSING.in(language) + value.reason()
                            .map(why -> ": " + reason(why).in(language)).orElse("")
                    : (value.others().size() == 1 ? ReportWord.PAGES_OTHER_IBAN
                            : ReportWord.PAGES_OTHER_IBANS).in(language,
                                    List.of(others(value)));
        };
    }

    /**
     * Returns the days from the invoice date to a due date, which is how the page wrote it;
     * empty where the comparison holds no invoice date to count from.
     */
    private static Optional<Long> days(PageComparison.Value due, PageComparison pages) {
        try {
            LocalDate until = LocalDate.parse(due.value());
            return pages.values().stream()
                    .filter(value -> value.kind() == PageComparison.Kind.INVOICE_DATE)
                    .findFirst().map(issued -> ChronoUnit.DAYS.between(
                            LocalDate.parse(issued.value()), until));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    private static String others(PageComparison.Value value) {
        return value.others().stream().map(ReportContent::plain).map(LetterLayout::grouped)
                .collect(Collectors.joining(", "));
    }

    /**
     * Returns the accounts beside the right one, those in its place the result names, and
     * what the pages name in the place of a value that is not on them.
     */
    private static String also(PageComparison.Value value, RenderLanguage language) {
        String accounts = value.others().isEmpty()
                || value.state() == PageComparison.State.MISMATCH ? ""
                : ReportWord.PAGES_ALSO.in(language, List.of(others(value)));
        if (value.onPage().isEmpty() || value.state() == PageComparison.State.MATCH) {
            return accounts;
        }
        String named = ReportWord.PAGES_ON_PAGE.in(language, List.of(value.onPage().stream()
                .map(one -> onPage(value.kind(), one, language))
                .collect(Collectors.joining(", "))));
        return accounts.isEmpty() ? named : accounts + "; " + named;
    }

    /** Returns what a page names in place of a value, as the layouts write such a value. */
    private static String onPage(PageComparison.Kind kind, String named,
                                 RenderLanguage language) {
        String shown = switch (kind) {
            case INVOICE_DATE, DELIVERY_DATE, PERIOD_START, PERIOD_END, DUE_DATE -> {
                try {
                    LocalDate.parse(named);
                    yield Formats.date(named, language);
                } catch (DateTimeException e) {
                    yield named;
                }
            }
            default -> named;
        };
        return cut(Characters.oneLine(plain(shown)), language);
    }

    /**
     * Returns the head of a finding: what it is, how much it weighs, and who said it.
     *
     * <p>Where a core invoice usage specification asked for another level than the finding
     * carried, both are on the line. The first decides the verdict and the second is the
     * level the finding had before — the one the artefact wrote, or, for a rule of the
     * native pack, the one the standard gives it — and a reader who sees only one of them
     * cannot see that the two publishers of the rule disagree. The line names the profile
     * that levelled it wherever the other level is the standard's, exactly as the printed
     * lines of the run do. A finding of a structural layer has another level where the XML
     * it came from was accepted by its profile: the one it has in an ESJ document.
     *
     * @param finding  the finding
     * @param language the language of the report
     * @return {@code "BR-CO-10 [error] — native, pack en16931/1.3.17"}
     */
    static String head(ValidationOutcome.Finding finding, RenderLanguage language) {
        StringBuilder head = new StringBuilder(plain(finding.code()))
                .append(" [").append(finding.severity().token());
        finding.flag().ifPresent(flag -> head.append(", ").append(finding.levelledBy()
                .map(profile -> ReportWord.LEVELLED.in(language,
                        List.of(plain(flag), plain(profile))))
                .orElseGet(() -> otherLevel(finding).in(language, List.of(plain(flag))))));
        head.append("] — ").append(plain(finding.category())).append(", ")
                .append(plain(finding.engine()));
        finding.pack().ifPresent(pack -> head.append(", pack ").append(plain(pack)));
        return head.toString();
    }

    /**
     * Returns how the line names the level a finding had before it was given the one that
     * decides, where no profile levelled it: the level in an ESJ document for a structural
     * finding, the level of the standard for a native one, and the flag of the artefact
     * otherwise. The last two differ where the invoice names an extension this build has no
     * rules for: the finding is then a warning and its line says what it would have been.
     */
    private static ReportWord otherLevel(ValidationOutcome.Finding finding) {
        return switch (finding.engine()) {
            case ValidationOutcome.STRUCTURAL -> ReportWord.IN_AN_ESJ_DOCUMENT;
            case ValidationOutcome.NATIVE -> ReportWord.BY_THE_STANDARD;
            default -> ReportWord.FLAGGED;
        };
    }

    /**
     * Returns where a finding is, in the terms of the engine that produced it.
     *
     * @param finding  the finding
     * @param language the language of the report
     * @return the places, joined, or an empty string where the engine named none
     */
    static String where(ValidationOutcome.Finding finding, RenderLanguage language) {
        return cut(plain(String.join("  ·  ", finding.locations())), language);
    }

    /**
     * Returns the sentence a finding carries, as the engine wrote it.
     *
     * @param finding  the finding
     * @param language the language of the report
     * @return the message
     */
    static String message(ValidationOutcome.Finding finding, RenderLanguage language) {
        return cut(plain(finding.message()), language)
                + finding.note().map(note -> " — " + plain(note)).orElse("");
    }

    /**
     * Returns a text of the run, cut where it is longer than a report prints.
     *
     * @param text     the text
     * @param language the language of the report
     * @return the text, with what was left out counted where anything was
     */
    static String cut(String text, RenderLanguage language) {
        return text.length() <= MAX_TEXT_CHARACTERS ? text
                : text.substring(0, MAX_TEXT_CHARACTERS) + " "
                        + ReportWord.CUT.in(language, List.of(
                                Integer.toString(text.length() - MAX_TEXT_CHARACTERS)));
    }

    /**
     * Returns the name of the input without the folders it lay in: what the foot of a page
     * and the title of a page name. A report is passed on, and the folders of the computer it
     * was made on are nobody's business; the identity block names the input whole.
     *
     * @param input the input as the caller named it, a path or a word such as {@code -}
     * @return the part after the last slash or backslash, or the input where that is empty
     */
    static String fileName(String input) {
        int at = Math.max(input.lastIndexOf('/'), input.lastIndexOf('\\'));
        String name = input.substring(at + 1);
        return name.isEmpty() ? input : name;
    }

    /**
     * Returns one text of a report in the language it is written in.
     *
     * @param text     the text
     * @param language the language of the report
     * @return this project's sentence in that language, or the words of the run, either of
     *         them cut at {@link #MAX_TEXT_CHARACTERS}
     */
    static String resolve(Text text, RenderLanguage language) {
        if (text instanceof Text.Phrased phrased) {
            return ReportWord.of(phrased.phrase()).in(language, phrased.arguments().stream()
                    .map(argument -> cut(plain(argument), language)).toList());
        }
        return cut(plain(((Text.Words) text).words()), language);
    }

    /**
     * Returns a text of the run in the form a report may carry it.
     *
     * @param text the text
     * @return the text without the characters that direct the reading order or address a
     *         terminal
     */
    static String plain(String text) {
        return Characters.plain(text);
    }

    private static void add(List<Line> lines, ReportWord label, RenderLanguage language,
                            Optional<String> value) {
        value.ifPresent(text ->
                lines.add(new Line(label.in(language), cut(plain(text), language))));
    }

    private static void say(List<Line> lines, ReportWord label, RenderLanguage language,
                            Optional<Text> value) {
        value.ifPresent(text ->
                lines.add(new Line(label.in(language), resolve(text, language))));
    }

    /**
     * One labelled line of the identity.
     *
     * @param label what it is called, empty where it continues the line above it
     * @param value what it says
     */
    record Line(String label, String value) {
    }

    /**
     * One value of the comparison with the pages.
     *
     * @param label  what the value is
     * @param value  the value, as the layouts of an invoice write it
     * @param result what became of it
     * @param pages  the pages it is on, separated by commas, empty for none
     * @param state  whether it is on a page, for the form that marks a mismatch
     * @param also   what else a reader is told about it, empty for nothing
     * @param minor  whether a value that is not on the pages weighs only as a remark
     */
    record PageLine(String label, String value, String result, String pages,
                    PageComparison.State state, String also, boolean minor) {

        /** Tells whether the line has to catch the eye. */
        boolean mismatch() {
            return state == PageComparison.State.MISMATCH;
        }

        /** Returns the pages with their name, for a line that has no column for them. */
        String onPages(RenderLanguage language) {
            return pages.isEmpty() ? "" : (pages.indexOf(',') < 0 ? ReportWord.PAGES_ON
                    : ReportWord.PAGES_ON_SEVERAL).in(language, List.of(pages));
        }
    }
}

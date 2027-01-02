package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.check.Answer;
import de.bsnsoft.esj.check.AnswerKind;
import de.bsnsoft.esj.check.AnswerLanguage;
import de.bsnsoft.esj.check.AnswerPoint;
import de.bsnsoft.esj.check.AnswerText;
import de.bsnsoft.esj.check.AnswerValue;
import de.bsnsoft.esj.check.InvoiceCheckException;
import de.bsnsoft.esj.check.NoInvoiceReason;
import de.bsnsoft.esj.check.RuleState;
import de.bsnsoft.esj.pdf.ContainerFinding;
import de.bsnsoft.esj.pdf.FacturXProfile;
import de.bsnsoft.esj.pdf.PageCheck;
import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.pdf.PageFinding;
import de.bsnsoft.esj.pdf.PageReading;
import de.bsnsoft.esj.rules.RuleFinding;
import de.bsnsoft.esj.sign.SignatureResult;
import de.bsnsoft.esj.syntax.Engine;
import de.bsnsoft.esj.syntax.FindingCategory;
import de.bsnsoft.esj.syntax.SyntaxFinding;
import de.bsnsoft.esj.syntax.SyntaxReport;
import de.bsnsoft.esj.validate.Finding;
import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.validate.ValidationStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.IllformedLocaleException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BiFunction;

/**
 * Words the answer of a check: collects the facts of a report, words one point per cause,
 * lets {@link AnswerRules} choose among them, and words the details.
 *
 * <p>The command line and the library reach the answer through this class, so that both give
 * the same words for the same run.
 */
public final class Answers {

    /** The categories of the rules of the core model and of its syntax binding. */
    private static final Set<FindingCategory> CORE = Set.of(FindingCategory.EN_BR,
            FindingCategory.EN_CL, FindingCategory.EN_DEC, FindingCategory.UBL_BINDING,
            FindingCategory.CII_BINDING);

    /** The findings of a container that make its invoice unsafe or ambiguous to read. */
    private static final Set<String> CONTAINER_POINTS = Set.of("PDF-EMBEDDED-DUPLICATE-NAME",
            "PDF-EMBEDDED-TRUNCATED", "PDF-EMBEDDED-NOT-IN-TREE", "PDF-EMBEDDED-SEVERAL");

    private Answers() {
    }

    /**
     * Returns the answer of a run that reached a report.
     *
     * @param report    what every engine found
     * @param document  the document that was read, where one was
     * @param signature what the check of the signature found, where it was asked for
     * @return the answer
     */
    public static Answer of(Validation.Report report, Optional<SemanticDocument> document,
                            Optional<SignatureResult> signature) {
        Words words = new Words(report, document);
        AnswerRules.Facts facts = words.facts(signature);
        AnswerRules.Derived derived = AnswerRules.derive(facts);
        // Where the pages differ from the data only in what weighs nothing, the sentence on
        // what was checked says so.
        boolean small = !derived.remarks().isEmpty() && derived.points().stream()
                .noneMatch(point -> point.topic() == AnswerPoint.Topic.PAGE_ACCOUNT
                        || point.topic() == AnswerPoint.Topic.PAGE_VALUE);
        return words.answer(derived, checked(report, signature, small));
    }

    /**
     * Returns the answer of a check that a bound or the time limit stopped before any engine
     * reported.
     *
     * @return the answer
     */
    public static Answer limited() {
        return new Answer(AnswerKind.PARTIAL, Optional.empty(), List.of(),
                List.of(Sentences.text(AnswerRules.Gap.LIMIT.key())),
                Sentences.text("checked.nothing"));
    }

    /**
     * Returns the answer to an input the check refused to judge.
     *
     * @param refused the refusal
     * @return the answer
     */
    public static Answer refused(CheckException refused) {
        if (refused.kind() == CheckException.Kind.LIMIT) {
            return limited();
        }
        if (refused.kind() == CheckException.Kind.UNSUPPORTED) {
            // ZUGFeRD 1.0 is the one format that is recognized and not read; an edition or a
            // syntax this build cannot check is said to be what it is.
            return refused(refused.refusal().filter(found -> found
                    == CheckException.Refusal.ZUGFERD_1).isPresent()
                    ? InvoiceCheckException.Reason.UNSUPPORTED
                    : InvoiceCheckException.Reason.NOT_CHECKABLE, refused.getMessage());
        }
        InvoiceCheckException.Reason reason = switch (refused.refusal()
                .orElse(CheckException.Refusal.UNREADABLE)) {
            case NO_INVOICE_IN_PDF -> InvoiceCheckException.Reason.NO_INVOICE_IN_PDF;
            case SEVERAL_INVOICES -> InvoiceCheckException.Reason.SEVERAL_INVOICES;
            case UNKNOWN_KIND -> InvoiceCheckException.Reason.UNKNOWN_KIND;
            case NOT_WELL_FORMED -> InvoiceCheckException.Reason.NOT_WELL_FORMED;
            case PASSWORD -> InvoiceCheckException.Reason.PASSWORD;
            case UNREADABLE -> InvoiceCheckException.Reason.UNREADABLE;
            case EMPTY -> InvoiceCheckException.Reason.EMPTY;
            case ZUGFERD_1 -> InvoiceCheckException.Reason.UNSUPPORTED;
            case OTHER_FORMAT -> InvoiceCheckException.Reason.OTHER_FORMAT;
            case OTHER_XML -> InvoiceCheckException.Reason.OTHER_XML;
        };
        return refused(reason, refused.format(), refused.getMessage());
    }

    /**
     * Returns the answer to an input the check refused to judge, by the reason of the
     * refusal.
     *
     * @param reason  why there was nothing to judge
     * @param message what was found, in English; the words of a point where there is one
     * @return the answer
     */
    public static Answer refused(InvoiceCheckException.Reason reason, String message) {
        return refused(reason, Optional.empty(), message);
    }

    /**
     * Returns the answer to an input the check refused to judge, by the reason of the
     * refusal and the format the input was found to be.
     *
     * @param reason  why there was nothing to judge
     * @param format  the name of the format, for an invoice of a format that is not read
     * @param message what was found, in English; the words of a point where there is one
     * @return the answer
     */
    public static Answer refused(InvoiceCheckException.Reason reason, Optional<String> format,
                                 String message) {
        AnswerText nothing = Sentences.text("checked.nothing");
        return switch (reason) {
            case NO_INVOICE_IN_PDF ->
                    noInvoice(NoInvoiceReason.NO_INVOICE_IN_PDF, Optional.empty());
            case UNKNOWN_KIND -> noInvoice(NoInvoiceReason.OTHER_KIND, Optional.empty());
            case UNREADABLE -> noInvoice(NoInvoiceReason.UNREADABLE, Optional.empty());
            case EMPTY -> noInvoice(NoInvoiceReason.EMPTY, Optional.empty());
            case OTHER_XML -> noInvoice(NoInvoiceReason.OTHER_XML, Optional.empty());
            case OTHER_FORMAT -> noInvoice(NoInvoiceReason.OTHER_FORMAT,
                    format.map(AnswerValues::safe));
            case PASSWORD -> noInvoice(NoInvoiceReason.PASSWORD, Optional.empty());
            case UNSUPPORTED -> noInvoice(NoInvoiceReason.ZUGFERD_1, Optional.empty());
            case NOT_CHECKABLE -> new Answer(AnswerKind.PARTIAL, Optional.empty(), List.of(),
                    List.of(Sentences.text("detail.not-checkable")), nothing);
            case NOT_WELL_FORMED -> new Answer(AnswerKind.CORRECTION, Optional.empty(),
                    List.of(point(AnswerPoint.Topic.NOT_WELL_FORMED, "not-well-formed",
                            Optional.empty(), Optional.ofNullable(message), Optional.empty())),
                    List.of(), nothing);
            case SEVERAL_INVOICES -> new Answer(AnswerKind.REVIEW, Optional.empty(),
                    List.of(point(AnswerPoint.Topic.SEVERAL_INVOICES, "several",
                            Optional.empty(), Optional.empty(), Optional.empty())
                            .withoutRequest()),
                    List.of(Sentences.text("detail.several-invoices")), nothing);
        };
    }

    /**
     * Words the point of one broken rule over a document, as an answer words it.
     *
     * @param code     the identifier of the rule
     * @param paths    the paths the finding names
     * @param message  the words of the rule
     * @param document the document
     * @param profile  the name of the profile, where the rule is one of it
     * @return the point, with the text for the supplier
     */
    public static AnswerPoint rule(String code, List<String> paths, String message,
                                   Optional<SemanticDocument> document,
                                   Optional<String> profile) {
        Rule rule = new Rule(code, profile.isPresent(), new AnswerValues(document), profile);
        rule.published(message);
        rule.native_(paths, message);
        return rule.point(profile.isPresent(), false);
    }

    private static Answer noInvoice(NoInvoiceReason reason, Optional<String> profile) {
        String key = "detail.no-invoice." + reason.token();
        AnswerText detail = Sentences.fillOrPlain(key, (name, language) ->
                "profile".equals(name) || "format".equals(name) ? profile : Optional.empty())
                .orElseThrow();
        return new Answer(AnswerKind.NO_INVOICE, Optional.of(reason), List.of(),
                List.of(detail), Sentences.text("checked.nothing"));
    }

    /** A point of a fixed sentence, with the words of the rule behind it. */
    private static AnswerPoint point(AnswerPoint.Topic topic, String key, Optional<String> rule,
                                     Optional<String> ruleText, Optional<String> number) {
        AnswerText text = Sentences.text(key + ".text");
        AnswerText title = Sentences.text(key + ".title");
        return new AnswerPoint(topic, rule, List.of(), title, text,
                Optional.of(request(title, text, number)), List.of(),
                ruleText.map(Answers::ruleText));
    }

    /**
     * The text for the supplier: a polite, complete message that carries the title of the
     * point, and its text where the text says more than the title.
     */
    static AnswerText request(AnswerText title, AnswerText text, Optional<String> number) {
        BiFunction<String, AnswerLanguage, Optional<String>> values = (name, language) ->
                switch (name) {
                    case "number" -> number;
                    case "title" -> Optional.of(title.in(language));
                    case "text" -> Optional.of(text.in(language));
                    default -> Optional.empty();
                };
        AnswerText full = Sentences.fillOrPlain("request", values).orElseThrow();
        AnswerText short_ = Sentences.fillOrPlain("request.short", values).orElseThrow();
        return new AnswerText(repeats(title, text, AnswerLanguage.DE) ? short_.de() : full.de(),
                repeats(title, text, AnswerLanguage.EN) ? short_.en() : full.en());
    }

    /**
     * Tells whether a text says no more than its title: the title with a full stop, which
     * every surface shows once.
     *
     * @param title    the title
     * @param text     the text
     * @param language the language
     * @return whether the text repeats the title
     */
    public static boolean repeats(AnswerText title, AnswerText text, AnswerLanguage language) {
        return text.in(language).equals(title.in(language) + ".");
    }

    /**
     * Words the points of some rules, one point per cause: two rules whose sentence is the
     * same in both languages, filled with the same values, are one cause — BR-CO-17 and
     * BR-S-09 about one wrong tax amount — and become one point. The first rule names the
     * point, every rule stands in its list, and the text for the supplier is the one of a
     * rule that has its own. The general sentences say nothing of the cause, so two rules
     * that share one of them stay two points.
     */
    static List<AnswerPoint> joined(Collection<Rule> rules, boolean profileRule,
                                    boolean alone) {
        List<AnswerPoint> points = new ArrayList<>();
        List<Boolean> joinable = new ArrayList<>();
        for (Rule rule : rules) {
            AnswerPoint point = rule.point(profileRule, alone);
            boolean general = List.of("rule.general", "profile.general", "layer")
                    .contains(rule.key());
            int same = -1;
            for (int i = 0; i < points.size() && !general; i++) {
                AnswerPoint earlier = points.get(i);
                if (joinable.get(i) && earlier.title().equals(point.title())
                        && earlier.text().equals(point.text())
                        && earlier.values().equals(point.values())) {
                    same = i;
                    break;
                }
            }
            if (same < 0) {
                points.add(point);
                joinable.add(!general);
            } else {
                points.set(same, join(points.get(same), point));
            }
        }
        return points;
    }

    private static AnswerPoint join(AnswerPoint first, AnswerPoint second) {
        List<String> rules = new ArrayList<>(first.rules());
        second.rules().stream().filter(rule -> !rules.contains(rule)).forEach(rules::add);
        List<String> paths = new ArrayList<>(first.paths());
        second.paths().stream().filter(path -> !paths.contains(path)).forEach(paths::add);
        Optional<AnswerText> request = ownRequest(first).isEmpty()
                && ownRequest(second).isPresent() ? second.request() : first.request();
        return new AnswerPoint(first.topic(), first.rule(), rules, paths, first.title(),
                first.text(), request, first.values(), first.ruleText());
    }

    /** The rule of a point, where the sentences give it a text for the supplier of its own. */
    private static Optional<String> ownRequest(AnswerPoint point) {
        return point.rule().filter(rule -> Sentences.has("rule." + rule + ".request"));
    }

    /** An account in blocks of four, in capitals, as a page prints one. */
    static String blocks(String iban) {
        String compact = iban.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < compact.length(); i += 4) {
            if (i > 0) {
                out.append(' ');
            }
            out.append(compact, i, Math.min(compact.length(), i + 4));
        }
        return out.toString();
    }

    /**
     * The name of a country in the language of the text, from the locale data of the Java
     * runtime, or the two letters where it has none. The sentence names it bare, behind the
     * word for country, so that no name needs an article.
     */
    static String countryName(String code, AnswerLanguage language) {
        try {
            Locale region = new Locale.Builder().setRegion(code).build();
            String name = region.getDisplayCountry(language == AnswerLanguage.DE
                    ? Locale.GERMAN : Locale.ENGLISH);
            return name.isBlank() || name.equalsIgnoreCase(code) ? code
                    : AnswerValues.safe(name);
        } catch (IllformedLocaleException e) {
            return AnswerValues.safe(code);
        }
    }

    /** The words of a rule as its rule set gives them, on one line and cut where long. */
    private static String ruleText(String message) {
        String line = ValueText.oneLine(message.strip());
        return line.length() <= 600 ? line : line.substring(0, 599) + "…";
    }

    /** What was checked, as a list. */
    private static AnswerText checked(Validation.Report report,
                                      Optional<SignatureResult> signature, boolean small) {
        if (report.limit().isPresent()) {
            return Sentences.text("checked.nothing");
        }
        Coverage coverage = report.coverage();
        List<String> keys = new ArrayList<>();
        boolean schema = coverage.rows().stream().anyMatch(row -> row.cause().isEmpty()
                && (row.component().equals(Coverage.SYNTAX_BINDING)
                        || row.component().equals(Coverage.WRITTEN_SYNTAX)))
                || report.l1().checked();
        if (schema) {
            keys.add("checked.schema");
        }
        VerdictFacts.Facts facts = VerdictFacts.of(report);
        if (facts.core() == VerdictFacts.State.MET || facts.core() == VerdictFacts.State.VIOLATED) {
            keys.add("checked.core");
        }
        if (facts.profile() == VerdictFacts.State.MET
                || facts.profile() == VerdictFacts.State.VIOLATED) {
            keys.add("checked.profile");
        }
        report.pageChecks().filter(Answers::compared).ifPresent(pages ->
                keys.add(!openAccounts(pages).isEmpty() ? "checked.pages.no-account"
                        : small ? "checked.pages.small" : "checked.pages"));
        if (signature.isPresent()) {
            keys.add("checked.signature");
        }
        if (report.container().isPresent()) {
            keys.add("checked.container");
        }
        if (keys.isEmpty()) {
            return Sentences.text("checked.nothing");
        }
        // Only a name a pack knows: this sentence goes into the badge, and nothing the invoice
        // says may.
        Optional<String> profile = report.named().name().filter(name -> !name.isBlank())
                .map(AnswerValues::safe);
        BiFunction<String, AnswerLanguage, Optional<String>> values =
                (name, language) -> "profile".equals(name) ? profile : Optional.empty();
        List<AnswerText> items = new ArrayList<>();
        for (String key : keys) {
            items.add(Sentences.fillOrPlain(key, values).orElseThrow());
        }
        AnswerText list = new AnswerText(join(items, AnswerLanguage.DE),
                join(items, AnswerLanguage.EN));
        return Sentences.fill("checked", (name, language) -> "list".equals(name)
                ? Optional.of(list.in(language)) : Optional.empty()).orElseThrow();
    }

    /**
     * Tells whether the values of the data were compared with the PDF: at least one was, and
     * the invoice number, the total with VAT and the amount due did not stay open. What is
     * open about an account is said of its own.
     */
    private static boolean compared(PageCheckReport pages) {
        return anyCompared(pages) && pages.values(PageCheck.Status.NOT_COMPARED).stream()
                .map(PageCheck::kind).noneMatch(kind -> kind == PageCheck.Kind.INVOICE_NUMBER
                        || kind == PageCheck.Kind.GROSS_TOTAL
                        || kind == PageCheck.Kind.AMOUNT_DUE);
    }

    /** Tells whether any value was compared with the PDF. */
    private static boolean anyCompared(PageCheckReport pages) {
        return pages.values().stream().anyMatch(value ->
                value.status() != PageCheck.Status.NOT_COMPARED);
    }

    /** The accounts of the data that were not compared with the PDF. */
    private static List<PageCheck> openAccounts(PageCheckReport pages) {
        return pages.values(PageCheck.Status.NOT_COMPARED).stream()
                .filter(value -> value.kind() == PageCheck.Kind.IBAN).toList();
    }

    /**
     * The detail about what the PDF did not let compare: nothing at all, as in a scan or a page
     * of drawn outlines, or only the account, which is in a picture or in unreadable text. A
     * clear answer must not read as if the PDF had been found to match.
     */
    private static Optional<String> notCompared(PageCheckReport pages) {
        if (!anyCompared(pages)) {
            return pages.reason().filter(reason -> switch (reason) {
                case NO_TEXT, UNREADABLE_TEXT, IN_A_PICTURE, FORM_FIELDS -> true;
                default -> false;
            }).map(reason -> "detail.no-page-text");
        }
        return openAccounts(pages).stream().map(PageCheck::reason).flatMap(Optional::stream)
                .map(reason -> switch (reason) {
                    case IN_A_PICTURE -> "detail.account-picture";
                    case NO_TEXT, UNREADABLE_TEXT, FORM_FIELDS ->
                            "detail.account-unreadable";
                    default -> "";
                }).filter(key -> !key.isEmpty()).findFirst();
    }

    /** The items of a list of what was checked, separated by commas. */
    private static String join(List<AnswerText> items, AnswerLanguage language) {
        return String.join(", ", items.stream().map(item -> item.in(language)).toList());
    }

    /** The name of the profile the invoice names, for a person. */
    private static Optional<String> profileName(Validation.Report report) {
        return report.named().name().or(() -> report.named().id())
                .filter(name -> !name.isBlank()).map(AnswerValues::safe);
    }

    /** Words the points of one report. */
    private static final class Words {

        private final Validation.Report report;
        private final AnswerValues values;
        private final Optional<String> number;
        private final Optional<String> profile;
        private Optional<String> domain = Optional.empty();

        Words(Validation.Report report, Optional<SemanticDocument> document) {
            this.report = report;
            this.values = new AnswerValues(report.limit().isPresent() ? Optional.empty()
                    : document);
            this.number = values.number();
            this.profile = profileName(report);
        }

        AnswerRules.Facts facts(Optional<SignatureResult> signature) {
            if (booking().isPresent()) {
                return withNoInvoice();
            }
            if (report.limit().isPresent()) {
                return new AnswerRules.Facts(Optional.empty(), List.of(), Optional.empty(),
                        Optional.empty(), Optional.empty(), List.of(), List.of(), List.of(),
                        Optional.empty(), List.of(), List.of(), List.of(), List.of(),
                        Optional.empty(), List.of(), List.of(AnswerRules.Gap.LIMIT),
                        Optional.empty(), List.of());
            }
            VerdictFacts.Facts states = VerdictFacts.of(report);
            List<AnswerPoint> unreadable = unreadable();
            Map<String, Rule> core = new LinkedHashMap<>();
            Map<String, Rule> profileRules = new LinkedHashMap<>();
            Map<String, String> replaced = new LinkedHashMap<>();
            rules(core, profileRules, replaced);
            List<AnswerPoint> corePoints = withPartners(joined(core.values(), false, false),
                    replaced);
            List<AnswerPoint> profilePoints = joined(profileRules.values(), true, false);
            List<AnswerPoint> profileAlone = joined(profileRules.values(), true, true);
            Optional<AnswerPoint> extension = report.coreFindingsOpen() && !report.editionOpen()
                    ? Optional.of(extension(report.openFindings())) : Optional.empty();
            List<AnswerPoint> alerts = new ArrayList<>();
            List<AnswerPoint> accounts = new ArrayList<>();
            List<AnswerPoint> pageValues = new ArrayList<>();
            List<AnswerPoint> remarks = new ArrayList<>();
            report.pageChecks().ifPresent(pages -> pages(pages, alerts, accounts, pageValues,
                    remarks));
            List<String> notes = new ArrayList<>();
            report.pageChecks().flatMap(Answers::notCompared).ifPresent(notes::add);
            Optional<AnswerPoint> signed = signature.flatMap(found -> signature(found, notes));
            List<AnswerPoint> container = new ArrayList<>();
            container(container, notes);
            List<AnswerRules.Gap> gaps = gaps();
            if (gaps.isEmpty() && report.coverage().gaps().stream().anyMatch(row ->
                    row.cause().orElseThrow() == Coverage.Cause.NO_RULES_FOR_PROFILE)) {
                notes.add(0, "detail.profile-unchecked");
            }
            return new AnswerRules.Facts(Optional.empty(), unreadable,
                    Optional.of(state(states.core())), Optional.of(state(states.profile())),
                    extension, corePoints, profilePoints, profileAlone, Optional.empty(),
                    alerts, accounts, pageValues, remarks, signed, container, gaps,
                    Optional.of("detail.relaxed"), notes);
        }

        /**
         * Returns the profile that carries booking data rather than an invoice — MINIMUM or
         * BASIC WL — where the container or BT-24 names one. A bare XML names it only in
         * BT-24; the verdict does not read it there, the answer does.
         */
        private Optional<FacturXProfile> booking() {
            Optional<FacturXProfile> named = report.profile().or(() -> values
                    .raw("/BG-2/BT-24").flatMap(FacturXProfile::ofSpecificationIdentifier));
            return named.filter(found -> !found.isEn16931Invoice());
        }

        private AnswerRules.Facts withNoInvoice() {
            AnswerRules.Facts none = AnswerRules.Facts.none();
            return new AnswerRules.Facts(Optional.of(NoInvoiceReason.BOOKING_DATA),
                    none.unreadable(), none.core(), none.profile(), none.extension(),
                    none.coreRules(), none.profileRules(), none.profileAlone(), none.several(),
                    none.alerts(), none.accounts(), none.pageValues(), none.remarks(),
                    none.signature(), none.container(),
                    none.gaps(), none.relaxed(), none.notes());
        }

        Answer answer(AnswerRules.Derived derived, AnswerText checked) {
            Optional<String> level = booking().map(FacturXProfile::conformanceLevel);
            BiFunction<String, AnswerLanguage, Optional<String>> fill = (name, language) ->
                    switch (name) {
                        case "profile" -> derived.kind() == AnswerKind.NO_INVOICE
                                ? level : profile;
                        case "domain" -> domain;
                        default -> Optional.empty();
                    };
            List<AnswerText> details = new ArrayList<>();
            List<String> keys = new ArrayList<>(derived.details());
            // Only the description inside the PDF is wrong: the verdict is invalid and the
            // answer is clear. One sentence says why, so that the two words are never left
            // to contradict each other.
            if (derived.kind() == AnswerKind.CLEAR
                    && report.status() == ValidationStatus.INVALID) {
                int at = keys.indexOf("detail.metadata");
                if (at >= 0) {
                    keys.set(at, "detail.description-only");
                } else {
                    keys.add("detail.description-only");
                }
            }
            for (String key : keys) {
                Sentences.fillOrPlain(key, fill).ifPresent(text -> {
                    if (!details.contains(text)) {
                        details.add(text);
                    }
                });
            }
            Optional<NoInvoiceReason> reason = derived.kind() == AnswerKind.NO_INVOICE
                    ? Optional.of(NoInvoiceReason.BOOKING_DATA) : Optional.empty();
            return new Answer(derived.kind(), reason, derived.points(), derived.remarks(), details,
                    derived.kind() == AnswerKind.NO_INVOICE ? Sentences.text("checked.nothing")
                            : checked);
        }

        private static RuleState state(VerdictFacts.State state) {
            return switch (state) {
                case MET -> RuleState.MET;
                case VIOLATED -> RuleState.VIOLATED;
                case NOT_DECIDED -> RuleState.NOT_DECIDED;
                case NONE -> RuleState.NONE;
            };
        }

        /** The points of bytes that are no XML in their encoding, and of a refusing schema. */
        private List<AnswerPoint> unreadable() {
            List<AnswerPoint> points = new ArrayList<>();
            if (!report.syntaxFindings().isEmpty()) {
                points.add(point(AnswerPoint.Topic.NOT_WELL_FORMED, "encoding",
                        Optional.of(report.syntaxFindings().get(0).code()),
                        Optional.of(report.syntaxFindings().get(0).message()), number));
            }
            Optional<SyntaxFinding> schema = reports().stream()
                    .flatMap(found -> found.findings().stream()
                            .filter(finding -> found.knownDefect(finding).isEmpty()))
                    .filter(finding -> finding.flag() == Severity.ERROR
                            && (finding.engine() == Engine.XSD
                                    || finding.engine() == Engine.PARSER))
                    .findFirst();
            schema.ifPresent(finding -> points.add(point(AnswerPoint.Topic.SCHEMA, "schema",
                    Optional.empty(), Optional.of(finding.message()), number)));
            // The errors of the layers of the format: an ESJ document that is no document,
            // or whose values have the wrong form or count. The rules could not decide over
            // them, and the supplier has to send the data anew all the same.
            if (!report.l1().errors().isEmpty() && report.errors().size() > 0) {
                Finding first = report.l1().errors().get(0);
                points.add(point(AnswerPoint.Topic.NOT_WELL_FORMED, "not-well-formed",
                        Optional.of(first.code().code()), Optional.of(first.message()),
                        number));
            }
            Map<String, Rule> layers = new LinkedHashMap<>();
            for (Finding finding : report.errors()) {
                if (report.l1().errors().contains(finding)) {
                    continue;
                }
                String code = finding.code().code();
                Rule rule = layers.computeIfAbsent(code, any -> new Rule(code, false, values,
                        profile).layer());
                rule.native_(List.of(finding.path().toString()), finding.message());
                rule.subject(finding.subject());
            }
            layers.values().forEach(rule -> points.add(rule.point(false, false)));
            return points;
        }

        private List<SyntaxReport> reports() {
            List<SyntaxReport> reports = new ArrayList<>();
            report.syntaxCheck().report().ifPresent(reports::add);
            report.written().check().flatMap(SyntaxCheck::report).ifPresent(reports::add);
            return reports;
        }

        /**
         * Collects the broken rules, one per rule number: the native finding brings the paths,
         * the published one the words of the rule.
         *
         * <p>Where the rules of the profile the invoice names ran, a rule of EN 16931 is a
         * point only at the level of that profile: a profile may allow what the core model
         * forbids, as EXTENDED allows a negative price. A core rule the profile levels down
         * is still a point where the profile checks a rule of its own in its place and that
         * one is broken too; the two are one point, worded as the core rule, which has the
         * amounts. {@code replaced} receives those pairs, core rule to rule of the profile,
         * and the rule of the profile leaves {@code ofProfile}.
         */
        private void rules(Map<String, Rule> core, Map<String, Rule> ofProfile,
                           Map<String, String> replaced) {
            VerdictFacts.State state = VerdictFacts.of(report).profile();
            boolean levelled = state == VerdictFacts.State.MET
                    || state == VerdictFacts.State.VIOLATED;
            List<SyntaxFinding> published = new ArrayList<>();
            for (SyntaxReport syntax : reports()) {
                for (SyntaxFinding finding : syntax.findings()) {
                    if (syntax.knownDefect(finding).isPresent()
                            || finding.engine() == Engine.XSD
                            || finding.engine() == Engine.PARSER) {
                        continue;
                    }
                    if (CORE.contains(finding.category())) {
                        published.add(finding);
                    } else if (finding.severity() == Severity.ERROR) {
                        ofProfile.computeIfAbsent(finding.code(),
                            code -> new Rule(code, true, values, profile))
                                .published(finding.message());
                    }
                }
            }
            Map<String, String> partners = new LinkedHashMap<>();
            if (levelled) {
                for (String code : ofProfile.keySet()) {
                    ProfileRules.partner(code).ifPresent(partner ->
                            partners.putIfAbsent(partner, code));
                }
            }
            for (RuleCheck.Levelled found : report.ruleCheck().findings()) {
                RuleFinding finding = found.finding();
                if (found.standard() == Severity.ERROR && (!levelled
                        || found.severity() == Severity.ERROR
                        || partners.containsKey(finding.code()))) {
                    core.computeIfAbsent(finding.code(),
                            code -> new Rule(code, false, values, profile))
                            .native_(finding.paths(), finding.message());
                }
            }
            for (SyntaxFinding finding : published) {
                if (finding.flag() == Severity.ERROR && (!levelled
                        || finding.severity() == Severity.ERROR
                        || partners.containsKey(finding.code()))) {
                    core.computeIfAbsent(finding.code(),
                            code -> new Rule(code, false, values, profile))
                            .published(finding.message());
                }
            }
            partners.forEach((coreRule, profileRule) -> {
                if (core.containsKey(coreRule)) {
                    replaced.put(coreRule, profileRule);
                    ofProfile.remove(profileRule);
                }
            });
        }

        /** Adds the rule of the profile to the point of the core rule it stands in for. */
        private static List<AnswerPoint> withPartners(List<AnswerPoint> points,
                                                      Map<String, String> replaced) {
            if (replaced.isEmpty()) {
                return points;
            }
            List<AnswerPoint> out = new ArrayList<>();
            for (AnswerPoint point : points) {
                List<String> rules = new ArrayList<>(point.rules());
                for (String rule : point.rules()) {
                    String partner = replaced.get(rule);
                    if (partner != null && !rules.contains(partner)) {
                        rules.add(partner);
                    }
                }
                out.add(rules.equals(point.rules()) ? point : new AnswerPoint(point.topic(),
                        point.rule(), rules, point.paths(), point.title(), point.text(),
                        point.request(), point.values(), point.ruleText()));
            }
            return out;
        }

        private AnswerPoint extension(int open) {
            String key = open == 1 ? "extension.text.one" : "extension.text.many";
            String count = Integer.toString(open);
            AnswerText text = Sentences.fill(key, (name, language) -> "n".equals(name)
                    ? Optional.of(count) : Optional.empty()).orElseThrow();
            return new AnswerPoint(AnswerPoint.Topic.EXTENSION, Optional.empty(), List.of(),
                    Sentences.text("extension.title"), text, Optional.empty(), List.of(),
                    report.named().id().map(AnswerValues::safe));
        }

        /**
         * Weighs what the page check found by the table of {@link AnswerRules}: an account in
         * another country is an alert, another account, an amount and the invoice number are
         * points, a date and a rate are remarks. Two days of one period that are both
         * missing are one remark.
         */
        private void pages(PageCheckReport pages, List<AnswerPoint> alerts,
                           List<AnswerPoint> accounts, List<AnswerPoint> missing,
                           List<AnswerPoint> remarks) {
            List<PageCheck> all = pages.values();
            Optional<PageCheck> start = remark(all, PageCheck.Kind.PERIOD_START);
            Optional<PageCheck> end = remark(all, PageCheck.Kind.PERIOD_END);
            boolean period = start.isPresent() && end.isPresent();
            // Amounts that are not in the PDF at all are one cause: the PDF shows no totals
            // that can be read. Two or more of them are one point, where the first stood.
            List<PageCheck> amounts = new ArrayList<>();
            List<String> amountCodes = new ArrayList<>();
            int amountsAt = -1;
            for (PageCheck value : all) {
                Optional<AnswerRules.PageRow> row = AnswerRules.row(value, all);
                if (row.isEmpty()) {
                    continue;
                }
                String code = code(pages, value);
                switch (row.orElseThrow().weight()) {
                    case ALERT -> alerts.add(abroad(value, all, code));
                    case POINT -> {
                        if (value.kind() == PageCheck.Kind.IBAN
                                && !value.otherIbans().isEmpty()) {
                            accounts.add(another(value, code));
                        } else if (absentAmount(value)) {
                            if (amounts.isEmpty()) {
                                amountsAt = missing.size();
                            }
                            amounts.add(value);
                            amountCodes.add(code);
                        } else {
                            missing.add(missing(value, code));
                        }
                    }
                    case REMARK -> {
                        if (period && value.kind() == PageCheck.Kind.PERIOD_START) {
                            remarks.add(period(start.orElseThrow(), end.orElseThrow(), code));
                        } else if (!period || value.kind() != PageCheck.Kind.PERIOD_END) {
                            remarks.add(missing(value, code));
                        }
                    }
                    case NOTHING -> {
                        // A supplier with accounts in several countries: nothing to say.
                    }
                }
            }
            if (amounts.size() == 1) {
                missing.add(amountsAt, missing(amounts.get(0), amountCodes.get(0)));
            } else if (amounts.size() > 1) {
                missing.add(amountsAt, amounts(amounts, amountCodes));
            }
        }

        /** Tells whether a value is an amount the PDF does not show at all. */
        private static boolean absentAmount(PageCheck value) {
            boolean amount = switch (value.kind()) {
                case NET_TOTAL, GROSS_TOTAL, AMOUNT_DUE, VAT_TOTAL, VAT_AMOUNT -> true;
                default -> false;
            };
            return amount && value.onPage().isEmpty()
                    && value.reason().orElse(null) != PageCheck.Reason.CASH_DISCOUNT;
        }

        /**
         * The one point of several amounts the PDF does not show: every path, and every value
         * in the order of the paths.
         */
        private AnswerPoint amounts(List<PageCheck> amounts, List<String> codes) {
            List<String> rules = codes.stream().distinct().toList();
            List<String> paths = amounts.stream().map(value -> value.path().toString())
                    .toList();
            List<AnswerValue> shown = new ArrayList<>();
            List<AnswerText> named = new ArrayList<>();
            for (PageCheck value : amounts) {
                Optional<String> currency = currency(value);
                AnswerText data = both(language -> shown(value, currency, language));
                shown.add(new AnswerValue(AnswerValue.Role.IN_DATA, data));
                AnswerText label = Sentences.text("page.short." + value.kind().id());
                named.add(both(language -> label.in(language) + " " + data.in(language)));
            }
            AnswerText text = Sentences.fill("page.amounts.text", (name, language) ->
                    "list".equals(name) ? Optional.of(String.join(", ", named.stream()
                            .map(found -> found.in(language)).toList())) : Optional.empty())
                    .orElseThrow();
            return new AnswerPoint(AnswerPoint.Topic.PAGE_VALUE, Optional.of(rules.get(0)),
                    rules, paths, Sentences.text("page.amounts.title"), text, Optional.empty(),
                    shown, Optional.empty());
        }

        /** The value of one kind, where it is a remark. */
        private static Optional<PageCheck> remark(List<PageCheck> all, PageCheck.Kind kind) {
            return all.stream().filter(value -> value.kind() == kind)
                    .filter(value -> AnswerRules.row(value, all).map(AnswerRules.PageRow::weight)
                            .orElse(AnswerRules.Weight.NOTHING) == AnswerRules.Weight.REMARK)
                    .findFirst();
        }

        /** The code of the finding of the page check about a value. */
        private static String code(PageCheckReport pages, PageCheck value) {
            return pages.findings().stream()
                    .filter(finding -> finding.path().equals(Optional.of(value.path())))
                    .map(PageFinding::code).findFirst()
                    .orElse(value.kind() == PageCheck.Kind.IBAN ? PageFinding.IBAN_MISSING
                            : PageFinding.VALUE_MISSING);
        }

        /** The point of an account the page names in another country than the data. */
        private AnswerPoint abroad(PageCheck value, List<PageCheck> all, String code) {
            String country = AnswerRules.country(value.value());
            List<String> page = new ArrayList<>(AnswerRules.pageAccounts(all));
            List<String> countries = new ArrayList<>();
            for (String account : page) {
                String found = AnswerRules.country(account);
                if (!countries.contains(found)) {
                    countries.add(found);
                }
            }
            AnswerText data = both(language -> AnswerValues.safe(blocks(value.value())));
            AnswerText shown = both(language -> AnswerValues.safe(String.join(", ",
                    page.stream().map(Answers::blocks).toList())));
            AnswerText pageCountries = both(language -> list(countries.stream()
                    .map(code2 -> countryName(code2, language)).toList(), language));
            AnswerText dataCountry = both(language -> countryName(country, language));
            String key = countries.size() == 1 ? "page.abroad.text.one" : "page.abroad.text.many";
            AnswerText text = Sentences.fill(key, (name, language) -> switch (name) {
                case "page" -> Optional.of(pageCountries.in(language));
                case "data" -> Optional.of(dataCountry.in(language));
                default -> Optional.empty();
            }).orElseThrow();
            return new AnswerPoint(AnswerPoint.Topic.PAGE_ACCOUNT, Optional.of(code),
                    List.of(value.path().toString()), Sentences.text("page.abroad.title"), text,
                    Optional.empty(), List.of(new AnswerValue(AnswerValue.Role.IN_DATA, data),
                            new AnswerValue(AnswerValue.Role.ON_PAGE, shown)),
                    Optional.empty());
        }

        /** The point of another account on the page, in the same country. */
        private AnswerPoint another(PageCheck value, String code) {
            AnswerText data = both(language -> AnswerValues.safe(value.shownValue()));
            String others = AnswerValues.safe(String.join(", ", value.shownOtherIbans()));
            AnswerText page = new AnswerText(others, others);
            AnswerText text = Sentences.fill("page.account.text", (name, language) ->
                    switch (name) {
                        case "page" -> Optional.of(page.in(language));
                        case "data" -> Optional.of(data.in(language));
                        default -> Optional.empty();
                    }).orElseThrow();
            return new AnswerPoint(AnswerPoint.Topic.PAGE_ACCOUNT, Optional.of(code),
                    List.of(value.path().toString()), Sentences.text("page.account.title"),
                    text, Optional.empty(),
                    List.of(new AnswerValue(AnswerValue.Role.IN_DATA, data),
                            new AnswerValue(AnswerValue.Role.ON_PAGE, page)),
                    Optional.empty());
        }

        /**
         * The point or remark of a value that is not on the page: with what the page names in
         * its place where it names something, and of a due date that ends a cash discount,
         * with the days of both.
         */
        private AnswerPoint missing(PageCheck value, String code) {
            Optional<String> currency = currency(value);
            AnswerText data = both(language -> shown(value, currency, language));
            AnswerText label = Sentences.text("page.label." + value.kind().id());
            Optional<AnswerText> page = onPage(value, currency);
            if (value.reason().orElse(null) == PageCheck.Reason.CASH_DISCOUNT) {
                return discount(value, code, data, page);
            }
            boolean notation = AnswerRules.row(value, List.of(value)).filter(row -> row
                    == AnswerRules.PageRow.INVOICE_NUMBER_NOTATION).isPresent();
            return differs(value.kind().id() + (notation ? ".notation" : ""),
                    List.of(value.path().toString()), code, label, data, page);
        }

        /** The remark of both days of a period that the page gives otherwise. */
        private AnswerPoint period(PageCheck start, PageCheck end, String code) {
            AnswerText data = both(language -> range(shown(start, Optional.empty(), language),
                    shown(end, Optional.empty(), language), language));
            Optional<AnswerText> from = onPage(start, Optional.empty());
            Optional<AnswerText> to = onPage(end, Optional.empty());
            Optional<AnswerText> page = from.isPresent() && to.isPresent()
                    ? Optional.of(both(language -> range(from.orElseThrow().in(language),
                            to.orElseThrow().in(language), language)))
                    : Optional.empty();
            return differs("period", List.of(start.path().toString(),
                    end.path().toString()), code, Sentences.text("page.label.period"), data,
                    page);
        }

        /**
         * The point of a value that is not in the PDF, or that the PDF gives otherwise. The
         * title of a value the PDF gives otherwise is a whole title per kind, so that its word
         * agrees with the noun: Anderes Lieferdatum, Andere Rechnungsnummer.
         */
        private static AnswerPoint differs(String id, List<String> paths, String code,
                                           AnswerText label, AnswerText data,
                                           Optional<AnswerText> page) {
            String key = page.isPresent() ? "page.differs" : "page.value";
            AnswerText text = Sentences.fill(key + ".text", (name, language) ->
                    switch (name) {
                        case "data" -> Optional.of(data.in(language));
                        case "label" -> Optional.of(label.in(language));
                        case "page" -> page.map(found -> found.in(language));
                        default -> Optional.empty();
                    }).orElseThrow();
            AnswerText title = page.isPresent() ? Sentences.text("page.differs.title." + id)
                    : Sentences.fill(key + ".title", (name, language) ->
                            "label".equals(name) ? Optional.of(capitalized(label.in(language)))
                                    : Optional.empty()).orElseThrow();
            List<AnswerValue> shown = new ArrayList<>();
            shown.add(new AnswerValue(AnswerValue.Role.IN_DATA, data));
            page.ifPresent(found -> shown.add(new AnswerValue(AnswerValue.Role.ON_PAGE, found)));
            return new AnswerPoint(AnswerPoint.Topic.PAGE_VALUE, Optional.of(code), paths,
                    title, text, Optional.empty(), shown, Optional.empty());
        }

        /** The remark of a due date that is the last day of a cash discount. */
        private static AnswerPoint discount(PageCheck value, String code, AnswerText data,
                                            Optional<AnswerText> page) {
            Optional<AnswerText> days = days(value.days(), "page.days.after");
            Optional<AnswerText> granted = days(value.pageDays(), "page.days");
            BiFunction<String, AnswerLanguage, Optional<String>> fill = (name, language) ->
                    switch (name) {
                        case "data" -> Optional.of(data.in(language));
                        case "days" -> days.map(found -> found.in(language));
                        case "pageDays" -> granted.map(found -> found.in(language));
                        case "page" -> page.map(found -> found.in(language));
                        default -> Optional.empty();
                    };
            AnswerText text = Sentences.fillOrPlain("page.discount.text", fill)
                    .or(() -> Sentences.fill("page.discount.plain", fill))
                    .orElseGet(() -> Sentences.fill("page.discount.days", fill).orElseThrow());
            List<AnswerValue> shown = new ArrayList<>();
            shown.add(new AnswerValue(AnswerValue.Role.IN_DATA, data));
            page.ifPresent(found -> shown.add(new AnswerValue(AnswerValue.Role.ON_PAGE, found)));
            return new AnswerPoint(AnswerPoint.Topic.PAGE_VALUE, Optional.of(code),
                    List.of(value.path().toString()), Sentences.text("page.discount.title"),
                    text, Optional.empty(), shown, Optional.empty());
        }

        /** A number of days, as a sentence names it. */
        private static Optional<AnswerText> days(OptionalInt days, String key) {
            if (days.isEmpty()) {
                return Optional.empty();
            }
            String count = Integer.toString(days.getAsInt());
            return Sentences.fill(days.getAsInt() == 1 ? key + ".one" : key + ".many",
                    (name, language) -> "n".equals(name) ? Optional.of(count) : Optional.empty());
        }

        /** What the page names in place of a value, formatted as the data are, joined by or. */
        private static Optional<AnswerText> onPage(PageCheck value, Optional<String> currency) {
            if (value.onPage().isEmpty()) {
                return Optional.empty();
            }
            List<String> readings = value.onPage().stream().map(PageReading::value).toList();
            return Optional.of(both(language -> {
                List<String> shown = readings.stream().map(reading -> value.kind()
                        == PageCheck.Kind.INVOICE_NUMBER ? AnswerValues.safe(reading)
                        : AnswerValues.pageValue(value.kind().id(), reading, currency,
                                language)).toList();
                String or = Sentences.template(language, "page.or").orElseThrow();
                return join(shown, or, language);
            }));
        }

        private Optional<String> currency(PageCheck value) {
            return values.currency(value.kind() == PageCheck.Kind.VAT_TOTAL ? "BT-110"
                    : "BT-112");
        }

        /** A text in both languages, made by one function. */
        private static AnswerText both(java.util.function.Function<AnswerLanguage, String> made) {
            return new AnswerText(made.apply(AnswerLanguage.DE), made.apply(AnswerLanguage.EN));
        }

        private static String range(String from, String to, AnswerLanguage language) {
            return Sentences.template(language, "page.range").orElseThrow()
                    .replace("{from}", from).replace("{to}", to);
        }

        /** Names joined by commas and the last by and. */
        private static String list(List<String> names, AnswerLanguage language) {
            return join(names, Sentences.template(language, "checked.and").orElseThrow(),
                    language);
        }

        private static String join(List<String> parts, String last, AnswerLanguage language) {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) {
                    out.append(i == parts.size() - 1 ? " " + last + " " : ", ");
                }
                out.append(parts.get(i));
            }
            return out.toString();
        }

        /** A label at the start of a title: {@code invoice date} becomes a title's word. */
        private static String capitalized(String label) {
            return label.isEmpty() ? label
                    : Character.toUpperCase(label.charAt(0)) + label.substring(1);
        }

        private static String shown(PageCheck value, Optional<String> currency,
                                    AnswerLanguage language) {
            if (value.kind() == PageCheck.Kind.IBAN) {
                return AnswerValues.safe(value.shownValue());
            }
            return AnswerValues.pageValue(value.kind().id(), value.value(), currency, language);
        }

        private Optional<AnswerPoint> signature(SignatureResult found, List<String> notes) {
            domain = found.domain().map(AnswerValues::safe);
            String key = switch (found.status()) {
                case INTACT -> {
                    if (domain.isPresent()) {
                        notes.add("detail.signature.intact");
                    }
                    yield null;
                }
                case UNSIGNED -> {
                    notes.add("detail.signature.unsigned");
                    yield null;
                }
                case BROKEN -> "signature.broken";
                case MISSING -> "signature.missing";
                case KEY_UNKNOWN -> "signature.key-unknown";
                case KEY_NOT_VALID -> "signature.key-not-valid";
                case NOT_CHECKED -> "signature.not-checked";
            };
            if (key == null) {
                return Optional.empty();
            }
            return Optional.of(new AnswerPoint(AnswerPoint.Topic.SIGNATURE,
                    Optional.empty(), List.of(), Sentences.text(key + ".title"),
                    Sentences.text(key + ".text"), Optional.empty(), List.of(),
                    Optional.of(ruleText(found.message()))));
        }

        private void container(List<AnswerPoint> points, List<String> notes) {
            if (report.container().isEmpty()) {
                return;
            }
            boolean metadata = report.pdfaValidation().map(result -> !result.compliant())
                    .orElse(Boolean.FALSE);
            for (ContainerFinding finding : report.container().orElseThrow().findings()) {
                if (CONTAINER_POINTS.contains(finding.code())) {
                    if (points.stream().noneMatch(point -> point.rule()
                            .equals(Optional.of(finding.code())))) {
                        points.add(new AnswerPoint(AnswerPoint.Topic.CONTAINER,
                                Optional.of(finding.code()), List.of(),
                                Sentences.text("container.title"),
                                Sentences.text("container.text"), Optional.empty(),
                                List.of(), Optional.of(ruleText(finding.message()))));
                    }
                } else if (PointOrder.ACTIVE_CONTENT.equals(finding.code())) {
                    // Scripts or actions a viewer may run: a point to clear before the file
                    // is opened. A link a person has to click is information, and no point.
                    if (finding.severity() == Severity.WARNING && points.stream()
                            .noneMatch(point -> point.rule().equals(Optional.of(finding.code())))) {
                        points.add(new AnswerPoint(AnswerPoint.Topic.CONTAINER,
                                Optional.of(finding.code()), List.of(),
                                Sentences.text("active-content.title"),
                                Sentences.text("active-content.text"), Optional.empty(),
                                List.of(), Optional.of(ruleText(finding.message()))));
                    }
                } else if (finding.severity() == Severity.ERROR) {
                    metadata = true;
                }
            }
            if (metadata) {
                notes.add("detail.metadata");
            }
        }

        /** What the check left out, from the rows of the coverage that did not run. */
        private List<AnswerRules.Gap> gaps() {
            List<AnswerRules.Gap> gaps = new ArrayList<>();
            if (report.editionOpen()) {
                gaps.add(AnswerRules.Gap.EDITION);
            }
            for (Coverage.Row row : report.coverage().gaps()) {
                AnswerRules.Gap gap = switch (row.cause().orElseThrow()) {
                    case SKIPPED_BY_CALLER -> AnswerRules.Gap.LEFT_OUT;
                    case LIMIT_REACHED, WRITTEN_OVER_BOUND -> AnswerRules.Gap.LIMIT;
                    case EDITION_UNKNOWN, NO_PACK_FOR_EDITION, NO_ARTEFACTS_FOR_EDITION,
                            EXTENSION_FOR_ANOTHER_EDITION -> AnswerRules.Gap.EDITION;
                    case EXTENSION_REGISTRY_MISSING -> AnswerRules.Gap.EXTENSION_REGISTRY;
                    case NO_RULES_FOR_PROFILE -> null;
                    case NOT_RUN_BY_THIS_COMMAND, NOT_IN_THIS_VERSION, TERM_NOT_IN_SYNTAX,
                            ELEMENT_NOT_IN_MODEL, TERM_NOT_STATED -> AnswerRules.Gap.NOT_RUN;
                };
                if (gap != null && !gaps.contains(gap)) {
                    gaps.add(gap);
                }
            }
            return gaps;
        }
    }

    /** One broken rule, with what the native and the published findings said of it. */
    static final class Rule {
        /** How many missing terms one sentence names by name. */
        private static final int MAX_NAMES = 5;

        private final String code;
        private final boolean ofProfile;
        private boolean ofLayer;
        private final List<String> paths = new ArrayList<>();
        private final List<String> subjects = new ArrayList<>();
        private Optional<String> published = Optional.empty();
        private Optional<String> own = Optional.empty();

        private final AnswerValues values;
        private final Optional<String> number;
        private final Optional<String> profile;

        Rule(String code, boolean ofProfile, AnswerValues values, Optional<String> profile) {
            this.code = code;
            this.ofProfile = ofProfile;
            this.values = values;
            this.number = values.number();
            this.profile = profile;
        }

        Rule layer() {
            ofLayer = true;
            return this;
        }

        void native_(List<String> found, String message) {
            found.stream().filter(path -> !paths.contains(path)).forEach(paths::add);
            if (own.isEmpty()) {
                own = Optional.of(message);
            }
        }

        /** Adds the term or group a finding of a layer names, such as a missing one. */
        void subject(String subject) {
            if (!subject.isEmpty() && !subjects.contains(subject)) {
                subjects.add(subject);
            }
        }

        void published(String message) {
            if (published.isEmpty()) {
                published = Optional.of(message);
            }
        }

        AnswerPoint point(boolean profileRule, boolean alone) {
            String key = key();
            Optional<Arithmetic.Sums> sums = Arithmetic.of(code, paths, values);
            // The decimals a rule allows are a fact of the edition: two for every amount of
            // 2017, the minor unit of the currency in 2026. Where it is not known, the
            // sentence names no number.
            boolean decimals = "rule.BR-DEC".equals(key);
            // A rule on decimals names the term it is about, and the value: that of the
            // path the finding names, else the first value of the term with too many
            // decimals, looked up in the document where a layer gives no path.
            Optional<String> term = decimals ? values.decimalTerm(code, paths)
                    : Optional.empty();
            List<String> at = new ArrayList<>(paths);
            term.flatMap(found -> values.decimalPath(found, paths))
                    .filter(found -> !at.contains(found))
                    .ifPresent(found -> at.add(0, found));
            OptionalInt places = decimals ? values.fractionDigits(at) : OptionalInt.empty();
            String sentence = places.isEmpty() ? key : key + "." + switch (places.getAsInt()) {
                case 0 -> "0";
                case 1 -> "1";
                default -> "n";
            };
            BiFunction<String, AnswerLanguage, Optional<String>> fill = (name, language) ->
                    switch (name) {
                        case "places" -> places.isPresent()
                                ? Optional.of(number(places.getAsInt(), language))
                                : Optional.empty();
                        case "term" -> term.flatMap(found ->
                                AnswerValues.amountName(found, language, true));
                        case "subject" -> term.flatMap(found ->
                                AnswerValues.amountName(found, language, false))
                                .map(Rule::capital);
                        case "value" -> decimals ? values.exact(at, language)
                                : values.first(at);
                        case "line" -> values.line(at);
                        default -> value(name, language, sums);
                    };
            AnswerText title = Sentences.fill(key + ".title", fill).orElseThrow();
            String general = profileRule ? "profile.general" : "rule.general";
            String named = sentence + ".named";
            Optional<AnswerText> sentenceOwn = Sentences.fill(named + ".line", fill)
                    .or(() -> Sentences.fill(named + ".text", fill))
                    .or(() -> Sentences.fill(named + ".plain", fill))
                    .or(() -> Sentences.fill(sentence + ".line", fill))
                    .or(() -> Sentences.fill(sentence + ".text", fill))
                    .or(() -> Sentences.fill(sentence + ".plain", fill));
            AnswerText text = sentenceOwn.or(() -> Sentences.fill(general + ".text", fill))
                    .orElseGet(() -> Sentences.fill(general + ".plain", fill).orElseThrow());
            if (alone) {
                // A rule only the format asks for: the text says when it matters, and where
                // the text had nothing to add to the title, it says only that. The general
                // text names the format, and so does the context.
                AnswerText context = Sentences.fillOrPlain("profile.context", fill)
                        .orElseThrow();
                AnswerText before = text;
                boolean nothing = sentenceOwn.isEmpty() && profileRule;
                text = new AnswerText(nothing || repeats(title, before, AnswerLanguage.DE)
                        ? context.de() : before.de() + " " + context.de(),
                        nothing || repeats(title, before, AnswerLanguage.EN) ? context.en()
                                : before.en() + " " + context.en());
            }
            AnswerText said = text;
            // The general sentence points to the details of this page, which the supplier
            // does not see; the text for the supplier names the rule instead.
            Optional<AnswerText> request = Sentences.fill(key + ".request", fill)
                    .or(() -> "rule.general".equals(key)
                            ? Sentences.fillOrPlain("rule.general.request", (name, language) ->
                                    switch (name) {
                                        case "number" -> number;
                                        case "rule" -> Optional.of(AnswerValues.safe(code));
                                        default -> Optional.empty();
                                    })
                            : Optional.of(request(title, said, number)));
            List<AnswerValue> shown = new ArrayList<>();
            sums.ifPresent(found -> {
                shown.add(new AnswerValue(AnswerValue.Role.STATED, found.stated()));
                shown.add(new AnswerValue(AnswerValue.Role.COMPUTED, found.computed()));
            });
            return new AnswerPoint(profileRule ? AnswerPoint.Topic.PROFILE_RULE
                    : AnswerPoint.Topic.RULE, Optional.of(code), at, title, text,
                    request, shown, published.or(() -> own).map(Answers::ruleText));
        }

        /** Writes the first letter of a name in capitals, for the start of a sentence. */
        private static String capital(String name) {
            return name.isEmpty() ? name
                    : name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
        }

        /** The key of the sentences of this rule. */
        String key() {
            if (ofLayer) {
                return code.startsWith("ESJ-L3-MISSING-") && !subjects.isEmpty()
                        ? "missing" : "layer";
            }
            // BR-50 (a transfer without an account number) and BR-61 (a transfer without
            // an account) are one cause over one payment: the supplier gave no account to
            // pay to. They share one sentence, so that the answer joins them into one
            // point. No other pair of rule numbers is joined this way; two rules that
            // merely say the same thing about the same values are joined by the sentence
            // they fill, whatever their numbers.
            if ("BR-50".equals(code)) {
                return "rule.BR-61";
            }
            if (Sentences.has("rule." + code + ".title")) {
                return "rule." + code;
            }
            if (code.startsWith("BR-CL-")) {
                return "rule.BR-CL";
            }
            if (code.startsWith("BR-DEC-")) {
                return "rule.BR-DEC";
            }
            return ofProfile ? "profile.general" : "rule.general";
        }

        private Optional<String> value(String name, AnswerLanguage language,
                                       Optional<Arithmetic.Sums> sums) {
            switch (name) {
                case "number":
                    return number;
                case "profile":
                    return profile;
                case "value":
                    return values.first(paths);
                case "line":
                    return values.line(paths);
                case "vat":
                    return values.wrongVatNumber(paths);
                case "form":
                    return Optional.of(values.vatForm(paths));
                case "names":
                    return names(language);
                case "stated":
                    return sums.map(found -> found.stated().in(language));
                case "computed":
                    return sums.map(found -> found.computed().in(language));
                default:
                    int colon = name.indexOf(':');
                    if (colon < 0) {
                        return Optional.empty();
                    }
                    return values.placeholder(name.substring(0, colon),
                            List.of(name.substring(colon + 1).split("\\|")), paths,
                            language);
            }
        }

        /** A small number as a word, a larger one in digits. */
        private static String number(int number, AnswerLanguage language) {
            return Sentences.template(language, "number." + number)
                    .orElseGet(() -> Integer.toString(number));
        }

        /** The names of the missing terms, in order, at most five and a count of the rest. */
        private Optional<String> names(AnswerLanguage language) {
            if (subjects.isEmpty()) {
                return Optional.empty();
            }
            List<String> shown = new ArrayList<>();
            for (String subject : subjects.subList(0, Math.min(MAX_NAMES, subjects.size()))) {
                shown.add(values.termName(subject, language));
            }
            int rest = subjects.size() - shown.size();
            if (rest > 0) {
                shown.add(Sentences.fill("missing.more", (name, any) -> "n".equals(name)
                        ? Optional.of(Integer.toString(rest)) : Optional.empty())
                        .orElseThrow().in(language));
            }
            String and = Sentences.template(language, "checked.and").orElseThrow();
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < shown.size(); i++) {
                if (i > 0) {
                    out.append(i == shown.size() - 1 ? " " + and + " " : ", ");
                }
                out.append(shown.get(i));
            }
            return Optional.of(out.toString());
        }
    }

    /** The two amounts of a rule that computes one value from others. */
    static final class Arithmetic {

        /**
         * The value the invoice states and the one the rule computes, formatted.
         *
         * @param stated   the value the invoice states
         * @param computed the value the rule computes
         */
        record Sums(AnswerText stated, AnswerText computed) {
        }

        private Arithmetic() {
        }

        static Optional<Sums> of(String code, List<String> paths, AnswerValues values) {
            return switch (code) {
                case "BR-CO-10" -> pair(values, "BT-106", values.decimal("/BG-22/BT-106", false),
                        values.sum("BG-25", "BT-131"));
                case "BR-CO-11" -> pair(values, "BT-107", values.decimal("/BG-22/BT-107", false),
                        values.sum("BG-20", "BT-92"));
                case "BR-CO-12" -> pair(values, "BT-108", values.decimal("/BG-22/BT-108", false),
                        values.sum("BG-21", "BT-99"));
                case "BR-CO-13" -> pair(values, "BT-109", values.decimal("/BG-22/BT-109", false),
                        values.decimal("/BG-22/BT-106", false).flatMap(net ->
                                values.decimal("/BG-22/BT-107", true).flatMap(allowances ->
                                        values.decimal("/BG-22/BT-108", true).map(charges ->
                                                net.subtract(allowances).add(charges)))));
                case "BR-CO-14" -> pair(values, "BT-110", values.decimal("/BG-22/BT-110", false),
                        values.sum("BG-23", "BT-117"));
                case "BR-CO-15" -> pair(values, "BT-112", values.decimal("/BG-22/BT-112", false),
                        values.decimal("/BG-22/BT-109", false).flatMap(net ->
                                values.decimal("/BG-22/BT-110", true).map(net::add)));
                case "BR-CO-16" -> pair(values, "BT-115", values.decimal("/BG-22/BT-115", false),
                        values.decimal("/BG-22/BT-112", false).flatMap(total ->
                                values.decimal("/BG-22/BT-113", true).flatMap(paid ->
                                        values.decimal("/BG-22/BT-114", true).map(rounding ->
                                                total.subtract(paid).add(rounding)))));
                case "BR-CO-17", "BR-S-09" -> breakdown(paths, values);
                default -> Optional.empty();
            };
        }

        /** The VAT of one breakdown: the taxable amount times the rate. */
        private static Optional<Sums> breakdown(List<String> paths, AnswerValues values) {
            Optional<String> amount = values.path("BT-117", paths);
            Optional<String> base = values.path("BT-116", paths);
            Optional<String> rate = values.path("BT-119", paths);
            if (amount.isEmpty() || base.isEmpty() || rate.isEmpty()) {
                return Optional.empty();
            }
            Optional<BigDecimal> computed = values.decimal(base.orElseThrow(), false)
                    .flatMap(taxable -> values.decimal(rate.orElseThrow(), false).map(percent ->
                            taxable.multiply(percent).movePointLeft(2)
                                    .setScale(2, RoundingMode.HALF_UP)));
            return pair(values, "BT-117", values.decimal(amount.orElseThrow(), false), computed);
        }

        private static Optional<Sums> pair(AnswerValues values, String term,
                                           Optional<BigDecimal> stated,
                                           Optional<BigDecimal> computed) {
            if (stated.isEmpty() || computed.isEmpty()) {
                return Optional.empty();
            }
            Optional<String> currency = values.currency(term);
            return Optional.of(new Sums(
                    new AnswerText(AnswerValues.amount(stated.orElseThrow(), currency,
                                    AnswerLanguage.DE),
                            AnswerValues.amount(stated.orElseThrow(), currency, AnswerLanguage.EN)),
                    new AnswerText(AnswerValues.amount(computed.orElseThrow(), currency,
                                    AnswerLanguage.DE),
                            AnswerValues.amount(computed.orElseThrow(), currency,
                                    AnswerLanguage.EN))));
        }
    }
}

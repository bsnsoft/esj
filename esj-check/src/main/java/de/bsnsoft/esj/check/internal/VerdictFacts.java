package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.syntax.ComponentRun;
import de.bsnsoft.esj.syntax.Engine;
import de.bsnsoft.esj.syntax.FindingCategory;
import de.bsnsoft.esj.syntax.Pack;
import de.bsnsoft.esj.syntax.SyntaxFinding;
import de.bsnsoft.esj.syntax.SyntaxReport;
import de.bsnsoft.esj.validate.Severity;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Two facts a validation reports beside its verdict: whether the invoice meets the rules of
 * the core model of EN 16931, and whether it meets the rules of the profile it names.
 *
 * <p>The verdict is one answer for the profile the document names, and it cannot say which
 * of the two a failing invoice fails. An EXTENDED invoice of Factur-X may break a rule of the
 * core model that its profile relaxes, and an XRechnung invoice may meet every rule of the
 * core model and break a rule of its own specification. The two facts say which, and they
 * never change the verdict or the exit code.
 *
 * <p>The core model counts the business rules, the code list rules and the decimal rules of
 * EN 16931 ({@code EN-BR}, {@code EN-CL}, {@code EN-DEC}), native and published, at the level
 * of the standard rather than the level a profile gives them. A finding a pack names as a
 * known defect of its published rule does not count. For a document of an extension of
 * EN 16931, known or not, a finding about the syntax binding of the core model does not count
 * either: an extension may change the binding. For every other document a schema error, or a
 * fatal finding of the syntax binding ({@code CII-SR}, {@code CII-DT}, {@code UBL-SR},
 * {@code UBL-DT}), violates the core model.
 *
 * <p>A document that names another edition of EN 16931 than the one it was measured by has no
 * decided core model: the rules that ran are not the ones it asks for. Its profile belongs to
 * that edition too, and is decided only where the rules of the profile ran.
 *
 * <p>All of it is derived by {@link #derive} from a handful of answers, so that the table of
 * cases is tested without a run.
 */
public final class VerdictFacts {

    /** The categories of the business, code list and decimal rules of the core model. */
    private static final Set<FindingCategory> CORE_RULES =
            Set.of(FindingCategory.EN_BR, FindingCategory.EN_CL, FindingCategory.EN_DEC);

    /** The categories of the syntax binding of the core model. */
    private static final Set<FindingCategory> BINDING =
            Set.of(FindingCategory.UBL_BINDING, FindingCategory.CII_BINDING);

    /** The identifier of EN 16931 itself, of any edition, with no specification after it. */
    private static final Pattern CORE_ONLY = Pattern.compile("urn:cen\\.eu:en16931:[0-9]{4}");

    private static final String CORE_PREFIX = "urn:cen.eu:en16931:";

    private static final String CONFORMANT = "#conformant#";

    /** The year of the edition a {@code semanticModel} names. */
    private static final Pattern MODEL_EDITION = Pattern.compile("EN16931-1:([0-9]{4})");

    /** The edition an XML input is read as. */
    private static final String EDITION = "2017";

    private VerdictFacts() {
    }

    /** What a run found about one set of rules. */
    public enum State {
        /** The rules ran and found nothing they count as fatal. */
        MET("met"),
        /** A rule the set counts as fatal was broken. */
        VIOLATED("violated"),
        /** The rules did not run, or did not finish, and nothing was found broken. */
        NOT_DECIDED("not-decided"),
        /** The document names EN 16931 and nothing else, so there is no profile. */
        NONE("none");

        private final String token;

        State(String token) {
            this.token = token;
        }

        /** Returns the word the JSON report writes. */
        public String token() {
            return token;
        }
    }

    /**
     * The profile a document names.
     *
     * @param id   the customization identifier (BT-24), empty where none could be read
     * @param name the name of the profile, where a pack of this run knows one
     */
    public record Named(Optional<String> id, Optional<String> name) {

        /** Nothing known about a profile. */
        public static final Named UNKNOWN = new Named(Optional.empty(), Optional.empty());

        /**
         * Refuses a missing member.
         *
         * @param id   the customization identifier
         * @param name the name of the profile
         */
        public Named {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
        }

        /**
         * Names a profile by the packs that may know it.
         *
         * @param id    the customization identifier, empty where none could be read
         * @param packs the packs to ask for a name, in order
         * @return the profile
         */
        public static Named of(Optional<String> id, Stream<Pack> packs) {
            Optional<String> known = id.filter(text -> !text.isEmpty());
            Optional<String> name = known.flatMap(text -> packs
                    .map(pack -> pack.profileName(text))
                    .flatMap(Optional::stream).findFirst());
            return new Named(known, name);
        }
    }

    /**
     * The two facts.
     *
     * @param core    the rules of the core model of EN 16931
     * @param profile the rules of the profile, as the profile counts them
     * @param named   the profile the document names
     */
    public record Facts(State core, State profile, Named named) {

        /**
         * Refuses a missing member and a core model without a decision of its own kind.
         *
         * @param core    the rules of the core model
         * @param profile the rules of the profile
         * @param named   the profile the document names
         */
        public Facts {
            Objects.requireNonNull(core, "core");
            Objects.requireNonNull(profile, "profile");
            Objects.requireNonNull(named, "named");
            if (core == State.NONE) {
                throw new IllegalArgumentException("the core model is never absent");
            }
        }
    }

    /**
     * The answers the two facts are derived from.
     *
     * @param coreRulesRan     whether the rules of the core model ran to the end, natively
     *                         or as a published rule set
     * @param coreRuleBroken   whether a rule of the core model is broken at the level of the
     *                         standard, known defects of published rules left out
     * @param bindingBroken    whether the document failed its schema, or broke a fatal rule
     *                         of the syntax binding of the core model
     * @param extension        whether the document names an extension of EN 16931
     * @param coreOnly         whether the document names EN 16931 and nothing else
     * @param profileBroken    whether a rule the profile counts as fatal is broken
     * @param profileRulesRan  whether every rule the profile asks for ran
     * @param anotherEdition   whether the document names another edition of EN 16931 than the
     *                         one whose rules ran
     */
    public record Inputs(boolean coreRulesRan,
                  boolean coreRuleBroken,
                  boolean bindingBroken,
                  boolean extension,
                  boolean coreOnly,
                  boolean profileBroken,
                  boolean profileRulesRan,
                  boolean anotherEdition) {
    }

    /**
     * Derives the two facts from their answers.
     *
     * @param in    the answers
     * @param named the profile the document names
     * @return the facts
     */
    public static Facts derive(Inputs in, Named named) {
        State core;
        if (in.anotherEdition()) {
            core = State.NOT_DECIDED;
        } else if (in.coreRuleBroken() || in.bindingBroken() && !in.extension()) {
            core = State.VIOLATED;
        } else {
            core = in.coreRulesRan() ? State.MET : State.NOT_DECIDED;
        }
        State profile;
        if (in.coreOnly()) {
            profile = State.NONE;
        } else if (in.anotherEdition() && !in.profileRulesRan()) {
            profile = State.NOT_DECIDED;
        } else if (in.profileBroken()) {
            profile = State.VIOLATED;
        } else {
            profile = in.profileRulesRan() ? State.MET : State.NOT_DECIDED;
        }
        return new Facts(core, profile, named);
    }

    /**
     * Returns the two facts of a validation.
     *
     * @param report what every engine found
     * @return the facts
     */
    public static Facts of(Validation.Report report) {
        List<SyntaxReport> ran = new ArrayList<>();
        report.syntaxCheck().report().ifPresent(ran::add);
        report.written().check().flatMap(SyntaxCheck::report).ifPresent(ran::add);
        Named named = report.named();
        String id = named.id().orElse("");

        boolean coreRuleBroken = report.ruleCheck().findings().stream()
                .anyMatch(levelled -> levelled.standard() == Severity.ERROR);
        boolean bindingBroken = !report.syntaxFindings().isEmpty();
        boolean publishedCoreRan = false;
        for (SyntaxReport syntax : ran) {
            for (SyntaxFinding finding : syntax.findings()) {
                if (syntax.knownDefect(finding).isPresent()) {
                    continue;
                }
                boolean fatal = finding.flag() == Severity.ERROR;
                if (fatal && CORE_RULES.contains(finding.category())) {
                    coreRuleBroken = true;
                }
                if (fatal && (BINDING.contains(finding.category())
                        || finding.engine() == Engine.XSD || finding.engine() == Engine.PARSER)) {
                    bindingBroken = true;
                }
            }
            for (ComponentRun component : syntax.ran()) {
                if (component.engine() == Engine.SCHEMATRON && !component.stopped()
                        && component.component().startsWith("en16931-")) {
                    publishedCoreRan = true;
                }
            }
        }
        boolean coreRulesRan = report.ruleCheck().checked() || publishedCoreRan;

        boolean profileBroken = report.syntaxCheck().failed() || report.written().failed()
                || report.ruleCheck().failed();
        boolean profileRulesRan = report.coverage().rows().stream()
                .filter(row -> OFFICIAL.contains(row.component()))
                .allMatch(row -> row.cause().isEmpty())
                && report.coverage().rows().stream()
                        .anyMatch(row -> row.component().equals(Coverage.PROFILE_RULES));

        return derive(new Inputs(coreRulesRan, coreRuleBroken, bindingBroken,
                namesExtension(id), CORE_ONLY.matcher(id).matches(), profileBroken,
                profileRulesRan, namesAnotherEdition(id, report.semanticModel())), named);
    }

    /**
     * Returns what the text report says about the core model.
     *
     * <p>Where the profile allows what the core model forbids, a broken rule of the core
     * model is what the profile was made for and not a fault of the invoice, and the words
     * say so. A broken rule that leaves the profile undecided is one of an extension whose
     * own rules did not run: for every other document it decides the profile as well.
     *
     * @param facts the facts
     * @return the words after the label
     */
    public static String coreWords(Facts facts) {
        return switch (facts.core()) {
            case MET -> "met";
            case VIOLATED -> switch (facts.profile()) {
                case MET -> "not all met; the profile allows what differs";
                case NOT_DECIDED -> "not all met; the extension may allow what differs";
                default -> "violated";
            };
            case NOT_DECIDED -> "not decided";
            case NONE -> throw new IllegalStateException("the core model is never absent");
        };
    }

    /**
     * Returns what the text report says about the profile.
     *
     * @param facts the facts
     * @return the words after the label
     */
    public static String profileWords(Facts facts) {
        if (facts.profile() == State.NONE) {
            return "none; the invoice names EN 16931 alone";
        }
        String state = facts.profile() == State.NOT_DECIDED ? "not decided"
                : facts.profile().token();
        Named named = facts.named();
        Optional<String> id = named.id().map(ValueText::oneLine);
        String which = named.name().map(name -> name + id.map(text -> " (" + text + ")")
                        .orElse(""))
                .or(() -> id).orElse("");
        return which.isEmpty() ? state : state + " — " + which;
    }

    /** The rows of the coverage that say whether the rules of the profile ran. */
    private static final Set<String> OFFICIAL = Set.of(Coverage.SYNTAX_BINDING,
            Coverage.WRITTEN_SYNTAX, Coverage.PROFILE_RULES, Coverage.BUSINESS_RULES);

    /**
     * Tells whether a customization identifier names an extension of EN 16931: it begins
     * with the identifier of the standard and has a segment that says conformant.
     *
     * @param id the customization identifier
     * @return whether it names an extension
     */
    public static boolean namesExtension(String id) {
        return id.startsWith(CORE_PREFIX) && id.contains(CONFORMANT);
    }

    /**
     * Tells whether a customization identifier names EN 16931 in another edition than the one
     * the document was measured by.
     *
     * @param id            the customization identifier
     * @param semanticModel the {@code semanticModel} of the document, empty where none was
     *                      built; an XML input is then measured by the edition of 2017
     * @return whether it names another edition
     */
    public static boolean namesAnotherEdition(String id, Optional<String> semanticModel) {
        String measured = semanticModel.map(MODEL_EDITION::matcher).filter(Matcher::lookingAt)
                .map(matcher -> matcher.group(1)).orElse(EDITION);
        return id.startsWith(CORE_PREFIX) && !id.startsWith(CORE_PREFIX + measured);
    }
}

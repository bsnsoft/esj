package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.check.AnswerKind;
import de.bsnsoft.esj.check.AnswerPoint;
import de.bsnsoft.esj.check.NoInvoiceReason;
import de.bsnsoft.esj.check.RuleState;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * How the kind of an answer is derived from the facts of a check, and which points it
 * carries. The first rule that matches decides; {@code docs/answer.md} has the table.
 *
 * <p>It works on points that are already worded, so that the table is tested without a run
 * and without a sentence: {@link Answers} words them, this class chooses among them.
 */
public final class AnswerRules {

    private AnswerRules() {
    }

    /** What the check left out, or could not finish, where nothing else was found. */
    public enum Gap {
        /** A bound or the time limit stopped the check. */
        LIMIT("detail.limit"),
        /**
         * The caller left a part out: {@code --no-syntax}, {@code --schema-only},
         * {@code --rules none}.
         */
        LEFT_OUT("detail.left-out"),
        /** The invoice names another edition of EN 16931, for which there are no rules here. */
        EDITION("detail.edition"),
        /** The invoice carries terms of an extension whose registry was not loaded. */
        EXTENSION_REGISTRY("detail.extension-registry"),
        /** A part of the official check could not run over this document. */
        NOT_RUN("detail.not-run");

        private final String key;

        Gap(String key) {
            this.key = key;
        }

        /**
         * Returns the key of the sentence of the details.
         *
         * @return the key
         */
        public String key() {
            return key;
        }
    }

    /**
     * The facts of one check, with the points that are already worded.
     *
     * @param noInvoice      why the file holds no e-invoice, where it holds none
     * @param unreadable     the points of XML that is not well-formed, not in its declared
     *                       encoding, or refused by its schema
     * @param core           the state of the rules of the core model, empty where the check
     *                       reached no verdict
     * @param profile        the state of the rules of the profile, empty likewise
     * @param extension      the point of an extension without rules here, where the invoice
     *                       names one and departs from the standard
     * @param coreRules      the points of the broken rules of the standard, one per rule
     * @param profileRules   the points of the broken rules of the profile, one per rule,
     *                       worded for an answer that asks for a correction
     * @param profileAlone   the same points, worded for an invoice that keeps the standard
     * @param several        the point of a PDF with several invoices
     * @param accounts       the points of another account on the pages
     * @param pageValues     the points of values of the data missing on the pages
     * @param signature      the point of a signature that is broken, missing or unchecked
     * @param container      the points of an unsafe or ambiguous attachment
     * @param gaps           what was left out or not finished
     * @param relaxed        the detail of a profile that allows what the standard forbids,
     *                       given where the core model is violated and the profile met
     * @param notes          details that stand whatever the kind: the profile whose rules did
     *                       not run, metadata of the PDF, a signature that is intact
     */
    public record Facts(Optional<NoInvoiceReason> noInvoice,
                        List<AnswerPoint> unreadable,
                        Optional<RuleState> core,
                        Optional<RuleState> profile,
                        Optional<AnswerPoint> extension,
                        List<AnswerPoint> coreRules,
                        List<AnswerPoint> profileRules,
                        List<AnswerPoint> profileAlone,
                        Optional<AnswerPoint> several,
                        List<AnswerPoint> accounts,
                        List<AnswerPoint> pageValues,
                        Optional<AnswerPoint> signature,
                        List<AnswerPoint> container,
                        List<Gap> gaps,
                        Optional<String> relaxed,
                        List<String> notes) {

        /**
         * Copies the lists and checks that nothing is missing.
         *
         * @param noInvoice    why the file holds no e-invoice
         * @param unreadable   the points of unreadable XML
         * @param core         the state of the core model
         * @param profile      the state of the profile
         * @param extension    the point of an extension without rules
         * @param coreRules    the points of the rules of the standard
         * @param profileRules the points of the rules of the profile
         * @param profileAlone the same, for an invoice that keeps the standard
         * @param several      the point of several invoices
         * @param accounts     the points of another account
         * @param pageValues   the points of missing values
         * @param signature    the point of the signature
         * @param container    the points of the container
         * @param gaps         what was left out
         * @param relaxed      the detail of a profile that allows a departure
         * @param notes        details that always stand
         */
        public Facts {
            Objects.requireNonNull(noInvoice, "noInvoice");
            unreadable = List.copyOf(unreadable);
            Objects.requireNonNull(core, "core");
            Objects.requireNonNull(profile, "profile");
            Objects.requireNonNull(extension, "extension");
            coreRules = List.copyOf(coreRules);
            profileRules = List.copyOf(profileRules);
            profileAlone = List.copyOf(profileAlone);
            Objects.requireNonNull(several, "several");
            accounts = List.copyOf(accounts);
            pageValues = List.copyOf(pageValues);
            Objects.requireNonNull(signature, "signature");
            container = List.copyOf(container);
            gaps = List.copyOf(gaps);
            Objects.requireNonNull(relaxed, "relaxed");
            notes = List.copyOf(notes);
        }

        /**
         * Returns facts with nothing found and nothing known, for tests and as a start.
         *
         * @return the facts
         */
        public static Facts none() {
            return new Facts(Optional.empty(), List.of(), Optional.empty(), Optional.empty(),
                    Optional.empty(), List.of(), List.of(), List.of(), Optional.empty(),
                    List.of(), List.of(), Optional.empty(), List.of(), List.of(),
                    Optional.empty(), List.of());
        }
    }

    /**
     * What the rules came to.
     *
     * @param kind    the kind
     * @param points  the points, money first ({@link PointOrder})
     * @param details the keys of the details, or finished sentences, in order
     */
    public record Derived(AnswerKind kind, List<AnswerPoint> points, List<String> details) {

        /**
         * Copies the lists.
         *
         * @param kind    the kind
         * @param points  the points
         * @param details the details
         */
        public Derived {
            Objects.requireNonNull(kind, "kind");
            points = List.copyOf(points);
            details = List.copyOf(details);
        }
    }

    /**
     * Derives the answer from the facts.
     *
     * @param facts the facts
     * @return the kind, the points and the details
     */
    public static Derived derive(Facts facts) {
        // 1. No e-invoice: nothing else is asked.
        if (facts.noInvoice().isPresent()) {
            return new Derived(AnswerKind.NO_INVOICE, List.of(),
                    List.of("detail.no-invoice." + facts.noInvoice().orElseThrow().token()));
        }
        List<String> details = new ArrayList<>();
        List<AnswerPoint> points = new ArrayList<>(facts.accounts());
        boolean correction = false;
        RuleState core = facts.core().orElse(null);
        RuleState profile = facts.profile().orElse(null);
        if (!facts.unreadable().isEmpty()) {
            // 2. XML that is not well-formed, or that its schema refuses.
            correction = true;
            points.addAll(facts.unreadable());
            points.addAll(facts.coreRules());
            points.addAll(facts.profileRules());
        } else if (core == RuleState.VIOLATED && profile == RuleState.MET) {
            // 3. The profile allows what the standard forbids: no point.
            facts.relaxed().ifPresent(details::add);
        } else if (core == RuleState.VIOLATED && facts.extension().isPresent()) {
            // 4. An extension without rules here, which departs from the standard.
            points.add(facts.extension().orElseThrow());
        } else if (core == RuleState.VIOLATED) {
            // 5. A rule of the standard is broken.
            correction = true;
            points.addAll(facts.coreRules());
            points.addAll(facts.profileRules());
        }
        // 6. Several invoices in one PDF.
        facts.several().ifPresent(points::add);
        // 7. The standard is kept and a rule of the named profile is broken.
        if (!correction && profile == RuleState.VIOLATED) {
            points.addAll(facts.profileAlone());
        }
        // 8. to 10. The pages, the signature and the container.
        points.addAll(facts.pageValues());
        facts.signature().ifPresent(points::add);
        points.addAll(facts.container());

        AnswerKind kind;
        if (correction) {
            kind = AnswerKind.CORRECTION;
        } else if (!points.isEmpty()) {
            // 11. Points were found.
            kind = AnswerKind.REVIEW;
        } else if (!facts.gaps().isEmpty() || core == null) {
            // 12. A part of the check did not run.
            kind = AnswerKind.PARTIAL;
        } else {
            // 13. Nothing.
            kind = AnswerKind.CLEAR;
        }
        // Money first: a person who gets many points reads the first three.
        points = new ArrayList<>(PointOrder.sort(points));
        if (kind != AnswerKind.CORRECTION) {
            points.replaceAll(AnswerPoint::withoutRequest);
        }
        // A file that cannot be read stops the check: what did not run after it is no gap
        // of its own, and saying so would only blur the one thing to ask for.
        List<Gap> gaps = facts.unreadable().isEmpty() ? facts.gaps() : List.of();
        for (Gap gap : gaps) {
            details.add(gap.key());
        }
        if (core == null && facts.unreadable().isEmpty() && !gaps.contains(Gap.LIMIT)) {
            details.add(Gap.LIMIT.key());
        }
        details.addAll(facts.notes());
        return new Derived(kind, points, details);
    }
}

package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.check.AnswerKind;
import de.bsnsoft.esj.check.AnswerPoint;
import de.bsnsoft.esj.check.NoInvoiceReason;
import de.bsnsoft.esj.check.RuleState;
import de.bsnsoft.esj.pdf.PageCheck;
import de.bsnsoft.esj.pdf.PageReading;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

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

    /** How much a difference between the pages of a PDF and its data weighs. */
    public enum Weight {
        /** The answer becomes {@link AnswerKind#DO_NOT_PAY}. */
        ALERT,
        /** A point of the answer. */
        POINT,
        /** A remark: it stands in the answer and weighs nothing for its kind. */
        REMARK,
        /** Nothing at all. */
        NOTHING
    }

    /**
     * The table of {@code docs/answer.md} that weighs what the page check found: one row
     * per case, each with its weight and the reason for it. A person who pays invoices is
     * given a point only where a payment could go wrong.
     */
    public enum PageRow {

        /**
         * An account of the data is not on the page, the page names at least one account,
         * and none of them is in the country of this one.
         */
        ACCOUNT_ABROAD(Weight.ALERT, "an account moved to another country is the usual mark"
                + " of a forged invoice, whichever side carries the foreign one"),

        /**
         * The account of the data is not on the page, and the page names another one in the
         * same country, or none.
         */
        ACCOUNT_OTHER(Weight.POINT, "the money may go to an account the supplier does not"
                + " use, and a person has to ask before paying"),

        /** An amount of the data is not on the page: net, gross, due, VAT total, VAT amount. */
        AMOUNT(Weight.POINT, "the amount that is paid or booked is not the one a person"
                + " approved on the page"),

        /** The invoice number is not on the page, also where the page names another one. */
        INVOICE_NUMBER(Weight.POINT, "the number is what a payment and a reminder refer to,"
                + " and another one may be another invoice"),

        /**
         * The page writes the invoice number in another notation: with a part more or less at
         * one end, or with the year in front spelled otherwise
         * ({@link AnswerRules#sameNumber}).
         */
        INVOICE_NUMBER_NOTATION(Weight.REMARK, "it is the same number in another notation, and"
                + " a payment that names either of them finds the invoice"),

        /**
         * A date or a VAT rate is not on the page: the invoice date, the delivery date, a day
         * of the invoicing period, the due date, also where it ends a cash discount.
         */
        DATE_OR_RATE(Weight.REMARK, "a date or a rate that differs changes neither whom nor"
                + " how much is paid"),

        /**
         * The account of the data is on the page, and the page names others beside it, in
         * the same country or in another.
         */
        ACCOUNT_BESIDE(Weight.NOTHING, "a supplier may have accounts in several countries,"
                + " and the one of the data is there");

        private final Weight weight;
        private final String reason;

        PageRow(Weight weight, String reason) {
            this.weight = weight;
            this.reason = reason;
        }

        /**
         * Returns how much the row weighs.
         *
         * @return the weight
         */
        public Weight weight() {
            return weight;
        }

        /**
         * Returns why the row weighs what it does, in one line.
         *
         * @return the reason, in English
         */
        public String reason() {
            return reason;
        }
    }

    /**
     * Returns the row of the table a value of the page check falls in.
     *
     * @param value  the value
     * @param values every value of the same check, for the accounts the page names
     * @return the row, empty for a value that was found without another account beside it,
     *         or that was not compared
     */
    public static Optional<PageRow> row(PageCheck value, List<PageCheck> values) {
        PageCheck.Status status = value.status();
        if (value.kind() == PageCheck.Kind.IBAN) {
            if (status == PageCheck.Status.FOUND) {
                return value.otherIbans().isEmpty() ? Optional.empty()
                        : Optional.of(PageRow.ACCOUNT_BESIDE);
            }
            if (status != PageCheck.Status.MISSING) {
                return Optional.empty();
            }
            Set<String> page = pageAccounts(values);
            String country = country(value.value());
            boolean abroad = !page.isEmpty()
                    && page.stream().noneMatch(account -> country(account).equals(country));
            return Optional.of(abroad ? PageRow.ACCOUNT_ABROAD : PageRow.ACCOUNT_OTHER);
        }
        if (status != PageCheck.Status.MISSING) {
            return Optional.empty();
        }
        return Optional.of(switch (value.kind()) {
            case NET_TOTAL, GROSS_TOTAL, AMOUNT_DUE, VAT_TOTAL, VAT_AMOUNT -> PageRow.AMOUNT;
            case INVOICE_NUMBER -> value.onPage().stream().map(PageReading::value)
                    .anyMatch(shown -> sameNumber(value.value(), shown))
                    ? PageRow.INVOICE_NUMBER_NOTATION : PageRow.INVOICE_NUMBER;
            case INVOICE_DATE, DELIVERY_DATE, PERIOD_START, PERIOD_END, DUE_DATE, VAT_RATE ->
                    PageRow.DATE_OR_RATE;
            case IBAN -> throw new IllegalStateException("an account is weighed above");
        });
    }

    /**
     * Tells whether two invoice numbers are one number in two notations. Either the longer one
     * is the shorter one with a part more at one end, set off by a separator or by a change
     * between letters and digits: {@code 4711} and {@code 4711/26}, {@code RE-4711} and
     * {@code 4711}. Or they carry the same letters, end in the same five digits or more, and
     * the digits of the shorter one stand in the longer one in their order: {@code 2026-40815}
     * and {@code 2640815}. Two numbers of the same length are never one number.
     *
     * @param one   a number
     * @param other another one
     * @return whether a person would take them for the same number
     */
    public static boolean sameNumber(String one, String other) {
        String a = one.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        String b = other.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        String longer = a.length() >= b.length() ? a : b;
        String shorter = a.length() >= b.length() ? b : a;
        String many = longer.replaceAll("\\D", "");
        String few = shorter.replaceAll("\\D", "");
        // A year alone is the start of every number of that year.
        boolean number = few.length() >= 4 && !few.matches("(19|20)\\d\\d");
        if (number && longer.length() > shorter.length()) {
            int cut = longer.length() - shorter.length();
            if (longer.startsWith(shorter) && apart(longer, shorter.length())
                    || longer.endsWith(shorter) && apart(longer, cut)) {
                return true;
            }
        }
        if (few.length() > many.length()) {
            String swap = few;
            few = many;
            many = swap;
        }
        if (few.length() == many.length() || !letters(a).equals(letters(b))) {
            return false;
        }
        int tail = 0;
        while (tail < few.length() && few.charAt(few.length() - 1 - tail)
                == many.charAt(many.length() - 1 - tail)) {
            tail++;
        }
        int at = 0;
        for (int i = 0; i < many.length() && at < few.length(); i++) {
            if (many.charAt(i) == few.charAt(at)) {
                at++;
            }
        }
        return tail >= 5 && at == few.length();
    }

    /** Tells whether a part of a number ends before a character, and another one begins. */
    private static boolean apart(String number, int at) {
        char before = number.charAt(at - 1);
        char after = number.charAt(at);
        return !Character.isLetterOrDigit(before) || !Character.isLetterOrDigit(after)
                || Character.isDigit(before) != Character.isDigit(after);
    }

    /** The letters of a number, in their order. */
    private static String letters(String number) {
        return number.codePoints().filter(Character::isLetter).collect(StringBuilder::new,
                StringBuilder::appendCodePoint, StringBuilder::append).toString();
    }

    /**
     * Returns the accounts the pages name: those of the data that were found and the other
     * ones, each once, in that order.
     *
     * @param values every value of one check
     * @return the accounts, as the data or the page writes them
     */
    public static Set<String> pageAccounts(List<PageCheck> values) {
        Set<String> accounts = new LinkedHashSet<>();
        for (PageCheck value : values) {
            if (value.kind() == PageCheck.Kind.IBAN && value.status() == PageCheck.Status.FOUND) {
                accounts.add(value.value());
            }
        }
        for (PageCheck value : values) {
            accounts.addAll(value.otherIbans());
        }
        return accounts;
    }

    /**
     * Returns the country of an account: the first two letters of its IBAN, in capitals.
     *
     * @param iban the IBAN, as the data or the page writes it
     * @return the two letters, or the text as it is where it has no two
     */
    public static String country(String iban) {
        String compact = iban.replaceAll("\\s", "");
        return (compact.length() < 2 ? compact : compact.substring(0, 2))
                .toUpperCase(Locale.ROOT);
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
     * @param alerts         the points of an account the pages name in another country
     *                       ({@link PageRow#ACCOUNT_ABROAD})
     * @param accounts       the points of another account on the pages
     * @param pageValues     the points of values of the data missing on the pages
     * @param remarks        the remarks: dates and rates that differ between page and data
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
                        List<AnswerPoint> alerts,
                        List<AnswerPoint> accounts,
                        List<AnswerPoint> pageValues,
                        List<AnswerPoint> remarks,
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
         * @param alerts       the points of an account in another country
         * @param accounts     the points of another account
         * @param pageValues   the points of missing values
         * @param remarks      the remarks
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
            alerts = List.copyOf(alerts);
            accounts = List.copyOf(accounts);
            pageValues = List.copyOf(pageValues);
            remarks = List.copyOf(remarks);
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
                    List.of(), List.of(), List.of(), List.of(), Optional.empty(), List.of(),
                    List.of(), Optional.empty(), List.of());
        }
    }

    /**
     * What the rules came to.
     *
     * @param kind    the kind
     * @param points  the points, money first ({@link PointOrder})
     * @param remarks the remarks, in the order of the page check
     * @param details the keys of the details, or finished sentences, in order
     */
    public record Derived(AnswerKind kind, List<AnswerPoint> points, List<AnswerPoint> remarks,
                          List<String> details) {

        /**
         * Copies the lists.
         *
         * @param kind    the kind
         * @param points  the points
         * @param remarks the remarks
         * @param details the details
         */
        public Derived {
            Objects.requireNonNull(kind, "kind");
            points = List.copyOf(points);
            remarks = List.copyOf(remarks);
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
            return new Derived(AnswerKind.NO_INVOICE, List.of(), List.of(),
                    List.of("detail.no-invoice." + facts.noInvoice().orElseThrow().token()));
        }
        List<String> details = new ArrayList<>();
        List<AnswerPoint> points = new ArrayList<>(facts.alerts());
        points.addAll(facts.accounts());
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
        if (!facts.alerts().isEmpty()) {
            // An account in another country: nobody pays before the supplier confirmed it, and
            // no text goes to the supplier, whose address may be the forger's.
            kind = AnswerKind.DO_NOT_PAY;
        } else if (correction) {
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
        return new Derived(kind, points, facts.remarks(), details);
    }
}

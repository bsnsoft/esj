package de.bsnsoft.esj.pdf;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Finds the payment periods a page names in days, and which of them grant a cash discount.
 *
 * <p>A due date is rarely printed as a date. A page says "zahlbar innerhalb von 30 Tagen", or
 * "10 Tage 2 % Skonto, 30 Tage netto", and the due date of the XML is the invoice date and so
 * many days. This class reads such statements, and nothing else: a number of days that
 * stands in a clause about something else, a period for complaints or a right of
 * withdrawal, is no payment period and is not counted.
 *
 * <p>The text is cut into clauses at punctuation, at the end of a line and at a wide gap. A
 * clause is about payment where it has a word of {@link #PAYMENT}; it is neutral where it has
 * only numbers, days, percent signs and the small words of {@link #FILLER}, as in
 * "30 Tage netto" on a line of its own; any other word makes it a clause about something
 * else. A statement is a run of clauses about payment and neutral ones with at least one of
 * the first, so a clause about something else ends it. One word of {@link #OTHER_MATTER}
 * makes a clause one about something else, whatever words of payment it has beside.
 *
 * <p>The work grows with the length of the text and with nothing else.
 */
final class PageTerms {

    /**
     * The beginnings of the words that make a clause one about payment, in small letters and
     * with umlauts as plain vowels: Zahlung, zahlbar, Zahlungsziel, Skonto, netto, fällig,
     * payment, payable. The words of {@link #EXACT_PAYMENT} count only as a whole.
     */
    static final Set<String> PAYMENT = Set.of("zahl", "bezahl", "netto", "skonto", "fallig",
            "faellig", "abzug", "payment", "payable", "discount");

    /** Words about payment that are the beginning of others too often: net, due, pay. */
    static final Set<String> EXACT_PAYMENT = Set.of("net", "due", "pay", "paid", "abzgl");

    /**
     * The beginnings of words that make a clause one about something other than payment,
     * however much it speaks of it: complaints, withdrawal, return, warranty, delivery.
     */
    static final Set<String> OTHER_MATTER = Set.of("reklamation", "beanstand", "mangel",
            "mange", "ruge", "widerruf", "ruckgabe", "rueckgabe", "umtausch", "garantie",
            "gewahrleist", "gewaehrleist", "liefer", "kundig", "kuendig", "storn", "complain",
            "claim", "return", "withdraw", "warrant", "guarantee", "deliver", "cancel",
            "refund", "ruckerstatt", "rueckerstatt");

    /** Words that name a day, after the number of them. {@code T} counts with its dot. */
    static final Set<String> DAY = Set.of("tag", "tage", "tagen", "kalendertag",
            "kalendertage", "kalendertagen", "day", "days");

    /** A word that may stand between the number and the day: 30 calendar days. */
    static final Set<String> CALENDAR = Set.of("calendar");

    /** Words that make a period one without a discount: netto, net. */
    static final Set<String> NET = Set.of("netto", "net");

    /** Words that deny the discount word behind them: ohne Abzug, no discount, kein Skonto. */
    static final Set<String> NEGATION = Set.of("ohne", "without", "no", "kein", "keine",
            "keinen");

    /** The words a negation denies, as beginnings: ohne Abzug, without deduction. */
    static final Set<String> DEDUCTION = Set.of("abzug", "skonto", "discount", "deduction");

    /** The beginnings of words that grant a discount. A percent sign does as well. */
    static final Set<String> DISCOUNT = Set.of("skonto", "discount");

    /** Words that set apart what stands before them from what stands after them. */
    static final Set<String> DIVIDER = Set.of("oder", "or", "bzw", "und", "and", "sonst",
            "otherwise", "else");

    /** Small words that stand in a neutral clause and do not make it one about else. */
    static final Set<String> FILLER = Set.of("innerhalb", "binnen", "von", "vom", "nach",
            "ab", "bis", "zum", "zur", "zu", "in", "im", "bei", "mit", "rein", "kasse", "ohne",
            "within", "of", "after", "from", "the", "a", "at", "with", "if", "by", "eur",
            "euro", "usd", "chf", "gbp", "abzuglich", "abzueglich", "zzgl", "ca", "t");

    /**
     * What one character of the text may take while it is read here, at most: a token with
     * its word, its place in a statement and its mark.
     */
    private static final long CHARACTER_BYTES = 120;

    /** The most digits of a number of days. */
    private static final int MOST_DIGITS = 3;

    private PageTerms() {
    }

    /**
     * One payment period a page names.
     *
     * @param days     how many days it has
     * @param discount whether it grants a cash discount and no statement beside it says it is
     *                 net
     * @param from     where its number begins in the text
     * @param to       where its last character is
     */
    record Period(int days, boolean discount, int from, int to) {
    }

    /**
     * One statement about payment.
     *
     * @param periods the periods it names, in the order of the text
     */
    record Statement(List<Period> periods) {

        /** Returns the longest period it grants without a discount, {@code 0} for none. */
        int longestNet() {
            Period longest = longestNetPeriod();
            return longest == null ? 0 : longest.days();
        }

        /** Returns the longest period it grants without a discount, {@code null} for none. */
        Period longestNetPeriod() {
            Period longest = null;
            for (Period period : periods) {
                if (!period.discount() && (longest == null || period.days() > longest.days())) {
                    longest = period;
                }
            }
            return longest;
        }
    }

    /** What a token is. */
    private enum Type { WORD, NUMBER, PERCENT, BOUNDARY }

    /**
     * One token: a word in small letters, a number, a percent sign, or the end of a clause.
     */
    private record Token(Type type, String text, int from, int to) {
    }

    /** What a clause is about. */
    private enum Matter { PAYMENT, NEUTRAL, OTHER }

    /**
     * Returns the statements about payment of a text that name at least one period.
     *
     * @param text   the characters of a page, in one of their orders
     * @param budget the budget of the check
     * @return the statements, in the order of the text
     */
    static List<Statement> statements(PageText text, PageBudget budget) {
        budget.room(text.length() * CHARACTER_BYTES);
        List<Token> tokens = tokens(text, budget);
        List<Statement> statements = new ArrayList<>();
        List<Token> run = new ArrayList<>();
        boolean payment = false;
        int clause = 0;
        for (int i = 0; i <= tokens.size(); i++) {
            budget.step();
            boolean end = i == tokens.size() || tokens.get(i).type() == Type.BOUNDARY;
            if (!end) {
                continue;
            }
            Matter matter = matter(tokens.subList(clause, i));
            if (matter == Matter.OTHER) {
                statement(run, payment, statements, budget);
                run.clear();
                payment = false;
            } else if (i > clause) {
                payment |= matter == Matter.PAYMENT;
                run.addAll(tokens.subList(clause, i));
                if (i < tokens.size()) {
                    run.add(tokens.get(i));
                }
            }
            clause = i + 1;
        }
        statement(run, payment, statements, budget);
        return statements;
    }

    /** Cuts the text into tokens. */
    private static List<Token> tokens(PageText text, PageBudget budget) {
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            budget.step();
            int c = text.at(i);
            byte gap = text.gap(i);
            if (i > 0 && gap >= PageText.WIDE) {
                tokens.add(new Token(Type.BOUNDARY, "", i, i));
            }
            if (Character.isLetter(c)) {
                int end = i + 1;
                while (end < text.length() && Character.isLetter(text.at(end))
                        && text.gap(end) == PageText.NONE) {
                    end++;
                }
                String word = word(text, i, end);
                if ("t".equals(word) && text.at(end) == '.' && text.gap(end) == PageText.NONE
                        && end < text.length()) {
                    // The abbreviation of Tage: its dot ends no clause.
                    tokens.add(new Token(Type.WORD, "tage", i, end));
                    i = end + 1;
                } else {
                    tokens.add(new Token(Type.WORD, word, i, end - 1));
                    i = end;
                }
            } else if (text.digit(i)) {
                int end = i + 1;
                while (end < text.length() && text.digit(end) && text.gap(end) == PageText.NONE) {
                    end++;
                }
                // A decimal sign with digits behind it makes an amount, no number of days.
                boolean decimal = (text.at(end) == ',' || text.at(end) == '.')
                        && text.gap(end) == PageText.NONE && text.digit(end + 1)
                        && text.gap(end + 1) == PageText.NONE;
                boolean joined = i > 0 && gap == PageText.NONE
                        && (text.at(i - 1) == ',' || text.at(i - 1) == '.');
                tokens.add(new Token(Type.NUMBER, decimal || joined || end - i > MOST_DIGITS
                        ? "" : run(text, i, end), i, end - 1));
                i = end;
                while (decimal && i < text.length()
                        && (text.digit(i) || text.at(i) == ',' || text.at(i) == '.')
                        && text.gap(i) == PageText.NONE) {
                    i++;
                }
            } else {
                if (c == '%') {
                    tokens.add(new Token(Type.PERCENT, "%", i, i));
                } else if (c == ',' || c == ';' || c == ':' || c == '.' || c == '!'
                        || c == '?' || c == '(' || c == ')' || c == '|') {
                    tokens.add(new Token(Type.BOUNDARY, "", i, i));
                }
                i++;
            }
        }
        return tokens;
    }

    /** Tells what a clause is about. */
    private static Matter matter(List<Token> clause) {
        Matter matter = Matter.NEUTRAL;
        for (Token token : clause) {
            if (token.type() != Type.WORD) {
                continue;
            }
            String word = token.text();
            if (begins(word, OTHER_MATTER)) {
                return Matter.OTHER;
            }
            if (begins(word, PAYMENT) || EXACT_PAYMENT.contains(word)) {
                matter = Matter.PAYMENT;
            } else if (matter == Matter.NEUTRAL && !DAY.contains(word)
                    && !CALENDAR.contains(word) && !FILLER.contains(word)
                    && !DIVIDER.contains(word) && !NEGATION.contains(word)) {
                matter = null;
            }
        }
        return matter == null ? Matter.OTHER : matter;
    }

    /**
     * Reads the periods of a run of clauses and the markers beside them, and adds the
     * statement where the run is about payment and names a period.
     */
    private static void statement(List<Token> run, boolean payment, List<Statement> into,
                                  PageBudget budget) {
        if (!payment || run.isEmpty()) {
            return;
        }
        List<int[]> periods = new ArrayList<>();
        // Per token: 1 for a discount, 2 for net, 3 for a divider, 0 for anything else.
        int[] marks = new int[run.size()];
        for (int i = 0; i < run.size(); i++) {
            budget.step();
            Token token = run.get(i);
            String word = token.text();
            if (token.type() == Type.NUMBER && !word.isEmpty()) {
                int day = i + 1;
                if (day < run.size() && CALENDAR.contains(run.get(day).text())) {
                    day++;
                }
                boolean days = day < run.size() && run.get(day).type() == Type.WORD
                        && DAY.contains(run.get(day).text());
                boolean net = !days && i > 0 && NET.contains(run.get(i - 1).text())
                        && (i + 1 == run.size() || run.get(i + 1).type() == Type.BOUNDARY);
                int number = Integer.parseInt(word);
                if ((days || net) && number > 0) {
                    periods.add(new int[] {number, i, days ? day : i, net ? 1 : 0});
                    if (net) {
                        // The word belongs to this period and to no other.
                        marks[i - 1] = -1;
                    }
                    i = days ? day : i;
                }
            } else if (token.type() == Type.PERCENT) {
                marks[i] = marks[i] == 0 ? 1 : marks[i];
            } else if (token.type() == Type.BOUNDARY || DIVIDER.contains(word)) {
                marks[i] = 3;
            } else if (NEGATION.contains(word) && i + 1 < run.size()
                    && begins(run.get(i + 1).text(), DEDUCTION)) {
                marks[i] = 2;
                marks[i + 1] = -1;
            } else if (marks[i] == 0 && NET.contains(word)) {
                marks[i] = 2;
            } else if (marks[i] == 0 && begins(word, DISCOUNT)) {
                marks[i] = 1;
            }
        }
        if (periods.isEmpty()) {
            return;
        }
        boolean[] discount = new boolean[periods.size()];
        boolean[] net = new boolean[periods.size()];
        for (int p = 0; p < periods.size(); p++) {
            net[p] = periods.get(p)[3] == 1;
        }
        int next = 0;
        for (int i = 0; i < run.size(); i++) {
            while (next < periods.size() && periods.get(next)[1] <= i) {
                next++;
            }
            if (marks[i] != 1 && marks[i] != 2) {
                continue;
            }
            int left = next - 1;
            int right = next < periods.size() ? next : -1;
            int owner = owner(marks, periods, left, right, i);
            if (owner >= 0) {
                if (marks[i] == 1) {
                    discount[owner] = true;
                } else {
                    net[owner] = true;
                }
            }
        }
        List<Period> found = new ArrayList<>(periods.size());
        for (int p = 0; p < periods.size(); p++) {
            int[] period = periods.get(p);
            found.add(new Period(period[0], discount[p] && !net[p], run.get(period[1]).from(),
                    run.get(period[2]).to()));
        }
        into.add(new Statement(List.copyOf(found)));
    }

    /**
     * Returns which period a marker belongs to: the one on the side that no divider sets
     * apart from it, and where both or neither are set apart, the one before it, because a
     * page writes "10 Tage 2 %" more often than the other way round.
     */
    private static int owner(int[] marks, List<int[]> periods, int left, int right,
                             int marker) {
        if (left < 0) {
            return right;
        }
        if (right < 0) {
            return left;
        }
        boolean leftApart = divided(marks, periods.get(left)[2] + 1, marker);
        boolean rightApart = divided(marks, marker + 1, periods.get(right)[1]);
        return leftApart && !rightApart ? right : left;
    }

    private static boolean divided(int[] marks, int from, int to) {
        for (int i = from; i < to; i++) {
            if (marks[i] == 3) {
                return true;
            }
        }
        return false;
    }

    private static boolean begins(String word, Set<String> beginnings) {
        for (String beginning : beginnings) {
            if (word.startsWith(beginning)) {
                return true;
            }
        }
        return false;
    }

    /** Returns a word in small letters, with an umlaut as its plain vowel. */
    private static String word(PageText text, int from, int to) {
        StringBuilder word = new StringBuilder(to - from);
        for (int i = from; i < to && word.length() < 40; i++) {
            int c = Character.toLowerCase(text.at(i));
            word.appendCodePoint(switch (c) {
                case '\u00E4' -> 'a';
                case '\u00F6' -> 'o';
                case '\u00FC' -> 'u';
                case '\u00DF' -> 's';
                default -> c;
            });
        }
        return word.toString();
    }

    private static String run(PageText text, int from, int to) {
        StringBuilder digits = new StringBuilder(to - from);
        for (int i = from; i < to; i++) {
            digits.append((char) text.at(i));
        }
        return digits.toString();
    }
}

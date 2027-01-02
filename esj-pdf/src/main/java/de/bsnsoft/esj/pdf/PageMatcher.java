package de.bsnsoft.esj.pdf;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Looks for the values of an invoice in the text of a page.
 *
 * <p>The values are known, so nothing is read off the page: no amount is taken from it, no
 * label is looked for, and no guess is made at what a number means. Every number, date and
 * account of the page is asked one question, whether it is a way to write one of the values.
 * There are two exceptions. Another account number is looked for, because an invoice whose page
 * names another account than its XML is the case this check exists for. And a date is asked
 * whether it is any date of the years around the invoice date: a page that shows no time of
 * supply and no other date than those of the invoice says nothing about the time of supply,
 * and one that shows another date may name another one.
 *
 * <p>A page is gone through a few times, each time from its first character to its last, so
 * the work grows with the length of the page and with nothing else.
 */
final class PageMatcher {

    /** The longest number that is taken for an amount. */
    private static final int LONGEST_AMOUNT = 24;

    /** The longest text that is quoted from a page, with its spaces. */
    private static final int LONGEST_QUOTE = 160;

    /** The most boxes of one place: an account number with a box for every digit has 34. */
    private static final int MOST_BOXES = 40;

    /** The length of a block of an account number, and where its country code ends. */
    private static final int BLOCK = 4;
    private static final int COUNTRY = 2;

    /** How far a word that stands right before an account number is looked at. */
    private static final int LONGEST_WORD = 20;

    /** How many digits the longest number of an article has. */
    private static final int LONGEST_GTIN = 14;

    /**
     * The countries whose VAT number has ten digits, so that it is as long as three blocks of
     * an account number, and that length.
     */
    private static final Set<String> TEN_DIGITS = Set.of("BE", "BG", "CZ", "PL", "RO", "SK",
            "TR");
    private static final int VAT_NUMBER = 12;

    /** How many words may stand between the day and the year of a date. */
    private static final int MOST_WORDS = 4;

    /** The signs of a currency, and the words for it, apart from its code. */
    private static final Map<String, String> SIGNS = Map.ofEntries(
            Map.entry("EUR", "\u20AC"), Map.entry("USD", "$"), Map.entry("GBP", "\u00A3"),
            Map.entry("JPY", "\u00A5"), Map.entry("CNY", "\u00A5"), Map.entry("CAD", "$"),
            Map.entry("AUD", "$"), Map.entry("NZD", "$"), Map.entry("TRY", "\u20BA"),
            Map.entry("INR", "\u20B9"), Map.entry("UAH", "\u20B4"));
    private static final Map<String, Set<String>> WORDS = Map.ofEntries(
            Map.entry("EUR", Set.of("euro", "euros")),
            Map.entry("USD", Set.of("dollar", "dollars", "us")),
            Map.entry("GBP", Set.of("pound", "pounds")),
            Map.entry("CHF", Set.of("fr", "sfr", "franken", "francs")),
            Map.entry("PLN", Set.of("z\u0142", "zl")), Map.entry("CZK", Set.of("k\u010D")),
            Map.entry("SEK", Set.of("kr")), Map.entry("NOK", Set.of("kr")),
            Map.entry("DKK", Set.of("kr")), Map.entry("HUF", Set.of("ft")),
            Map.entry("RON", Set.of("lei")), Map.entry("ISK", Set.of("kr")));

    /** The currencies whose smallest unit is a thousandth. */
    private static final Set<String> THOUSANDTHS =
            Set.of("BHD", "IQD", "JOD", "KWD", "LYD", "OMR", "TND");

    /** The codes and the names of currencies that are known here, in small letters. */
    private static final Set<String> CURRENCIES = currencies();

    private static final Map<String, Integer> MONTHS = months();

    /**
     * How many years before and after the invoice date a date of the page may lie, to count
     * as one: a phone number or the number of an article is seldom a valid date of them.
     */
    private static final int YEARS_AROUND = 2;

    /** The words between the two days of a range. */
    private static final Set<String> RANGE_WORDS = Set.of("bis", "to", "until", "till");

    private final List<PageValue> all;
    private final List<PageValue> ibans = new ArrayList<>();
    /** The accounts of the invoice, those that are no IBAN included. */
    private final List<PageValue> accounts;
    private final List<PageValue> numbers = new ArrayList<>();
    private final List<PageValue> dates = new ArrayList<>();
    /** The due dates that may stand on a page as a number of days. */
    private final List<PageValue> dues = new ArrayList<>();
    /** The delivery dates and the days of the invoicing period: the time of the supply. */
    private final List<PageValue> supplies = new ArrayList<>();
    /** The delivery dates, which may lie in a range of dates the pages print. */
    private final List<PageValue> deliveries = new ArrayList<>();
    private final Map<String, List<PageValue>> amounts = new HashMap<>();
    private final Map<String, List<PageValue>> rates = new HashMap<>();
    private final Set<String> knownIbans;
    private final String currency;
    private final int maxOccurrences;
    private final PageBudget budget;
    /** Every date the invoice states; a date of the page that is one of them is no other. */
    private final Set<LocalDate> known;
    /** The year of the invoice date, {@code 0} where there is none to count from. */
    private final int issued;
    /** The invoicing period of the XML, which is no range a delivery date lies in. */
    private LocalDate periodStart;
    private LocalDate periodEnd;
    /** What a date of the page may mean, and what the end of a range may. */
    private final Reading reading = new Reading();
    private final Reading ending = new Reading();
    /** Whether the pages show a complete date that belongs to no value of the invoice. */
    private boolean otherDate;

    private PageGlyphs glyphs;
    private int page;
    private boolean visible;
    private int unreadable;
    private boolean mixed;
    /** Where the account number ends that the characters being looked at belong to. */
    private int accountEnd;

    PageMatcher(PageValue.All values, int maxOccurrences, PageBudget budget) {
        this.all = values.values();
        this.knownIbans = values.knownIbans();
        this.currency = values.currency();
        this.maxOccurrences = maxOccurrences;
        this.budget = budget;
        this.accounts = all.stream().filter(value -> value.kind() == PageCheck.Kind.IBAN)
                .toList();
        this.known = values.dates();
        List<LocalDate> invoiceDates = all.stream()
                .filter(value -> value.kind() == PageCheck.Kind.INVOICE_DATE
                        && value.date() != null)
                .map(PageValue::date).toList();
        this.issued = invoiceDates.size() == 1 ? invoiceDates.get(0).getYear() : 0;
        for (PageValue value : all) {
            if (value.isSupply() && value.isComparable()) {
                supplies.add(value);
                if (value.kind() == PageCheck.Kind.DELIVERY_DATE) {
                    deliveries.add(value);
                } else if (value.kind() == PageCheck.Kind.PERIOD_START) {
                    periodStart = value.date();
                } else {
                    periodEnd = value.date();
                }
            }
        }
        if (issued == 0) {
            // No year to tell a date from a number: what is not on a page stays missing.
            supplies.forEach(PageValue::otherDate);
            otherDate = true;
        }
        for (PageValue value : all) {
            if (!value.isComparable()) {
                continue;
            }
            switch (value.kind()) {
                case IBAN -> ibans.add(value);
                case INVOICE_NUMBER -> numbers.add(value);
                case INVOICE_DATE, DELIVERY_DATE, PERIOD_START, PERIOD_END -> dates.add(value);
                case DUE_DATE -> {
                    if (!value.isInvoiceDay()) {
                        dates.add(value);
                    }
                    if (value.days() > 0) {
                        dues.add(value);
                    }
                }
                case VAT_RATE -> rates.computeIfAbsent(plain(value.amount()),
                        key -> new ArrayList<>()).add(value);
                default -> amounts.computeIfAbsent(plain(value.amount()),
                        key -> new ArrayList<>()).add(value);
            }
        }
    }

    private static String plain(BigDecimal amount) {
        return amount.toPlainString();
    }

    /**
     * Looks for every value on one page. A page that is looked at a second time, because
     * the first was stopped, does not count what it carries twice.
     *
     * @param read   the glyphs of the page
     * @param number the number of the page, counted from one
     * @return whether all text of the page was looked at
     */
    boolean compare(PageGlyphs read, int number) {
        glyphs = read;
        if (page != number) {
            page = number;
            all.forEach(PageValue::nextPage);
        }
        visible = true;
        PageText row = PageText.drawn(read, true, budget);
        PageText.Unreadable blind = row.unreadable(read);
        unreadable = Math.max(unreadable, blind.longest());
        mixed |= blind.mixed();
        scan(row);
        terms(row);
        boolean complete = !row.cut();
        row = PageText.read(read, budget);
        scan(row);
        terms(row);
        labels(row);
        complete &= !row.cut();
        visible = false;
        scan(PageText.drawn(read, false, budget));
        return complete;
    }

    /** Tells whether a value may stand in text whose fonts do not say what they draw. */
    boolean mayHide(PageValue value) {
        return mixed || unreadable >= value.shortest();
    }

    private void scan(PageText text) {
        accountEnd = 0;
        for (int i = 0; i < text.length(); i++) {
            budget.step();
            boolean apart = text.gap(i) != PageText.NONE;
            account(text, i);
            if (i < accountEnd) {
                // The digits of an account number are no amount and no date.
                for (PageValue value : numbers) {
                    invoiceNumber(text, i, value);
                }
                continue;
            }
            if (text.digit(i) && (apart || !text.digit(i - 1))) {
                number(text, i);
                dates(text, i);
                others(text, i);
            } else if (Character.isLetter(text.at(i))
                    && (apart || !Character.isLetter(text.at(i - 1)))) {
                dates(text, i);
                others(text, i);
            }
            for (PageValue value : numbers) {
                invoiceNumber(text, i, value);
            }
        }
    }

    // ---- account numbers -----------------------------------------------------------------

    /**
     * Compares the account numbers, and looks for others. For the one of the invoice white
     * space does not count at all: a bank prints blocks of four, a form one digit to a box, a
     * narrow column two lines.
     */
    private void account(PageText text, int from) {
        int first = capital(text.at(from));
        int second = capital(text.at(from + 1));
        if (first < 'A' || first > 'Z' || second < 'A' || second > 'Z'
                || !text.digit(from + 2) || !text.digit(from + 3)) {
            return;
        }
        for (PageValue value : ibans) {
            int end = spelled(text, from, value.iban());
            if (end > 0) {
                accountEnd = Math.max(accountEnd, end);
                found(value, text, from, end - 1);
                named(value.iban());
            }
        }
        Ibans.Form form = Ibans.form(first, second);
        String other = form == null ? null : other(text, from, form);
        if (other != null) {
            if (knownIbans.contains(other)) {
                named(other);
            } else if (visible) {
                accounts.forEach(value -> value.other(other));
            }
        }
    }

    /** Tells the other accounts of the invoice that the page names this one. */
    private void named(String iban) {
        if (visible) {
            ibans.forEach(value -> value.sibling(iban));
        }
    }

    /**
     * Returns where an account number that begins here ends, {@code 0} where another one
     * does. A digit right behind it is one more digit of a longer number; a letter belongs to
     * the next word, as in {@code ...99BIC}.
     */
    private static int spelled(PageText text, int from, String iban) {
        int at = from;
        for (int i = 0; i < iban.length(); i++, at++) {
            if (beginsBlock(i) && isJoint(text.at(at))) {
                at++;
            }
            if (capital(text.at(at)) != iban.charAt(i)) {
                return 0;
            }
        }
        return isMore(text, at) ? 0 : at;
    }

    /**
     * Returns the account number that begins here, whichever it is, {@code null} for none.
     *
     * <p>Nobody knows it, so what stands here has to look like one in every respect: the
     * letters and digits its country puts at each place, the check digits, and gaps where
     * people leave them. A VAT number and the digits of the next column are as long as an
     * account now and then, and one in ninety-seven of them would check.
     */
    private String other(PageText text, int from, Ibans.Form form) {
        int before = from;
        while (from - before <= LONGEST_WORD && !text.apart(before)
                && text.letterOrDigit(before - 1)) {
            before--;
            if (text.digit(before)) {
                // The end of a code of letters and digits, and no word such as "Konto".
                return null;
            }
        }
        boolean glued = before < from;
        int length = form.length();
        StringBuilder number = new StringBuilder(length);
        // At which places there is a gap, as the bits of a number.
        long gaps = 0;
        int small = 0;
        int capitals = 0;
        int at = from;
        for (int i = 0; i < length; i++, at++) {
            int gap = i == 0 ? PageText.NONE : text.gap(at);
            if (beginsBlock(i) && isJoint(text.at(at))) {
                at++;
                gap = Math.max(PageText.NARROW, Math.max(gap, text.gap(at)));
            }
            int c = capital(text.at(at));
            if (!form.fits(i, c) || gap == PageText.BREAK && !beginsBlock(i) && i != COUNTRY) {
                return null;
            }
            gaps |= gap == PageText.NONE ? 0 : 1L << i;
            if (c >= 'A') {
                capitals += c == text.at(at) ? 1 : 0;
                small += c == text.at(at) ? 0 : 1;
            }
            number.append((char) c);
        }
        glued |= goesOn(text, at);
        String other = number.toString();
        if (isMore(text, at) || glued && small > 0 && capitals > 0
                || gaps == 1L << COUNTRY && (glued || small > 0)
                || !isSpaced(other, form, gaps) || !Ibans.valid(other)) {
            return null;
        }
        accountEnd = Math.max(accountEnd, at);
        return other;
    }

    /**
     * Tells whether the gaps of an account number are where people leave them: none, behind
     * each block or some of them, between the parts of the account, or around every sign.
     */
    private static boolean isSpaced(String number, Ibans.Form form, long gaps) {
        int length = form.length();
        if (Long.bitCount(gaps) * 4 >= (length - 1) * 3) {
            return true;
        }
        long outOfBlocks = 0;
        long outOfPlace = 0;
        for (int i = 1; i < length; i++) {
            long gap = gaps & 1L << i;
            outOfBlocks |= beginsBlock(i) ? 0 : gap;
            outOfPlace |= beginsBlock(i) || i == COUNTRY || form.part(i) ? 0 : gap;
        }
        if ((gaps & 1L << BLOCK) != 0) {
            return outOfPlace == 0;
        }
        if (gaps == 1L << COUNTRY) {
            // One long number behind the letters: a shorter one is that of an article, behind
            // the word "No".
            return length - COUNTRY > LONGEST_GTIN;
        }
        return outOfBlocks == 0 && ((gaps & 1L << VAT_NUMBER) == 0
                || !TEN_DIGITS.contains(number.substring(0, COUNTRY)));
    }

    /** Tells whether a letter or a digit follows without any space. */
    private static boolean goesOn(PageText text, int next) {
        return text.gap(next) == PageText.NONE && text.letterOrDigit(next);
    }

    /** Tells whether a digit follows without any space, so that the number goes on. */
    private static boolean isMore(PageText text, int next) {
        return text.digit(next) && text.gap(next) == PageText.NONE;
    }

    /** Tells whether a block of four begins at a place of an account number. */
    private static boolean beginsBlock(int place) {
        return place > 0 && place % BLOCK == 0;
    }

    /** Tells whether a sign may stand between two blocks of an account number. */
    private static boolean isJoint(int c) {
        return c == '-' || c == '.' || c == '/' || c == '_' || c == '\u00B7'
                || c == GlyphText.SOFT_HYPHEN;
    }

    private static int capital(int c) {
        return c >= 'a' && c <= 'z' ? c - 32 : c;
    }

    // ---- the invoice number --------------------------------------------------------------

    /**
     * Compares the invoice number: every character, in capitals or not, whatever spaces the
     * page puts between them. A number that goes on is another number, and so is one that
     * began earlier, with two exceptions a person makes as well: a short word of letters
     * joined to a number of four digits or more leaves it the same number, as in
     * {@code 4711008/T} and {@code RE-4711008}; and a number of the invoice that carries such
     * a word is the same number without it, where the page says right before it that it is
     * the invoice number. What else is joined to the number may make it another invoice, and
     * the page is reported to name it. The digits of an account number are no invoice
     * number, however alike they are.
     */
    private void invoiceNumber(PageText text, int from, PageValue value) {
        int at = spelledNumber(text, from, value.number());
        if (at < 0) {
            int[] core = value.core();
            if (core != null) {
                coreNumber(text, from, value, core);
            }
            return;
        }
        if (at <= accountEnd) {
            return;
        }
        long before = affix(text, from - 1, from, -1);
        long after = affix(text, at, at, 1);
        if (before == NOT_JOINED && after == NOT_JOINED) {
            found(value, text, from, at - 1);
            return;
        }
        if (before == GLUED || after == GLUED || !value.takesLetters()) {
            return;
        }
        int first = before == NOT_JOINED ? from : (int) (before >>> 1);
        int last = after == NOT_JOINED ? at - 1 : (int) (after >>> 1);
        if ((before == NOT_JOINED || (before & 1) == 0)
                && (after == NOT_JOINED || (after & 1) == 0)) {
            found(value, text, first, last);
        } else {
            named(value, text, first, last);
        }
    }

    /**
     * Compares the invoice number of the invoice without the letters joined to it: the same
     * number, where a word for the invoice number stands right before it.
     */
    private void coreNumber(PageText text, int from, PageValue value, int[] core) {
        int at = spelledNumber(text, from, core);
        if (at < 0 || at <= accountEnd) {
            return;
        }
        long before = affix(text, from - 1, from, -1);
        long after = affix(text, at, at, 1);
        if (before == NOT_JOINED && after == NOT_JOINED) {
            if (labelBefore(text, from, true) == Label.NUMBER) {
                found(value, text, from, at - 1);
            }
        } else if (before != GLUED && after != GLUED) {
            named(value, text, before == NOT_JOINED ? from : (int) (before >>> 1),
                    after == NOT_JOINED ? at - 1 : (int) (after >>> 1));
        }
    }

    /**
     * Returns where the characters of a folded invoice number that begin here end, or
     * {@code -1} where they are not the number.
     */
    private int spelledNumber(PageText text, int from, int[] number) {
        if (Character.toLowerCase(text.at(from)) != number[0]) {
            return -1;
        }
        int at = from;
        for (int i = 0; i < number.length; i++, at++) {
            budget.step();
            if (text.at(at) == GlyphText.SOFT_HYPHEN && number[i] != '-') {
                // One, where a line was broken. A row of them is no way to write a number.
                at++;
            }
            if (i > 0 && text.gap(at) > PageText.NARROW
                    && Character.isLetterOrDigit(number[i - 1])) {
                // A number may be broken behind a hyphen or a slash and nowhere else: two
                // cells of a table side by side are no number.
                return -1;
            }
            if (Character.toLowerCase(text.at(at)) != number[i]
                    && !(number[i] == '-' && text.at(at) == GlyphText.SOFT_HYPHEN)) {
                return -1;
            }
        }
        return at;
    }

    /** Of {@link #affix}: nothing is joined to the number on this side. */
    private static final long NOT_JOINED = -1;

    /** Of {@link #affix}: a letter or a digit follows without any sign between. */
    private static final long GLUED = -2;

    /** The most characters joined to an invoice number that are looked at. */
    private static final int LONGEST_AFFIX = 24;

    /**
     * Tells what is joined to an invoice number on one side: nothing, a letter or a digit
     * right at it, or a sign that joins parts of a number with a word behind it. For the last
     * it returns where the word ends, shifted by one bit, with the lowest bit set where the
     * word is more than a short word of letters: digits, more letters or more parts.
     *
     * @param next where the character beyond the end of the number is
     * @param gap  the position whose gap lies between the two
     * @param step the direction to look in
     */
    private static long affix(PageText text, int next, int gap, int step) {
        if (!joined(text, next, gap, step)) {
            return NOT_JOINED;
        }
        if (text.letterOrDigit(next)) {
            return GLUED;
        }
        int at = next + step;
        int end = next;
        int letters = 0;
        boolean more = false;
        for (int count = 0; at >= 0 && at < text.length() && count < LONGEST_AFFIX;
                count++, at += step) {
            int between = step > 0 ? at : at + 1;
            if (text.gap(between) != PageText.NONE) {
                break;
            }
            int c = text.at(at);
            if (text.letterOrDigit(at)) {
                boolean letter = Character.isLetter(c);
                more |= !letter || c >= 0x80;
                letters += letter ? 1 : 0;
                end = at;
            } else if (PageValue.isJoint(c) && text.letterOrDigit(at + step)
                    && text.gap(step > 0 ? at + 1 : at) == PageText.NONE) {
                more = true;
            } else {
                break;
            }
        }
        if (text.letterOrDigit(at) && text.gap(step > 0 ? at : at + 1) == PageText.NONE) {
            // Longer than is looked at: no short word, and nothing to name.
            return GLUED;
        }
        more |= letters > PageValue.MOST_LETTERS;
        return (long) end << 1 | (more ? 1 : 0);
    }

    /**
     * Notes an invoice number with more joined to it than a short word of letters, which may
     * be another invoice. Only letters, digits and the signs between them are kept; a number
     * that is the invoice number itself is none to name.
     */
    private void named(PageValue value, PageText text, int first, int last) {
        if (!visible || last - first + 1 > 2 * LONGEST_AFFIX + value.number().length) {
            return;
        }
        StringBuilder written = new StringBuilder(last - first + 1);
        for (int i = first; i <= last; i++) {
            int c = text.at(i);
            if (c >= 0x80 || !(text.letterOrDigit(i) || PageValue.isJoint(c))) {
                return;
            }
            written.append((char) c);
        }
        int[] folded = written.toString().toLowerCase(Locale.ROOT).chars().toArray();
        if (java.util.Arrays.equals(folded, value.number())) {
            return;
        }
        PageOccurrence occurrence = occurrence(text, first, last);
        value.reading(new PageReading(written.toString(), occurrence.text(), occurrence.page(),
                occurrence.boxes()));
    }

    /**
     * Tells whether a number goes on past one of its ends: a letter or a digit follows
     * without a space, or a sign that joins the parts of a number and then one. The dot of
     * an abbreviation joins nothing, as in {@code Nr.4711}, and neither does the slash
     * before a date, as in {@code 4711/04.04.2016}.
     *
     * @param next where the character beyond the end is
     * @param gap  the position whose gap lies between the two
     * @param step the direction to look in
     */
    private static boolean joined(PageText text, int next, int gap, int step) {
        if (next < 0 || next >= text.length() || text.gap(gap) != PageText.NONE) {
            return false;
        }
        if (text.letterOrDigit(next)) {
            return true;
        }
        int c = text.at(next);
        int beyond = next + step;
        if (step < 0 && c == '.' && !text.digit(beyond)
                || step > 0 && c == '/' && isDate(text, beyond)) {
            return false;
        }
        return (c == '-' || c == '/' || c == '_' || c == '.')
                && beyond >= 0 && beyond < text.length()
                && text.gap(step > 0 ? beyond : next) == PageText.NONE
                && text.letterOrDigit(beyond);
    }

    /** Tells whether a date in digits begins here, written without a space. */
    private static boolean isDate(PageText text, int from) {
        int at = from;
        int sign = 0;
        int longest = 0;
        for (int part = 0; part < 3; part++) {
            int end = digits(text, at, 4);
            int length = end - at;
            if (length == 0 || length == 3 || text.gap(at) != PageText.NONE
                    || part == 1 && length > 2) {
                return false;
            }
            longest = Math.max(longest, length);
            if (part < 2) {
                if (!isDateSign(text.at(end)) || text.gap(end) != PageText.NONE
                        || part == 1 && text.at(end) != sign) {
                    return false;
                }
                sign = text.at(end);
                end++;
            }
            at = end;
        }
        return (longest == 4 || sign == '.') && !goesOn(text, at);
    }

    // ---- amounts and rates ---------------------------------------------------------------

    /** A number as a page writes it: its digits before the decimal sign and behind it. */
    private record Written(String whole, String decimals, int end) {
    }

    /** Asks of a number of the page whether it is one of the amounts or one of the rates. */
    private void number(PageText text, int from) {
        int before = text.at(from - 1);
        if (text.gap(from) == PageText.NONE && isSign(before) && text.digit(from - 2)
                && text.gap(from - 1) == PageText.NONE) {
            // The number began earlier.
            return;
        }
        int end = dense(text, from);
        if (end - from > LONGEST_AMOUNT) {
            return;
        }
        boolean behind = percent(text, end);
        // A sign before the number is its own only where it is not the one of a number
        // before: "19 % 119,00".
        boolean percent = behind || before == '%' && text.gap(from) <= PageText.NARROW
                && !(text.digit(from - 2) && text.gap(from - 1) <= PageText.NARROW);
        for (Written written : readings(text, from, end)) {
            List<PageValue> rate = rates.get(key(written));
            if (rate != null) {
                for (PageValue value : rate) {
                    if (percent) {
                        found(value, text, from, behind ? end : end - 1);
                    } else if (visible) {
                        value.nearly(PageCheck.Reason.NO_PERCENT_SIGN);
                    }
                }
            }
        }
        if (percent) {
            return;
        }
        List<Written> readings = readings(text, from, end);
        if (from != accountEnd && endsGroups(text, from, end)) {
            // The end of a larger amount, or one of its own right behind a quantity.
            for (Written written : readings) {
                for (PageValue value : amounts.getOrDefault(key(written), List.of())) {
                    if (visible && amountEnd(text, from, written, value) > 0) {
                        value.nearly(PageCheck.Reason.NUMBER_BEFORE);
                    }
                }
            }
            return;
        }
        Written spaced = spaced(text, from, end);
        if (spaced != null) {
            readings = List.of(spaced);
        }
        for (Written written : readings) {
            List<PageValue> amount = amounts.get(key(written));
            if (amount == null) {
                continue;
            }
            for (PageValue value : amount) {
                int to = amountEnd(text, from, written, value);
                if (to > 0) {
                    found(value, text, from, to - 1);
                } else if (visible && mayBeAmount(text, from, written)) {
                    // It may be the amount, and it may be a quantity or a year.
                    value.nearly(PageCheck.Reason.NO_CURRENCY);
                }
            }
        }
    }

    /** Returns the end of a run of digits and the signs between them. */
    private static int dense(PageText text, int from) {
        int end = from + 1;
        while (text.gap(end) == PageText.NONE) {
            if (text.digit(end)) {
                end++;
            } else if (isSign(text.at(end)) && text.digit(end + 1)
                    && text.gap(end + 1) == PageText.NONE) {
                end += 2;
            } else {
                break;
            }
        }
        return end;
    }

    private static boolean isSign(int c) {
        return c == '.' || c == ',' || c == '\'';
    }

    /**
     * Returns what a run of digits and signs may mean. {@code 1.190} is eleven hundred and
     * ninety, or one and nineteen hundredths and a zero; only the value that is looked for
     * decides whether either is of interest.
     */
    private static List<Written> readings(PageText text, int from, int end) {
        StringBuilder digits = new StringBuilder();
        int[] lengths = new int[LONGEST_AMOUNT];
        int[] signs = new int[LONGEST_AMOUNT];
        int groups = 0;
        for (int i = from; i < end; i++) {
            if (text.digit(i)) {
                digits.append((char) text.at(i));
                lengths[groups]++;
            } else {
                signs[groups++] = text.at(i);
            }
        }
        String all = digits.toString();
        if (groups == 0) {
            return List.of(new Written(all, "", end));
        }
        List<Written> readings = new ArrayList<>(2);
        int last = lengths[groups];
        int decimal = signs[groups - 1];
        // The last sign is the decimal sign, and those before it group by three.
        if (decimal != '\'' && grouped(lengths, signs, groups - 1)
                && (groups == 1 || signs[0] != decimal)) {
            readings.add(new Written(all.substring(0, all.length() - last),
                    all.substring(all.length() - last), end));
        }
        // All of them group by three, and there are no decimals.
        if (grouped(lengths, signs, groups)) {
            readings.add(new Written(all, "", end));
        }
        return readings;
    }

    /**
     * Tells whether the first groups are set apart as thousands are, by one and the same
     * sign: groups of three, or groups of two before the last one of three, which is how
     * India writes {@code 1,00,000}.
     */
    private static boolean grouped(int[] lengths, int[] signs, int count) {
        boolean threes = lengths[0] <= 3;
        boolean twos = lengths[0] <= 2;
        for (int i = 1; i <= count; i++) {
            if (signs[i - 1] != signs[0]) {
                return false;
            }
            threes &= lengths[i] == 3;
            twos &= lengths[i] == (i == count ? 3 : 2);
        }
        return count == 0 || threes || twos;
    }

    /**
     * Returns the number that begins here where its thousands are set apart by spaces, and
     * {@code null} where they are not. A space between two numbers looks the same, so it
     * counts only where three digits follow, and never where the gap is a wide one.
     */
    private static Written spaced(PageText text, int from, int end) {
        if (end - from > 3 || !onlyDigits(text, from, end)) {
            return null;
        }
        StringBuilder whole = new StringBuilder(run(text, from, end));
        int at = end;
        boolean any = false;
        while (whole.length() < LONGEST_AMOUNT && text.gap(at) == PageText.NARROW
                && threeDigits(text, at)) {
            int close = dense(text, at);
            whole.append(run(text, at, at + 3));
            any = true;
            if (close == at + 3) {
                at = close;
                continue;
            }
            int sign = text.at(at + 3);
            return sign != '\'' && onlyDigits(text, at + 4, close)
                    ? new Written(whole.toString(), run(text, at + 4, close), close) : null;
        }
        return any ? new Written(whole.toString(), "", at) : null;
    }

    /**
     * Tells whether a number is the end of one whose thousands are set apart by spaces:
     * {@code 119,00} in {@code 1 119,00}.
     */
    private static boolean endsGroups(PageText text, int from, int end) {
        if (text.gap(from) != PageText.NARROW || !text.digit(from - 1)
                || !threeDigits(text, from) || end > from + 3 && text.at(from + 3) == '\'') {
            return false;
        }
        int start = from - 1;
        while (from - start < 4 && text.digit(start - 1) && text.gap(start) == PageText.NONE) {
            start--;
        }
        if (from - start > 3 || text.gap(start) == PageText.NONE
                && text.letterOrDigit(start - 1)) {
            return false;
        }
        // Where what stands before has signs or decimals of its own, or is the end of a code
        // such as R-17, it is something of its own.
        int sign = text.at(start - 1);
        return !(text.gap(start) == PageText.NONE && text.gap(start - 1) == PageText.NONE
                && (isSign(sign) && text.digit(start - 2)
                        || (sign == '-' || sign == '/') && text.letterOrDigit(start - 2)));
    }

    private static boolean threeDigits(PageText text, int at) {
        return text.digit(at) && text.digit(at + 1) && text.gap(at + 1) == PageText.NONE
                && text.digit(at + 2) && text.gap(at + 2) == PageText.NONE
                && !(text.digit(at + 3) && text.gap(at + 3) == PageText.NONE);
    }

    private static boolean onlyDigits(PageText text, int from, int to) {
        for (int i = from; i < to; i++) {
            if (!text.digit(i)) {
                return false;
            }
        }
        return from < to;
    }

    private static String run(PageText text, int from, int to) {
        StringBuilder run = new StringBuilder(to - from);
        for (int i = from; i < to; i++) {
            run.append((char) text.at(i));
        }
        return run.toString();
    }

    /** Returns a number the way the values are held: no zeros it can do without. */
    private static String key(Written written) {
        int first = 0;
        while (first < written.whole().length() - 1 && written.whole().charAt(first) == '0') {
            first++;
        }
        int last = written.decimals().length();
        while (last > 0 && written.decimals().charAt(last - 1) == '0') {
            last--;
        }
        String whole = written.whole().substring(first);
        return last == 0 ? whole : whole + "." + written.decimals().substring(0, last);
    }

    /**
     * Returns where the amount ends, and {@code 0} where the number is not a way to write
     * one. Two decimals make it one, or the dash the Swiss put in their place. Without
     * decimals it may be a quantity, an article number or a year, so the currency has to
     * stand beside it.
     */
    private int amountEnd(PageText text, int from, Written written, PageValue value) {
        int decimals = written.decimals().length();
        if (written.whole().length() > 1 && written.whole().charAt(0) == '0') {
            return 0;
        }
        if (decimals > 0) {
            return decimals == 2 || decimals == 3 && THOUSANDTHS.contains(currency)
                    || decimals > 2 && decimals == value.amount().scale() ? written.end() : 0;
        }
        int next = written.end();
        int sign = text.at(next);
        if ((sign == '.' || sign == ',') && text.gap(next) == PageText.NONE
                && text.at(next + 1) == '-' && text.gap(next + 1) == PageText.NONE) {
            int end = next + 2;
            while (text.at(end) == '-' && text.gap(end) == PageText.NONE) {
                end++;
            }
            return text.digit(end) && text.gap(end) == PageText.NONE ? 0 : end;
        }
        int begin = unsigned(text, from);
        return isCurrency(wordBefore(text, begin)) || isCurrency(wordBehind(text, next))
                ? next : 0;
    }

    /** Returns where a number begins with its sign, if it has one. */
    private static int unsigned(PageText text, int from) {
        return (text.at(from - 1) == '-' || text.at(from - 1) == '+')
                && text.gap(from) <= PageText.NARROW ? from - 1 : from;
    }

    /**
     * Tells whether a whole number that has no currency beside it may be the amount for all
     * that. Digits that are part of a code are not, and neither are those of an amount in
     * another currency.
     */
    private boolean mayBeAmount(PageText text, int from, Written written) {
        return written.decimals().isEmpty() && written.whole().charAt(0) != '0'
                && !joined(text, from - 1, from, -1)
                && !joined(text, written.end(), written.end(), 1)
                && !isAnyCurrency(wordBefore(text, unsigned(text, from)))
                && !isAnyCurrency(wordBehind(text, written.end()));
    }

    /** Returns the word or the currency sign right before a position, in small letters. */
    private static String wordBefore(PageText text, int at) {
        if (at == 0 || text.gap(at) > PageText.NARROW) {
            return "";
        }
        int end = at;
        if (text.at(end - 1) == '.' && text.gap(end - 1) == PageText.NONE) {
            end--;
        }
        int first = end;
        while (first > 0 && end - first < 8 && Character.isLetter(text.at(first - 1))
                && (first == end || text.gap(first) == PageText.NONE)) {
            first--;
        }
        return first == end && isSymbol(text.at(at - 1))
                ? Character.toString(text.at(at - 1)) : lower(text, first, end);
    }

    /** Returns the word or the currency sign right behind a number, in small letters. */
    private static String wordBehind(PageText text, int at) {
        if (at >= text.length() || text.gap(at) > PageText.NARROW) {
            return "";
        }
        if (isSymbol(text.at(at))) {
            return Character.toString(text.at(at));
        }
        int end = at;
        while (end - at < 8 && Character.isLetter(text.at(end))
                && (end == at || text.gap(end) == PageText.NONE)) {
            end++;
        }
        return lower(text, at, end);
    }

    private static boolean isSymbol(int c) {
        return Character.getType(c) == Character.CURRENCY_SYMBOL;
    }

    private static String lower(PageText text, int from, int to) {
        StringBuilder word = new StringBuilder(to - from);
        for (int i = from; i < to; i++) {
            word.appendCodePoint(Character.toLowerCase(text.at(i)));
        }
        return word.toString();
    }

    /** Tells whether a word is the currency of the invoice: its sign, its code, its name. */
    private boolean isCurrency(String word) {
        return !word.isEmpty() && (word.equals(SIGNS.get(currency))
                || word.equalsIgnoreCase(currency)
                || WORDS.getOrDefault(currency, Set.of()).contains(word));
    }

    private static boolean isAnyCurrency(String word) {
        return !word.isEmpty() && (isSymbol(word.codePointAt(0)) || CURRENCIES.contains(word));
    }

    private static boolean percent(PageText text, int at) {
        return text.at(at) == '%' && text.gap(at) <= PageText.NARROW;
    }

    // ---- dates ---------------------------------------------------------------------------

    private void dates(PageText text, int from) {
        for (PageValue value : dates) {
            date(text, from, value);
        }
    }

    /** Asks of what begins here whether it is a way to write the date. */
    private void date(PageText text, int from, PageValue value) {
        LocalDate date = value.date();
        Wanted wanted = wanted(date);
        boolean digit = text.digit(from);
        int end;
        if (digit) {
            if (isMiddle(text, from)) {
                return;
            }
            end = numeric(text, from, wanted);
            if (end == 0) {
                end = digitsAlone(text, from, wanted);
            }
            if (end == 0) {
                end = inWords(text, from, wanted, value);
            }
            if (end == 0) {
                end = range(text, from, value);
            }
            if (end == 0 && value.months()) {
                end = monthInDigits(text, from, value.date());
            }
        } else {
            end = monthFirst(text, from, wanted);
            if (end == 0 && value.months()) {
                end = monthInWords(text, from, value, true);
            }
        }
        if (end > 0) {
            if (visible) {
                value.dated();
            }
            found(value, text, from, end - 1);
        } else if (value.byMonth()) {
            // The month with its year, where the law lets an invoice name the month of the
            // supply and the XML has to name a day of it. A day before it makes a date.
            int month = digit ? monthInDigits(text, from, date)
                    : monthInWords(text, from, value, false);
            if (month > 0) {
                found(value.nearby(PageCheck.Reason.MONTH), text, from, month - 1);
            }
        }
    }

    /** Tells whether digits that begin here are the middle of a date or of a longer number. */
    private static boolean isMiddle(PageText text, int from) {
        return text.gap(from) == PageText.NONE && isDateSign(text.at(from - 1))
                && text.digit(from - 2) && text.gap(from - 1) == PageText.NONE;
    }

    // ---- other dates ---------------------------------------------------------------------

    /**
     * Asks of what begins here whether it is a complete date that belongs to no value of the
     * invoice, which makes a page that does not show a time of supply one that names another;
     * and whether it begins a range of dates that a delivery date lies in.
     */
    private void others(PageText text, int from) {
        if (!visible || supplies.isEmpty() || otherDate && deliveries.isEmpty()
                || text.digit(from) && isMiddle(text, from)) {
            return;
        }
        int end = complete(text, from, reading);
        if (end == 0) {
            return;
        }
        if (!otherDate && !reading.belongs()) {
            otherDate = true;
            supplies.forEach(PageValue::otherDate);
        }
        if (!deliveries.isEmpty()) {
            around(text, from, end);
        }
    }

    /**
     * Returns where a complete date that begins here ends, in any of the spellings the dates
     * of the invoice are looked for in, and {@code 0} for none; what it may mean is then in
     * the reading.
     */
    private int complete(PageText text, int from, Reading into) {
        if (!text.digit(from)) {
            into.reset();
            return monthFirst(text, from, into);
        }
        into.reset();
        int end = numeric(text, from, into);
        if (end == 0) {
            into.reset();
            end = digitsAlone(text, from, into);
        }
        if (end == 0) {
            into.reset();
            end = inWords(text, from, into, null);
        }
        return end;
    }

    /**
     * Looks at a range of two complete dates, the first of which ends here, for the delivery
     * dates that lie in it. The invoicing period of the XML is no such range: it is a value
     * of its own.
     */
    private void around(PageText text, int from, int end) {
        int next = until(text, end);
        if (next == 0 || !text.digit(next) && !Character.isLetter(text.at(next))) {
            return;
        }
        int last = complete(text, next, ending);
        if (last == 0 || reading.spans(ending, periodStart, periodEnd)) {
            return;
        }
        for (PageValue value : deliveries) {
            if (reading.spans(ending, value.date())) {
                found(value.nearby(PageCheck.Reason.IN_A_RANGE), text, from, last - 1);
            }
        }
    }

    /**
     * What the parts of a date a page writes are asked: whether they make the date that is
     * looked for. The year is as the page writes it, with two digits or four.
     */
    @FunctionalInterface
    private interface Wanted {
        boolean is(int year, int digits, int month, int day);
    }

    private static Wanted wanted(LocalDate date) {
        return (year, digits, month, day) -> isYear(year, digits, date)
                && month == date.getMonthValue() && day == date.getDayOfMonth();
    }

    /**
     * Takes any valid date of the years around the invoice date, and keeps what it may mean:
     * {@code 03.04.2026} is the third of April or the fourth of March.
     */
    private final class Reading implements Wanted {

        private final LocalDate[] dates = new LocalDate[4];
        private int count;

        void reset() {
            count = 0;
        }

        @Override
        public boolean is(int year, int digits, int month, int day) {
            int full = digits == 4 ? year : digits == 2 ? century(year) : -1;
            if (full < issued - YEARS_AROUND || full > issued + YEARS_AROUND || month < 1
                    || month > 12 || day < 1 || day > Month.of(month).length(Year.isLeap(full))) {
                return false;
            }
            if (count < dates.length) {
                dates[count++] = LocalDate.of(full, month, day);
            }
            return true;
        }

        /** Returns the year of two digits that lies nearest to the invoice date. */
        private int century(int year) {
            int full = issued - Math.floorMod(issued, 100) + year;
            return full - issued > 50 ? full - 100 : issued - full > 50 ? full + 100 : full;
        }

        /**
         * Returns the one date it is, {@code null} where it may be two: of {@code 03.04.2026}
         * with dots the day comes first, as with dots it always does.
         *
         * @param dots whether the first number ends in a dot
         */
        LocalDate one(boolean dots) {
            if (count == 0) {
                return null;
            }
            for (int i = 1; i < count; i++) {
                if (!dates[i].equals(dates[0]) && !dots) {
                    return null;
                }
            }
            return dates[0];
        }

        /** Tells whether the date may be one the invoice states. */
        boolean belongs() {
            for (int i = 0; i < count; i++) {
                if (known.contains(dates[i])) {
                    return true;
                }
            }
            return false;
        }

        /** Tells whether this date and the end may make a range that holds the day. */
        boolean spans(Reading end, LocalDate day) {
            for (int i = 0; i < count; i++) {
                for (int j = 0; j < end.count; j++) {
                    if (!dates[i].isAfter(day) && !end.dates[j].isBefore(day)) {
                        return true;
                    }
                }
            }
            return false;
        }

        /** Tells whether this date and the end may be the two days given. */
        boolean spans(Reading end, LocalDate first, LocalDate last) {
            for (int i = 0; i < count; i++) {
                for (int j = 0; j < end.count; j++) {
                    if (dates[i].equals(first) && end.dates[j].equals(last)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    // ---- periods -------------------------------------------------------------------------

    /**
     * The first day of an invoicing period as the beginning of a range whose end carries the
     * year: {@code 01.12. – 31.12.2026}, {@code 1.12. bis 31.12.2026}. The end has to be the
     * last day of the period, and both days have to be in one year.
     */
    private int range(PageText text, int from, PageValue value) {
        LocalDate until = value.partner();
        if (value.kind() != PageCheck.Kind.PERIOD_START || until == null
                || until.getYear() != value.date().getYear()) {
            return 0;
        }
        LocalDate date = value.date();
        int dayEnd = digits(text, from, 2);
        if (dayEnd == from || text.at(dayEnd) != '.' || text.gap(dayEnd) != PageText.NONE
                || value(text, from, dayEnd) != date.getDayOfMonth()) {
            return 0;
        }
        int month = dayEnd + 1;
        int monthEnd = digits(text, month, 2);
        if (monthEnd == month || text.gap(month) != PageText.NONE
                || value(text, month, monthEnd) != date.getMonthValue()) {
            return 0;
        }
        int at = monthEnd;
        if (text.at(at) == '.' && text.gap(at) == PageText.NONE) {
            at++;
        } else if (text.digit(at + 1) && isDateSign(text.at(at))) {
            // A date with its year, which the other spellings look at.
            return 0;
        }
        int end = until(text, at);
        int last = end > at ? numeric(text, end, wanted(until)) : 0;
        return last > 0 ? last : 0;
    }

    /**
     * Returns where the end of a range begins, behind a dash or the word for it; {@code 0}
     * where no range goes on here.
     */
    private static int until(PageText text, int at) {
        if (text.gap(at) > PageText.NARROW) {
            return 0;
        }
        int c = text.at(at);
        int end;
        if (c == '-' || c == '\u2013' || c == '\u2014' || c == '\u2012') {
            end = at + 1;
        } else {
            end = word(text, at);
            String word = letters(text, at, end);
            if (!RANGE_WORDS.contains(word)) {
                return 0;
            }
        }
        return text.gap(end) <= PageText.NARROW && text.digit(end) || Character.isLetter(
                text.at(end)) && text.gap(end) <= PageText.NARROW ? end : 0;
    }

    /**
     * A whole month as digits, {@code 12/2026}, {@code 12.2026} or {@code 2026-12}, where the
     * invoicing period is made of whole months: the first of them for its first day, the
     * last for its last.
     */
    private static int monthInDigits(PageText text, int from, LocalDate date) {
        int firstEnd = digits(text, from, 4);
        int sign = text.at(firstEnd);
        if (sign != '/' && sign != '.' && sign != '-' || text.gap(firstEnd) != PageText.NONE) {
            return 0;
        }
        int second = firstEnd + 1;
        int secondEnd = digits(text, second, 4);
        if (secondEnd == second || text.gap(second) != PageText.NONE
                || text.digit(secondEnd) && text.gap(secondEnd) == PageText.NONE
                || isDateSign(text.at(secondEnd)) && text.gap(secondEnd) == PageText.NONE
                        && text.digit(secondEnd + 1)
                || joined(text, secondEnd, secondEnd, 1)) {
            return 0;
        }
        int a = value(text, from, firstEnd);
        int b = value(text, second, secondEnd);
        boolean monthFirst = firstEnd - from <= 2 && secondEnd - second == 4 && sign != '-'
                && a == date.getMonthValue() && b == date.getYear();
        boolean yearFirst = firstEnd - from == 4 && secondEnd - second == 2 && sign == '-'
                && a == date.getYear() && b == date.getMonthValue();
        return monthFirst || yearFirst ? secondEnd : 0;
    }

    /**
     * A whole month as a word with its year, {@code Dezember 2026}, {@code Dec. 2026}, where
     * the invoicing period is made of whole months. Where a day stands before the month the
     * text is a date, and the other spellings look at it. For the first day the month may
     * stand without its year before a range that ends in the last month:
     * {@code November – Dezember 2026}, unless the ranges are not asked for.
     */
    private int monthInWords(PageText text, int from, PageValue value, boolean ranges) {
        LocalDate date = value.date();
        int before = from - 1;
        if (text.gap(from) <= PageText.NARROW && text.at(before) == '.'
                && text.gap(before) == PageText.NONE) {
            before--;
        }
        if (text.gap(from) <= PageText.NARROW && text.digit(before)) {
            return 0;
        }
        int end = word(text, from);
        Integer month = end - from < 3 ? null : MONTHS.get(letters(text, from, end));
        if (month == null || month != date.getMonthValue()) {
            return 0;
        }
        int at = text.at(end) == '.' && text.gap(end) == PageText.NONE ? end + 1 : end;
        int year = yearAlone(text, at, date.getYear());
        if (year > 0) {
            return year;
        }
        LocalDate until = value.partner();
        if (!ranges || value.kind() != PageCheck.Kind.PERIOD_START || until == null
                || until.getYear() != date.getYear()) {
            return 0;
        }
        int last = until(text, at);
        if (last == 0 || !Character.isLetter(text.at(last))) {
            return 0;
        }
        int lastEnd = word(text, last);
        Integer lastMonth = lastEnd - last < 3 ? null : MONTHS.get(letters(text, last, lastEnd));
        if (lastMonth == null || lastMonth != until.getMonthValue()) {
            return 0;
        }
        at = text.at(lastEnd) == '.' && text.gap(lastEnd) == PageText.NONE ? lastEnd + 1
                : lastEnd;
        return yearAlone(text, at, until.getYear());
    }

    /**
     * Returns the end of a year of four digits behind a month, where no other number goes
     * on behind it; {@code 0} for none.
     */
    private static int yearAlone(PageText text, int at, int wanted) {
        int end = digits(text, at, 4);
        boolean more = text.digit(end) && text.gap(end) <= PageText.NARROW
                || (text.at(end) == ',' || text.at(end) == '.')
                        && text.gap(end) == PageText.NONE && text.digit(end + 1);
        return end - at == 4 && text.gap(at) == PageText.NARROW && !more
                && value(text, at, end) == wanted ? end : 0;
    }

    // ---- what a word names -----------------------------------------------------------------

    /** What a word of the page says the value behind it or below it is. */
    enum Label {
        NUMBER, INVOICE_DATE, DELIVERY_DATE, DUE_DATE,
        /** The invoicing period, whose first day follows the word. */
        PERIOD,
        /** The last day of the invoicing period: the end of a range behind the word for it. */
        PERIOD_END
    }

    /**
     * The words that name a value, as the words of a page are read here: in small letters,
     * with an umlaut as its plain vowel, the signs between them left out. {@code Lfd.} and
     * {@code Lfs.-Nr.} name the date of a delivery note and no date of delivery, and are
     * none of them.
     */
    private static final Map<List<String>, Label> LABELS = labels();

    /** The words that may stand between a word for a value and the value itself. */
    private static final Set<String> LINKS = Set.of("ist", "der", "den", "am", "is", "on",
            "the");

    /**
     * The endings of a word that, with one of {@link #NUMBER_WORDS} behind it, names the
     * invoice number as well: {@code Sammelrechnung Nr.}, {@code Einkaufsgutschrift Nr:},
     * {@code Abschlagsrechnung Nummer}. The word ends in them; {@code Rechnungsstellung Nr}
     * names no invoice.
     */
    private static final List<String> NUMBER_ENDINGS = List.of("rechnung", "gutschrift");

    /** The words for a number behind one of the {@link #NUMBER_ENDINGS}. */
    private static final Set<String> NUMBER_WORDS = Set.of("nr", "nummer");

    /** The words that name the invoice number alone, where the number of the page is it. */
    private static final Set<List<String>> BARE_NUMBER = Set.of(List.of("rechnung"),
            List.of("invoice"));

    /** How far back a word for a value is looked for, in characters and in words. */
    private static final int LABEL_REACH = 60;
    private static final int LABEL_WORDS = 6;

    /** The most column heads of one page that are kept. */
    private static final int MOST_HEADS = 32;

    /** How far below a column head its value may stand, in the size of the text. */
    private static final double HEAD_REACH = 2.5;

    /** The longest invoice number behind a word for it that is named. */
    private static final int LONGEST_NAMED = 40;

    /**
     * Returns what the words right before a place name, in the same line, with only signs
     * and the words of {@link #LINKS} between: {@code Leistungsdatum ist der}, {@code fällig
     * am}, {@code Rechnungs-Nr.:}. A digit between ends the search: {@code Lfs.-Nr. 815 vom}
     * is no word for what follows.
     *
     * @param bare whether {@code Rechnung} and {@code Invoice} alone name the invoice number
     * @return the label, {@code null} for none
     */
    private Label labelBefore(PageText text, int from, boolean bare) {
        return label(text, from, bare, false);
    }

    /**
     * Returns what the words that end right before a place name.
     *
     * @param head whether the place is the end of a line part of its own, as in a column
     *             head, so that what follows on it is no matter
     */
    private Label label(PageText text, int from, boolean bare, boolean head) {
        List<String> words = new ArrayList<>(LABEL_WORDS);
        int i = from - 1;
        while (i >= 0 && from - i <= LABEL_REACH && words.size() < LABEL_WORDS) {
            budget.step();
            if (text.gap(i + 1) == PageText.BREAK && !(head && i + 1 == from)) {
                break;
            }
            int c = text.at(i);
            if (Character.isLetter(c)) {
                int start = i;
                while (start > 0 && Character.isLetter(text.at(start - 1))
                        && text.gap(start) == PageText.NONE && i - start < 24) {
                    start--;
                }
                words.add(0, folded(text, start, i + 1));
                i = start - 1;
            } else if (c == ':' || c == '.' || c == '-' || c == '/' || c == '#'
                    || c == '(' || c == ')' || c == '–') {
                i--;
            } else {
                break;
            }
        }
        for (int links = 0; links <= 2 && !words.isEmpty(); links++) {
            for (int length = Math.min(4, words.size()); length >= 1; length--) {
                List<String> end = words.subList(words.size() - length, words.size());
                Label label = LABELS.get(end);
                if (label != null) {
                    return label;
                }
                if (length == 2 && namesTheNumber(end)) {
                    return Label.NUMBER;
                }
                if (bare && BARE_NUMBER.contains(end)) {
                    return Label.NUMBER;
                }
            }
            if (!LINKS.contains(words.get(words.size() - 1))) {
                break;
            }
            words = words.subList(0, words.size() - 1);
        }
        return null;
    }

    /**
     * Whether two words are a word that ends in one of the {@link #NUMBER_ENDINGS} and a
     * word for a number.
     */
    private static boolean namesTheNumber(List<String> words) {
        if (!NUMBER_WORDS.contains(words.get(1))) {
            return false;
        }
        for (String ending : NUMBER_ENDINGS) {
            if (words.get(0).endsWith(ending)) {
                return true;
            }
        }
        return false;
    }

    /** A column head: what it names, and where its words stand. */
    private record Head(Label label, double left, double right, double base, double size) {
    }

    /**
     * Looks for what the words of a line name in the place of the values: a date behind a
     * word for a date of the invoice or below a column head for it, and an invoice number
     * behind a word for it. Nothing else of the page is read, and a date that may mean two
     * days is none.
     */
    private void labels(PageText text) {
        boolean anyDate = issued != 0 && all.stream().anyMatch(value -> value.date() != null
                && label(value.kind()) != null);
        if (!anyDate && numbers.isEmpty()) {
            return;
        }
        List<Head> heads = anyDate ? heads(text) : List.of();
        // Where the last date named the invoicing period, the end of it: a date that follows
        // behind a dash or a word for "to" is its last day.
        int periodEnd = -1;
        for (int i = 0; i < text.length(); i++) {
            budget.step();
            boolean starts = text.apart(i) || !text.letterOrDigit(i - 1);
            if (!starts || !text.letterOrDigit(i)) {
                continue;
            }
            if (anyDate && (!text.digit(i) || !isMiddle(text, i))) {
                int end = complete(text, i, reading);
                LocalDate date = end > 0 ? reading.one(text.at(digits(text, i, 4)) == '.')
                        : null;
                if (date != null) {
                    Label label = periodEnd >= 0 && untilHere(text, periodEnd, i)
                            ? Label.PERIOD_END : labelBefore(text, i, false);
                    if (label == null) {
                        label = below(heads, text, i, end - 1);
                    }
                    if (label != null && label != Label.NUMBER) {
                        dated(label, date, text, i, end - 1);
                    }
                    periodEnd = label == Label.PERIOD ? end : -1;
                    i = end - 1;
                    continue;
                }
            }
            if (!numbers.isEmpty()) {
                numbered(text, i);
            }
        }
    }

    /**
     * Tells whether the end of a range begins here, behind a date that ends at {@code after}:
     * {@code 01.03.2026 bis 31.03.2027}, {@code 01.03.2026 – 31.03.2027}.
     */
    private static boolean untilHere(PageText text, int after, int here) {
        int at = after;
        while (at < here && at - after < 3 && !text.letterOrDigit(at) && text.at(at) != '-'
                && text.at(at) != '\u2013' && text.at(at) != '\u2014') {
            at++;
        }
        return at < here && until(text, at) == here;
    }

    /** Notes a date behind a word for a date of the invoice on each value of that kind. */
    private void dated(Label label, LocalDate date, PageText text, int from, int to) {
        PageReading reading = null;
        for (PageValue value : all) {
            if (label(value.kind()) == label && value.date() != null
                    && !value.date().equals(date)) {
                if (reading == null) {
                    PageOccurrence occurrence = occurrence(text, from, to);
                    reading = new PageReading(date.toString(), occurrence.text(),
                            occurrence.page(), occurrence.boxes());
                }
                value.reading(reading);
            }
        }
    }

    /** Notes an invoice number behind a word for it where it is not the number of the XML. */
    private void numbered(PageText text, int from) {
        int end = from;
        boolean digit = false;
        while (end < text.length() && end - from < LONGEST_NAMED
                && (text.letterOrDigit(end) || PageValue.isJoint(text.at(end))
                        && text.letterOrDigit(end + 1))
                && (end == from || text.gap(end) == PageText.NONE)) {
            digit |= text.digit(end);
            end++;
        }
        if (!digit || end - from >= LONGEST_NAMED || text.letterOrDigit(end)
                && text.gap(end) == PageText.NONE
                || labelBefore(text, from, false) != Label.NUMBER) {
            return;
        }
        for (PageValue value : numbers) {
            named(value, text, from, end - 1);
        }
    }

    /** Returns the label that names the values of a kind, {@code null} for none. */
    private static Label label(PageCheck.Kind kind) {
        return switch (kind) {
            case INVOICE_DATE -> Label.INVOICE_DATE;
            case DELIVERY_DATE -> Label.DELIVERY_DATE;
            case DUE_DATE -> Label.DUE_DATE;
            case PERIOD_START -> Label.PERIOD;
            case PERIOD_END -> Label.PERIOD_END;
            default -> null;
        };
    }

    /**
     * Returns the column heads of a page: words for a date that stand on a line of their own
     * part, with the place of their glyphs. Only text that runs from left to right has them.
     */
    private List<Head> heads(PageText text) {
        List<Head> heads = new ArrayList<>();
        for (int i = 0; i < text.length() && heads.size() < MOST_HEADS; i++) {
            budget.step();
            boolean wordEnds = Character.isLetter(text.at(i))
                    && !(Character.isLetter(text.at(i + 1)) && text.gap(i + 1) == PageText.NONE);
            if (!wordEnds || text.gap(i + 1) < PageText.WIDE && text.letterOrDigit(i + 1)) {
                continue;
            }
            Label label = label(text, i + 1, false, true);
            if (label == null || label == Label.NUMBER) {
                continue;
            }
            int first = i;
            while (first > 0 && i - first < LABEL_REACH && text.gap(first) != PageText.BREAK
                    && text.gap(first) < PageText.WIDE) {
                first--;
            }
            double[] box = box(text, first, i);
            if (box != null) {
                heads.add(new Head(label, box[0], box[2], glyphs.y(text.glyph(i)),
                        glyphs.size(text.glyph(i))));
            }
        }
        return heads;
    }

    /** Returns the label of a column head right above a place, {@code null} for none. */
    private Label below(List<Head> heads, PageText text, int from, int to) {
        if (heads.isEmpty()) {
            return null;
        }
        double[] box = box(text, from, to);
        if (box == null) {
            return null;
        }
        double base = glyphs.y(text.glyph(from));
        double size = glyphs.size(text.glyph(from));
        Label found = null;
        for (Head head : heads) {
            double above = head.base() - base;
            double reach = HEAD_REACH * Math.max(size, head.size());
            if (above > 0.3 * size && above <= reach && head.left() < box[2]
                    && head.right() > box[0]) {
                if (found != null && found != head.label()) {
                    return null;
                }
                found = head.label();
            }
        }
        return found;
    }

    /**
     * Returns the box around some characters of a line that runs from left to right,
     * {@code null} where one of them runs in another direction.
     */
    private double[] box(PageText text, int from, int to) {
        double[] box = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (int i = from; i <= to; i++) {
            int glyph = text.glyph(i);
            float across = glyphs.acrossX(glyph);
            if (!(across > 0) || Math.abs(glyphs.acrossY(glyph)) > across * 1e-3) {
                return null;
            }
            glyphs.extend(box, glyph);
        }
        return box;
    }

    /** Returns a word in small letters, with an umlaut as its plain vowel. */
    private static String folded(PageText text, int from, int to) {
        StringBuilder word = new StringBuilder(to - from);
        for (int i = from; i < to; i++) {
            int c = Character.toLowerCase(text.at(i));
            switch (c) {
                case '\u00E4' -> word.append('a');
                case '\u00F6' -> word.append('o');
                case '\u00FC' -> word.append('u');
                case '\u00DF' -> word.append("ss");
                default -> word.appendCodePoint(c);
            }
        }
        return word.toString();
    }

    private static Map<List<String>, Label> labels() {
        Map<Label, String> phrases = Map.of(
                Label.NUMBER, "rechnungsnummer|rechnungsnr|rechnungs nr|rechnung nr"
                        + "|rechnungs nummer|rechnung nummer|belegnummer|belegnr|beleg nr"
                        + "|invoice no|invoice number|invoice nr|invoice nbr",
                Label.INVOICE_DATE, "rechnungsdatum|rechnungs datum|belegdatum|beleg datum"
                        + "|datum der rechnung|invoice date|date of invoice",
                Label.DELIVERY_DATE, "lieferdatum|leistungsdatum|liefertag|leistungstag"
                        + "|datum der lieferung|datum der leistung|datum der lieferung leistung"
                        + "|geliefert am|leistung vom|lieferung vom|leistung am|lieferung am"
                        + "|delivery date|date of delivery|date of supply|supply date"
                        + "|delivered on",
                Label.DUE_DATE, "falligkeitsdatum|faelligkeitsdatum|falligkeit|faelligkeit"
                        + "|fallig am|fallig|faellig am|faellig|zahlbar bis|zahlbar bis zum"
                        + "|zahlungsziel|due date|due on|due|payable by|payment due",
                Label.PERIOD, "leistungszeitraum|abrechnungszeitraum|lieferzeitraum"
                        + "|leistungszeitraum vom|abrechnungszeitraum vom|zeitraum vom"
                        + "|leistungszeitraum von|zeitraum von|leistung von"
                        + "|billing period|invoicing period|invoice period|service period"
                        + "|period of service|period of supply|supply period|period from");
        Map<List<String>, Label> all = new HashMap<>();
        phrases.forEach((label, list) -> {
            for (String phrase : list.split("\\|")) {
                all.put(List.of(phrase.split(" ")), label);
            }
        });
        return Map.copyOf(all);
    }

    // ---- terms of payment ----------------------------------------------------------------

    /**
     * Looks at the statements about payment for the due dates: a period of so many days from
     * the invoice date that ends on one is a way to write it, and a cash discount that ends
     * on it, where a longer period without the discount stands beside, is a different due
     * date than the one the page grants.
     */
    private void terms(PageText text) {
        if (dues.isEmpty()) {
            return;
        }
        for (PageTerms.Statement statement : PageTerms.statements(text, budget)) {
            int longest = statement.longestNet();
            for (PageValue value : dues) {
                for (PageTerms.Period period : statement.periods()) {
                    if (period.days() != value.days()) {
                        continue;
                    }
                    if (longest <= period.days()) {
                        value.byDays();
                        found(value, text, period.from(), period.to());
                    } else if (period.discount()) {
                        value.discounted(longest);
                        PageTerms.Period granted = statement.longestNetPeriod();
                        if (visible) {
                            value.grantedAt(occurrence(text, granted.from(), granted.to()));
                        }
                    }
                }
            }
        }
    }

    private static boolean isDateSign(int c) {
        return c == '.' || c == '/' || c == '-';
    }

    /** Three numbers with the same sign between them, in any of the usual orders. */
    private static int numeric(PageText text, int from, Wanted wanted) {
        int firstEnd = digits(text, from, 4);
        int sign = text.at(firstEnd);
        if (!isDateSign(sign) || text.gap(firstEnd) > PageText.NARROW) {
            return 0;
        }
        int second = firstEnd + 1;
        int secondEnd = digits(text, second, 2);
        if (secondEnd == second || text.gap(second) > PageText.NARROW
                || text.at(secondEnd) != sign || text.gap(secondEnd) > PageText.NARROW) {
            return 0;
        }
        int third = secondEnd + 1;
        int thirdEnd = digits(text, third, 4);
        if (thirdEnd == third || text.gap(third) > PageText.NARROW || goesOn(text, thirdEnd)
                && text.digit(thirdEnd)
                || text.at(thirdEnd) == sign && text.gap(thirdEnd) == PageText.NONE
                        && text.digit(thirdEnd + 1)
                        && text.gap(thirdEnd + 1) == PageText.NONE) {
            return 0;
        }
        int a = value(text, from, firstEnd);
        int b = value(text, second, secondEnd);
        int c = value(text, third, thirdEnd);
        // Every reading is asked, so that one that takes any date sees them all.
        boolean yearLast = firstEnd - from <= 2 && (wanted.is(c, thirdEnd - third, b, a)
                | wanted.is(c, thirdEnd - third, a, b));
        boolean yearFirst = thirdEnd - third <= 2 && (firstEnd - from == 4 || sign == '-')
                && wanted.is(a, firstEnd - from, b, c);
        return yearLast || yearFirst ? thirdEnd : 0;
    }

    /**
     * The digits of a date without any sign, {@code 04 04 2016} or {@code 20160404}, where
     * no other number stands beside them.
     */
    private static int digitsAlone(PageText text, int from, Wanted wanted) {
        if (text.digit(from - 1) && text.gap(from) <= PageText.NARROW
                || joined(text, from - 1, from, -1)) {
            return 0;
        }
        int end = digits(text, from, 8);
        int whole = value(text, from, end);
        boolean same = end - from == 8
                && wanted.is(whole / 10_000, 4, whole / 100 % 100, whole % 100);
        if (end - from == 2 || end - from == 4) {
            int second = end;
            int third = digits(text, second, 2);
            end = digits(text, third, 4);
            int a = value(text, from, second);
            int b = value(text, second, third);
            int c = value(text, third, end);
            same = third - second == 2 && text.gap(second) == PageText.NARROW
                    && text.gap(third) == PageText.NARROW
                    && (second - from == 2 && end - third == 4
                            && (wanted.is(c, 4, b, a) | wanted.is(c, 4, a, b))
                            || second - from == 4 && end - third == 2
                                    && wanted.is(a, 4, b, c));
        }
        return same && !(text.digit(end) && text.gap(end) <= PageText.NARROW)
                && !joined(text, end, end, 1) ? end : 0;
    }

    /**
     * The day, the month as a word and the year, or the other way round: {@code 19. November
     * 2025}, {@code 19-Nov-25}, {@code 4 de abril de 2016}, {@code 2016. \u00E1prilis 4.}.
     * One word of three letters or more is the month, and shorter ones may stand beside it.
     * Where the month is not known here, the page may show the date in a language this check
     * does not know, and that is noted on the value, where one is looked for.
     */
    private int inWords(PageText text, int from, Wanted wanted, PageValue value) {
        int at = digits(text, from, 4);
        boolean yearFirst = at - from == 4;
        int first = value(text, from, at);
        if (at == from || !yearFirst && (first < 1 || first > 31)) {
            return 0;
        }
        at = signs(text, ordinal(text, at));
        String month = null;
        for (int words = 0; words < MOST_WORDS && text.gap(at) <= PageText.NARROW; words++) {
            int end = word(text, at);
            if (end - at >= 3) {
                if (month != null) {
                    return 0;
                }
                month = letters(text, at, end);
            }
            at = signs(text, end);
        }
        int end = yearFirst ? digits(text, at, 2) : year(text, at);
        if (month == null || end <= at || text.gap(at) > PageText.NARROW
                || yearFirst && text.digit(end) && text.gap(end) == PageText.NONE) {
            return 0;
        }
        int day = yearFirst ? value(text, at, end) : first;
        int year = yearFirst ? first : value(text, at, end);
        int digits = yearFirst ? 4 : end - at;
        Integer known = MONTHS.get(month);
        if (known == null) {
            if (value != null && visible
                    && wanted.is(year, digits, value.date().getMonthValue(), day)) {
                value.nearly(PageCheck.Reason.UNKNOWN_MONTH);
            }
            return 0;
        }
        return wanted.is(year, digits, known, day) ? end : 0;
    }

    /** The month as a word, the day and the year: Nov 19, 2025. */
    private static int monthFirst(PageText text, int from, Wanted wanted) {
        int end = word(text, from);
        if (end - from < 3) {
            return 0;
        }
        Integer month = MONTHS.get(letters(text, from, end));
        if (month == null) {
            return 0;
        }
        int day = signs(text, end);
        int dayEnd = digits(text, day, 2);
        if (dayEnd == day || text.gap(day) > PageText.NARROW) {
            return 0;
        }
        int at = signs(text, ordinal(text, dayEnd));
        int yearEnd = year(text, at);
        return yearEnd > 0 && wanted.is(value(text, at, yearEnd), yearEnd - at, month,
                value(text, day, dayEnd)) ? yearEnd : 0;
    }

    /** Returns the end of the digits of a year, {@code 0} where none stands here. */
    private static int year(PageText text, int at) {
        int end = digits(text, at, 4);
        return end > at && text.gap(at) <= PageText.NARROW
                && !(text.digit(end) && text.gap(end) == PageText.NONE) ? end : 0;
    }

    private static boolean isYear(int value, int digits, LocalDate date) {
        return digits == 4 && value == date.getYear()
                || digits == 2 && value == Math.floorMod(date.getYear(), 100);
    }

    /** Skips the letters of an ordinal number: 19th, 1st. */
    private static int ordinal(PageText text, int at) {
        int end = word(text, at);
        if (end - at != 2 || text.gap(at) != PageText.NONE) {
            return at;
        }
        return switch (letters(text, at, end)) {
            case "st", "nd", "rd", "th" -> end;
            default -> at;
        };
    }

    /** Skips what stands between the parts of a date, a sign or two. */
    private static int signs(PageText text, int at) {
        int end = at;
        while (end - at < 2 && text.gap(end) <= PageText.NARROW
                && (isDateSign(text.at(end)) || text.at(end) == ',' || text.at(end) == '\'')) {
            end++;
        }
        return end;
    }

    /** Returns the end of a run of digits, and its beginning where it is longer than that. */
    private static int digits(PageText text, int from, int most) {
        int end = from;
        while (end - from <= most && text.digit(end)
                && (end == from || text.gap(end) == PageText.NONE)) {
            end++;
        }
        return end - from > most ? from : end;
    }

    private static int value(PageText text, int from, int to) {
        int value = 0;
        for (int i = from; i < to; i++) {
            value = value * 10 + (text.at(i) - '0');
        }
        return from == to ? -1 : value;
    }

    /** Returns the end of a word, or of its first dozen letters. */
    private static int word(PageText text, int from) {
        int end = from;
        while (end - from < 12 && Character.isLetter(text.at(end))
                && (end == from || text.gap(end) == PageText.NONE)) {
            end++;
        }
        return end;
    }

    private static String letters(PageText text, int from, int to) {
        StringBuilder letters = new StringBuilder(to - from);
        for (int i = from; i < to; i++) {
            int c = Character.toLowerCase(text.at(i));
            // A typesetter may draw the dots of an umlaut apart from its letter.
            letters.appendCodePoint(c == '\u00E4' ? 'a' : c);
        }
        return letters.toString();
    }

    private static Set<String> currencies() {
        Set<String> all = new HashSet<>();
        SIGNS.keySet().forEach(code -> all.add(code.toLowerCase(Locale.ROOT)));
        WORDS.keySet().forEach(code -> all.add(code.toLowerCase(Locale.ROOT)));
        THOUSANDTHS.forEach(code -> all.add(code.toLowerCase(Locale.ROOT)));
        WORDS.values().forEach(all::addAll);
        return Set.copyOf(all);
    }

    private static Map<String, Integer> months() {
        String[] names = {
            "januar january jan janner", "februar february feb febr", "marz maerz march mar mrz",
            "april apr", "mai may", "juni june jun", "juli july jul", "august aug",
            "september sep sept", "oktober october okt oct", "november nov",
            "dezember december dez dec"};
        Map<String, Integer> months = new HashMap<>();
        for (int i = 0; i < names.length; i++) {
            for (String name : names[i].split(" ")) {
                months.put(name, i + 1);
            }
        }
        return Map.copyOf(months);
    }

    // ---- places --------------------------------------------------------------------------

    private void found(PageValue value, PageText text, int from, int to) {
        if (!visible) {
            value.invisible();
            return;
        }
        if (value.counts(text.glyph(from), text.glyph(to), maxOccurrences)) {
            value.keep(occurrence(text, from, to));
        }
    }

    private PageOccurrence occurrence(PageText text, int from, int to) {
        List<PageBox> boxes = new ArrayList<>(2);
        StringBuilder printed = new StringBuilder();
        double[] box = null;
        int before = -1;
        for (int i = from; i <= to; i++) {
            budget.step();
            int glyph = text.glyph(i);
            if (glyph == before) {
                continue;
            }
            byte gap = i == from ? PageText.NONE : text.gap(i);
            if (box == null || gap >= PageText.WIDE) {
                close(boxes, box);
                box = new double[] {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
                    Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
            }
            glyphs.extend(box, glyph);
            String more = (gap == PageText.NONE ? "" : " ")
                    + glyphs.text(glyph).printed().strip();
            if (printed.length() + more.length() <= LONGEST_QUOTE) {
                printed.append(more);
            }
            before = glyph;
        }
        close(boxes, box);
        return new PageOccurrence(page, boxes, printed.toString());
    }

    private static void close(List<PageBox> boxes, double[] box) {
        if (box != null && boxes.size() < MOST_BOXES) {
            boxes.add(new PageBox(rounded(box[0]), rounded(box[1]), rounded(box[2]),
                    rounded(box[3])));
        }
    }

    /** Returns a place in hundredths of a point, which is finer than a page is drawn. */
    private static double rounded(double value) {
        return Math.round(value * 100) / 100.0;
    }
}

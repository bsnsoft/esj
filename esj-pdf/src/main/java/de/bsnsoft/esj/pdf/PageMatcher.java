package de.bsnsoft.esj.pdf;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Looks for the values of an invoice in the text of a page.
 *
 * <p>The values are known, so nothing is read off the page: no amount is taken from it, no
 * label is looked for, and no guess is made at what a number means. Every number, date and
 * account of the page is asked one question, whether it is a way to write one of the values.
 * The one exception is another account number, because an invoice whose page names another
 * account than its XML is the case this check exists for.
 *
 * <p>A page is gone through a few times, each time from its first character to its last, so
 * the work grows with the length of the page and with nothing else.
 */
final class PageMatcher {

    /** The longest number that is taken for an amount. */
    private static final int LONGEST_AMOUNT = 24;

    /** The longest text that is quoted from a page. */
    private static final int LONGEST_QUOTE = 160;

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

    private static final Map<String, Integer> MONTHS = months();

    private final List<PageValue> all;
    private final List<PageValue> ibans = new ArrayList<>();
    private final List<PageValue> numbers = new ArrayList<>();
    private final List<PageValue> dates = new ArrayList<>();
    private final Map<String, List<PageValue>> amounts = new HashMap<>();
    private final Map<String, List<PageValue>> rates = new HashMap<>();
    private final Set<String> knownIbans;
    private final String currency;
    private final int maxOccurrences;
    private final PageBudget budget;

    private PageGlyphs glyphs;
    private int page;
    private boolean visible;
    private int unreadable;
    private boolean mixed;

    PageMatcher(PageValue.All values, int maxOccurrences, PageBudget budget) {
        this.all = values.values();
        this.knownIbans = values.knownIbans();
        this.currency = values.currency();
        this.maxOccurrences = maxOccurrences;
        this.budget = budget;
        for (PageValue value : all) {
            switch (value.kind()) {
                case IBAN -> {
                    if (value.iban() != null) {
                        ibans.add(value);
                    }
                }
                case INVOICE_NUMBER -> numbers.add(value);
                case INVOICE_DATE -> dates.add(value);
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
     * Looks for every value on one page.
     *
     * @param read   the glyphs of the page
     * @param number the number of the page, counted from one
     */
    void compare(PageGlyphs read, int number) {
        glyphs = read;
        page = number;
        all.forEach(PageValue::nextPage);
        visible = true;
        PageText drawn = PageText.drawn(read, true, budget);
        PageText.Unreadable blind = drawn.unreadable(read);
        unreadable = Math.max(unreadable, blind.longest());
        mixed |= blind.mixed();
        scan(drawn);
        scan(PageText.read(read, budget));
        PageText unseen = PageText.drawn(read, false, budget);
        if (unseen.length() > 0) {
            visible = false;
            scan(unseen);
        }
    }

    /** Tells whether a value may stand in text whose fonts do not say what they draw. */
    boolean mayHide(PageValue value) {
        return mixed || unreadable >= value.shortest();
    }

    private void scan(PageText text) {
        for (int i = 0; i < text.length(); i++) {
            budget.step();
            boolean apart = text.gap(i) != PageText.NONE;
            if (text.digit(i) && (apart || !text.digit(i - 1))) {
                number(text, i);
                dates(text, i);
            } else if (Character.isLetter(text.at(i))
                    && (apart || !Character.isLetter(text.at(i - 1)))) {
                dates(text, i);
            }
            account(text, i);
            for (PageValue value : numbers) {
                invoiceNumber(text, i, value);
            }
        }
    }

    // ---- account numbers -----------------------------------------------------------------

    /**
     * Compares the account numbers, and looks for others. White space does not count at all:
     * a bank prints blocks of four, a form one digit to a box, a narrow column two lines.
     */
    private void account(PageText text, int from) {
        int first = capital(text.at(from));
        int second = capital(text.at(from + 1));
        if (first < 'A' || first > 'Z' || second < 'A' || second > 'Z'
                || !text.digit(from + 2) || !text.digit(from + 3)) {
            return;
        }
        for (PageValue value : ibans) {
            String iban = value.iban();
            int matched = 0;
            while (matched < iban.length()
                    && capital(text.at(from + matched)) == iban.charAt(matched)) {
                matched++;
            }
            if (matched == iban.length() && !goesOn(text, from + matched)) {
                found(value, text, from, from + matched - 1);
            }
        }
        int length = visible ? Ibans.length(first, second) : 0;
        if (length == 0 || !beginsAccount(text, from) || goesOn(text, from + length)) {
            return;
        }
        StringBuilder number = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            int c = capital(text.at(from + i));
            if (!(c >= 'A' && c <= 'Z' || c >= '0' && c <= '9')
                    || i > 0 && text.gap(from + i) == PageText.BREAK) {
                return;
            }
            number.append((char) c);
        }
        String other = number.toString();
        if (!knownIbans.contains(other) && Ibans.valid(other)) {
            ibans.forEach(value -> value.other(other));
        }
    }

    /** Tells whether a letter or a digit follows without any space. */
    private static boolean goesOn(PageText text, int next) {
        return text.gap(next) == PageText.NONE && text.letterOrDigit(next);
    }

    /** Tells whether an account number may begin here: at a word, or behind "IBAN". */
    private static boolean beginsAccount(PageText text, int from) {
        return text.gap(from) != PageText.NONE || !text.letterOrDigit(from - 1)
                || capital(text.at(from - 1)) == 'N' && capital(text.at(from - 2)) == 'A'
                        && capital(text.at(from - 3)) == 'B'
                        && capital(text.at(from - 4)) == 'I';
    }

    private static int capital(int c) {
        return c >= 'a' && c <= 'z' ? c - 32 : c;
    }

    // ---- the invoice number --------------------------------------------------------------

    /**
     * Compares the invoice number: every character, whatever spaces the page puts between
     * them. A number that goes on is another number, and so is one that began earlier.
     */
    private void invoiceNumber(PageText text, int from, PageValue value) {
        int[] number = value.number();
        if (text.at(from) != number[0]) {
            return;
        }
        int at = from;
        for (int i = 0; i < number.length; i++, at++) {
            budget.step();
            while (text.at(at) == GlyphText.SOFT_HYPHEN && number[i] != '-') {
                at++;
            }
            if (i > 0 && text.gap(at) > PageText.NARROW
                    && Character.isLetterOrDigit(number[i - 1])) {
                // A number may be broken behind a hyphen or a slash and nowhere else: two
                // cells of a table side by side are no number.
                return;
            }
            if (text.at(at) != number[i]
                    && !(number[i] == '-' && text.at(at) == GlyphText.SOFT_HYPHEN)) {
                return;
            }
        }
        if (!joined(text, from - 1, from, -1) && !joined(text, at, at, 1)) {
            found(value, text, from, at - 1);
        }
    }

    /**
     * Tells whether a number goes on past one of its ends: a letter or a digit follows
     * without a space, or a sign that joins the parts of a number and then one.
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
        return (c == '-' || c == '/' || c == '_' || c == '.')
                && beyond >= 0 && beyond < text.length()
                && text.gap(step > 0 ? beyond : next) == PageText.NONE
                && text.letterOrDigit(beyond);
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
                        value.nearly();
                    }
                }
            }
        }
        if (percent || endsGroups(text, from, end)) {
            return;
        }
        List<Written> readings = readings(text, from, end);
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

    /** Tells whether the first groups are thousands, set apart by one and the same sign. */
    private static boolean grouped(int[] lengths, int[] signs, int count) {
        if (count == 0) {
            return true;
        }
        if (lengths[0] > 3) {
            return false;
        }
        for (int i = 1; i <= count; i++) {
            if (lengths[i] != 3 || signs[i - 1] != signs[0]) {
                return false;
            }
        }
        return true;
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
        int begin = from;
        if ((text.at(begin - 1) == '-' || text.at(begin - 1) == '+')
                && text.gap(begin) <= PageText.NARROW) {
            begin--;
        }
        return currencyBefore(text, begin) || currencyBehind(text, next) ? next : 0;
    }

    private boolean currencyBefore(PageText text, int at) {
        if (at == 0 || text.gap(at) > PageText.NARROW || currency.isEmpty()) {
            return false;
        }
        int last = at - 1;
        if (isCurrencySign(text.at(last))) {
            return true;
        }
        if (text.at(last) == '.' && text.gap(last) == PageText.NONE) {
            last--;
        }
        int first = last;
        while (first > 0 && last - first < 8 && Character.isLetter(text.at(first - 1))
                && text.gap(first) == PageText.NONE) {
            first--;
        }
        return Character.isLetter(text.at(last)) && isCurrencyWord(text, first, last + 1);
    }

    private boolean currencyBehind(PageText text, int at) {
        if (at >= text.length() || text.gap(at) > PageText.NARROW || currency.isEmpty()) {
            return false;
        }
        if (isCurrencySign(text.at(at))) {
            return true;
        }
        int end = at;
        while (end - at < 8 && Character.isLetter(text.at(end))
                && (end == at || text.gap(end) == PageText.NONE)) {
            end++;
        }
        return end > at && isCurrencyWord(text, at, end);
    }

    private boolean isCurrencySign(int c) {
        String sign = SIGNS.get(currency);
        return sign != null && sign.charAt(0) == c;
    }

    private boolean isCurrencyWord(PageText text, int from, int to) {
        StringBuilder word = new StringBuilder(to - from);
        for (int i = from; i < to; i++) {
            word.appendCodePoint(Character.toLowerCase(text.at(i)));
        }
        String lower = word.toString();
        return lower.length() == currency.length()
                && lower.regionMatches(true, 0, currency, 0, currency.length())
                || WORDS.getOrDefault(currency, Set.of()).contains(lower);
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
        int end;
        if (text.digit(from)) {
            if (text.gap(from) == PageText.NONE && isDateSign(text.at(from - 1))
                    && text.digit(from - 2) && text.gap(from - 1) == PageText.NONE) {
                // The middle of a date or of a longer number.
                return;
            }
            end = numeric(text, from, date);
            if (end == 0) {
                end = dayFirst(text, from, value);
            }
        } else {
            end = monthFirst(text, from, date);
        }
        if (end > 0) {
            found(value, text, from, end - 1);
        }
    }

    private static boolean isDateSign(int c) {
        return c == '.' || c == '/' || c == '-';
    }

    /** Three numbers with the same sign between them, in any of the usual orders. */
    private static int numeric(PageText text, int from, LocalDate date) {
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
        int day = date.getDayOfMonth();
        int month = date.getMonthValue();
        boolean yearLast = firstEnd - from <= 2 && isYear(c, thirdEnd - third, date);
        boolean yearFirst = thirdEnd - third <= 2 && isYear(a, firstEnd - from, date)
                && (firstEnd - from == 4 || sign == '-');
        return yearLast && (a == day && b == month || a == month && b == day)
                || yearFirst && b == month && c == day ? thirdEnd : 0;
    }

    /** The day, the month as a word and the year: 19. November 2025, 19-Nov-25. */
    private int dayFirst(PageText text, int from, PageValue value) {
        LocalDate date = value.date();
        int at = digits(text, from, 2);
        if (value(text, from, at) != date.getDayOfMonth() || text.digit(at)
                && text.gap(at) == PageText.NONE) {
            return 0;
        }
        at = ordinal(text, at);
        at = signs(text, at);
        int end = word(text, at);
        if (end - at < 3 || text.gap(at) > PageText.NARROW) {
            return 0;
        }
        Integer month = MONTHS.get(letters(text, at, end));
        int year = signs(text, end);
        int yearEnd = year(text, year, date);
        if (yearEnd == 0) {
            return 0;
        }
        if (month == null) {
            if (visible) {
                value.nearly();
            }
            return 0;
        }
        return month == date.getMonthValue() ? yearEnd : 0;
    }

    /** The month as a word, the day and the year: Nov 19, 2025. */
    private static int monthFirst(PageText text, int from, LocalDate date) {
        int end = word(text, from);
        if (end - from < 3) {
            return 0;
        }
        Integer month = MONTHS.get(letters(text, from, end));
        if (month == null || month != date.getMonthValue()) {
            return 0;
        }
        int day = signs(text, end);
        int dayEnd = digits(text, day, 2);
        if (dayEnd == day || text.gap(day) > PageText.NARROW
                || value(text, day, dayEnd) != date.getDayOfMonth()) {
            return 0;
        }
        return year(text, signs(text, ordinal(text, dayEnd)), date);
    }

    /** Returns the end of the year where it is the one of the date, and {@code 0}. */
    private static int year(PageText text, int at, LocalDate date) {
        int end = digits(text, at, 4);
        return end > at && text.gap(at) <= PageText.NARROW
                && !(text.digit(end) && text.gap(end) == PageText.NONE)
                && isYear(value(text, at, end), end - at, date) ? end : 0;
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
            if (gap != PageText.NONE) {
                printed.append(' ');
            }
            if (printed.length() < LONGEST_QUOTE) {
                printed.append(glyphs.text(glyph).printed().strip());
            }
            before = glyph;
        }
        close(boxes, box);
        return new PageOccurrence(page, boxes, printed.toString());
    }

    private static void close(List<PageBox> boxes, double[] box) {
        if (box != null) {
            boxes.add(new PageBox(rounded(box[0]), rounded(box[1]), rounded(box[2]),
                    rounded(box[3])));
        }
    }

    /** Returns a place in hundredths of a point, which is finer than a page is drawn. */
    private static double rounded(double value) {
        return Math.round(value * 100) / 100.0;
    }
}

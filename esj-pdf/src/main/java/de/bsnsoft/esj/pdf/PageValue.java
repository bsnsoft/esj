package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * One value of the invoice while the pages are being read, with what was found so far.
 */
final class PageValue {

    /** How many values of one invoice are looked for; it has a dozen. */
    static final int MAX_VALUES = 200;

    /** How much of what the invoice states a report shows. */
    private static final int LONGEST_SHOWN = 200;

    /**
     * The order in which a report shows the kinds of value: what names the invoice, its
     * dates, then the amounts. It is not that of the constants, because the dates came later.
     */
    private static final List<PageCheck.Kind> ORDER = List.of(PageCheck.Kind.IBAN,
            PageCheck.Kind.INVOICE_NUMBER, PageCheck.Kind.INVOICE_DATE,
            PageCheck.Kind.DELIVERY_DATE, PageCheck.Kind.PERIOD_START,
            PageCheck.Kind.PERIOD_END, PageCheck.Kind.DUE_DATE, PageCheck.Kind.NET_TOTAL,
            PageCheck.Kind.GROSS_TOTAL, PageCheck.Kind.AMOUNT_DUE, PageCheck.Kind.VAT_TOTAL,
            PageCheck.Kind.VAT_AMOUNT, PageCheck.Kind.VAT_RATE);

    /** The longest payment period in days that is counted; a page writes no longer one. */
    static final int LONGEST_PERIOD = 999;

    /**
     * The terms that are dates: a date of the page that is one of them belongs to the invoice,
     * and says nothing of another time of supply. The dates of the lines are among them.
     */
    private static final Set<String> DATE_TERMS = Set.of("BT-2", "BT-7", "BT-9", "BT-26",
            "BT-72", "BT-73", "BT-74", "BT-134", "BT-135");

    /**
     * How many dates of the invoice are kept. Five years around the invoice date, the only
     * ones a page is asked for, have fewer days.
     */
    private static final int MOST_DATES = 4096;

    /** The longest invoice number that is looked for. */
    private static final int LONGEST_NUMBER = 100;

    /**
     * How many digits an amount has at most, before its decimal sign and behind it. A number
     * in the notation with an exponent can state a million of them in ten characters.
     */
    private static final int MOST_DIGITS = 30;
    private static final int MOST_DECIMALS = 10;

    private final PageCheck.Kind kind;
    private final SemanticPath path;
    private final String value;

    /**
     * The account number, the folded invoice number in small letters, the date or the amount
     * to look for.
     */
    private String iban;
    private int[] number;
    private LocalDate date;
    private BigDecimal amount;

    /**
     * Of the first day of an invoicing period its last day, and of the last day its first:
     * a page may write the two as one range.
     */
    private LocalDate partner;
    /** Whether the invoicing period is one or more whole months of the calendar. */
    private boolean months;
    /**
     * Of a due date, the number of days from the invoice date to it; {@code -1} where the
     * invoice states no invoice date to count from.
     */
    private int days = -1;
    /** Whether a due date was found as a date, and whether as a payment period. */
    private boolean dated;
    private boolean byDays;
    /**
     * Of a due date that is the last day of a cash discount, the longer period the same
     * statement grants without it; {@code 0} for none.
     */
    private int granted;
    /**
     * Of a delivery date and a day of an invoicing period: where the pages name the month it
     * lies in, or a range of dates, with the reason; a page writes that in place of the day.
     */
    private PageValue nearby;
    private PageCheck.Reason nearbyReason;
    /** Whether the pages show a complete date that belongs to no value of the invoice. */
    private boolean otherDate;

    /**
     * Of an invoice number with a short word of letters joined to it, {@code 4711008/T}, the
     * folded number without it, which a page may print behind a word for the invoice number;
     * {@code null} for none.
     */
    private int[] core;
    /** Where the pages name the longer period beside a cash discount. */
    private PageOccurrence grantedAt;
    /** What the pages name in the place of the value, at most {@link #MOST_READINGS}. */
    private final List<PageReading> readings = new ArrayList<>();

    /** How many different values the pages may name in the place of one. */
    static final int MOST_READINGS = 3;

    /** The fewest digits of an invoice number that lets letters be joined to it. */
    static final int FEWEST_DIGITS = 4;

    /** The most letters joined to an invoice number that leave it the same number. */
    static final int MOST_LETTERS = 3;

    private final List<PageOccurrence> occurrences = new ArrayList<>();
    private final Set<Long> places = new HashSet<>();
    private final Set<String> otherIbans = new LinkedHashSet<>();
    private final Set<String> siblings = new LinkedHashSet<>();
    private int count;
    private boolean invisible;
    private PageCheck.Reason nearly;

    private PageValue(PageCheck.Kind kind, SemanticPath path, String value) {
        this.kind = kind;
        this.path = path;
        this.value = value.length() <= LONGEST_SHOWN ? value
                : value.substring(0, Character.isHighSurrogate(value.charAt(LONGEST_SHOWN - 2))
                        ? LONGEST_SHOWN - 2 : LONGEST_SHOWN - 1) + '\u2026';
    }

    /**
     * The values of an invoice, and what else of it the comparison needs to know.
     *
     * @param values     the values to look for, in the order a report shows them
     * @param currency   the currency code of the invoice
     * @param knownIbans the account numbers the invoice names, to pay to or from
     * @param complete   whether every value is looked for, or a bound cut them
     * @param dates      every date the invoice states, those of its lines included
     */
    record All(List<PageValue> values, String currency, Set<String> knownIbans,
               boolean complete, Set<LocalDate> dates) {
    }

    /**
     * Collects the values a page check looks for, in the order a report shows them.
     *
     * <p>A zero is not looked for: a page that has nothing to say about VAT says nothing,
     * and that is no difference. Where the invoice has one VAT breakdown and its amount is
     * the total, the total stands for both, because a page writes it once.
     */
    static All of(SemanticDocument invoice) {
        List<List<PageValue>> byKind = new ArrayList<>();
        for (int i = 0; i < PageCheck.Kind.values().length; i++) {
            byKind.add(new ArrayList<>());
        }
        Set<String> known = new HashSet<>();
        Set<LocalDate> dates = new HashSet<>();
        String currency = "";
        int breakdowns = 0;
        boolean complete = true;
        for (Map.Entry<SemanticPath, SemanticValue> entry : invoice.values().entrySet()) {
            SemanticPath path = entry.getKey();
            String term = path.term();
            PageCheck.Kind kind = kind(term);
            if (path.hasExtensionSegment()) {
                continue;
            }
            if (DATE_TERMS.contains(term) && dates.size() < MOST_DATES) {
                date(entry.getValue().content().strip()).ifPresent(dates::add);
            }
            if (kind == null && !"BT-5".equals(term) && !"BT-91".equals(term)) {
                continue;
            }
            String content = entry.getValue().content().strip();
            breakdowns += kind == PageCheck.Kind.VAT_AMOUNT ? 1 : 0;
            if ("BT-5".equals(term)) {
                currency = content.toUpperCase(Locale.ROOT);
            } else if ("BT-91".equals(term) || "BT-84".equals(term)) {
                String iban = Ibans.of(content);
                if (iban != null) {
                    known.add(iban);
                }
            }
            PageValue value = kind == null || content.isEmpty() ? null
                    : of(kind, path, content);
            if (value != null) {
                List<PageValue> same = byKind.get(kind.ordinal());
                if (same.size() < MAX_VALUES / 4) {
                    same.add(value);
                } else {
                    complete = false;
                }
            }
        }
        List<PageValue> amounts = byKind.get(PageCheck.Kind.VAT_AMOUNT.ordinal());
        List<PageValue> totals = byKind.get(PageCheck.Kind.VAT_TOTAL.ordinal());
        if (breakdowns == 1 && amounts.size() == 1 && totals.size() == 1
                && amounts.get(0).amount != null
                && amounts.get(0).amount.equals(totals.get(0).amount)) {
            amounts.clear();
        }
        pair(byKind.get(PageCheck.Kind.PERIOD_START.ordinal()),
                byKind.get(PageCheck.Kind.PERIOD_END.ordinal()));
        count(byKind.get(PageCheck.Kind.INVOICE_DATE.ordinal()),
                byKind.get(PageCheck.Kind.DUE_DATE.ordinal()));
        return new All(ORDER.stream().flatMap(kind -> byKind.get(kind.ordinal()).stream())
                .toList(), currency, known, complete, Set.copyOf(dates));
    }

    private static Optional<LocalDate> date(String content) {
        try {
            return Optional.of(LocalDate.parse(content));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    /**
     * Tells the two days of the invoicing period of each other, and whether they make whole
     * months, which a page may name by the month alone.
     */
    private static void pair(List<PageValue> starts, List<PageValue> ends) {
        if (starts.size() != 1 || ends.size() != 1) {
            return;
        }
        PageValue start = starts.get(0);
        PageValue end = ends.get(0);
        if (start.date == null || end.date == null || end.date.isBefore(start.date)) {
            return;
        }
        start.partner = end.date;
        end.partner = start.date;
        boolean whole = start.date.getDayOfMonth() == 1
                && end.date.getDayOfMonth() == end.date.lengthOfMonth();
        start.months = whole;
        end.months = whole;
    }

    /** Counts the days from the invoice date to the due date, on the calendar. */
    private static void count(List<PageValue> issued, List<PageValue> due) {
        if (issued.size() != 1 || issued.get(0).date == null) {
            return;
        }
        for (PageValue value : due) {
            if (value.date != null) {
                long between = ChronoUnit.DAYS.between(issued.get(0).date, value.date);
                value.days = between < 0 || between > LONGEST_PERIOD ? -1 : (int) between;
            }
        }
    }

    private static PageCheck.Kind kind(String term) {
        return switch (term) {
            case "BT-84" -> PageCheck.Kind.IBAN;
            case "BT-1" -> PageCheck.Kind.INVOICE_NUMBER;
            case "BT-2" -> PageCheck.Kind.INVOICE_DATE;
            case "BT-109" -> PageCheck.Kind.NET_TOTAL;
            case "BT-112" -> PageCheck.Kind.GROSS_TOTAL;
            case "BT-115" -> PageCheck.Kind.AMOUNT_DUE;
            case "BT-110" -> PageCheck.Kind.VAT_TOTAL;
            case "BT-117" -> PageCheck.Kind.VAT_AMOUNT;
            case "BT-119" -> PageCheck.Kind.VAT_RATE;
            case "BT-72" -> PageCheck.Kind.DELIVERY_DATE;
            case "BT-73" -> PageCheck.Kind.PERIOD_START;
            case "BT-74" -> PageCheck.Kind.PERIOD_END;
            case "BT-9" -> PageCheck.Kind.DUE_DATE;
            default -> null;
        };
    }

    /** Returns the value to look for, {@code null} for a zero. */
    private static PageValue of(PageCheck.Kind kind, SemanticPath path, String content) {
        PageValue value = new PageValue(kind, path, content);
        switch (kind) {
            case IBAN -> value.iban = Ibans.of(content);
            case INVOICE_NUMBER -> {
                int[] number = content.length() > 2 * LONGEST_NUMBER ? new int[0]
                        : Arrays.stream(GlyphText.compact(content))
                                .map(Character::toLowerCase).toArray();
                value.number = number.length == 0 || number.length > LONGEST_NUMBER ? null
                        : number;
                value.core = value.number == null ? null : core(value.number);
            }
            case INVOICE_DATE, DELIVERY_DATE, PERIOD_START, PERIOD_END, DUE_DATE ->
                    // No date, so none to look for: the structural layers say so.
                    value.date = date(content).orElse(null);
            default -> {
                BigDecimal amount = decimal(content);
                if (amount != null && amount.signum() == 0) {
                    return null;
                }
                value.amount = amount;
            }
        }
        return value;
    }

    /**
     * Returns an invoice number without a short word of letters joined to either end of it,
     * {@code 4711008} of {@code 4711008/t} and of {@code re-4711008}; {@code null} where it has
     * no such word or too few digits to be told from other numbers without it.
     */
    private static int[] core(int[] number) {
        int from = 0;
        int to = number.length;
        int letters = 0;
        while (letters < number.length && Character.isLetter(number[letters])) {
            letters++;
        }
        if (letters >= 1 && letters <= MOST_LETTERS && letters + 1 < number.length
                && isJoint(number[letters]) && Character.isLetterOrDigit(number[letters + 1])) {
            from = letters + 1;
        }
        int back = 0;
        while (back < to - from && Character.isLetter(number[to - 1 - back])) {
            back++;
        }
        if (back >= 1 && back <= MOST_LETTERS && to - back - 1 > from
                && isJoint(number[to - back - 1])
                && Character.isLetterOrDigit(number[to - back - 2])) {
            to = to - back - 1;
        }
        if (from == 0 && to == number.length) {
            return null;
        }
        int[] core = Arrays.copyOfRange(number, from, to);
        return Arrays.stream(core).filter(Character::isDigit).count() >= FEWEST_DIGITS
                && Arrays.stream(core).noneMatch(Character::isLetter) ? core : null;
    }

    /** Tells whether a sign joins the parts of an invoice number: {@code / - _ .}. */
    static boolean isJoint(int c) {
        return c == '/' || c == '-' || c == '_' || c == '.';
    }

    /** Returns an amount without its sign, {@code null} for what no page writes out. */
    private static BigDecimal decimal(String content) {
        if (content.length() > MOST_DIGITS + MOST_DECIMALS) {
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(content).abs();
            if (amount.signum() == 0) {
                return BigDecimal.ZERO;
            }
            amount = amount.stripTrailingZeros();
            long digits = (long) amount.precision() - amount.scale();
            return digits > MOST_DIGITS || amount.scale() > MOST_DECIMALS ? null : amount;
        } catch (ArithmeticException | NumberFormatException e) {
            return null;
        }
    }

    /** Tells whether the invoice states something a page can be asked for. */
    boolean isComparable() {
        return iban != null || number != null || date != null || amount != null;
    }

    PageCheck.Kind kind() {
        return kind;
    }

    String iban() {
        return iban;
    }

    int[] number() {
        return number;
    }

    /** Returns the invoice number without the letters joined to it, {@code null} for none. */
    int[] core() {
        return core;
    }

    /**
     * Tells whether the invoice number has digits enough that a short word of letters joined
     * to it on a page leaves it the same number.
     */
    boolean takesLetters() {
        return number != null
                && Arrays.stream(number).filter(Character::isDigit).count() >= FEWEST_DIGITS;
    }

    /**
     * Notes what the pages name in the place of the value. The value itself, and one that was
     * named before, is not noted again.
     */
    void reading(PageReading reading) {
        if (readings.size() >= MOST_READINGS || reading.value().equals(value)
                || readings.stream().anyMatch(other -> other.value().equals(reading.value()))) {
            return;
        }
        readings.add(reading);
    }

    /** Notes where the pages name the longer period beside a cash discount. */
    void grantedAt(PageOccurrence occurrence) {
        if (grantedAt == null) {
            grantedAt = occurrence;
        }
    }

    LocalDate date() {
        return date;
    }

    BigDecimal amount() {
        return amount;
    }

    /** Returns the other day of the invoicing period, {@code null} for none. */
    LocalDate partner() {
        return partner;
    }

    /** Tells whether the invoicing period is one or more whole months. */
    boolean months() {
        return months;
    }

    /**
     * Tells whether the value is a time of supply a page may state by its month: a delivery
     * date, and a day of an invoicing period that lies within one month and is not the whole
     * of it. The month of a whole month is the period itself, and no stand-in.
     */
    boolean byMonth() {
        return date != null && (kind == PageCheck.Kind.DELIVERY_DATE
                || isPeriod() && !months && partner != null
                        && partner.getYear() == date.getYear()
                        && partner.getMonthValue() == date.getMonthValue());
    }

    /** Tells whether the value is a time of supply: the delivery date, or a day of a period. */
    boolean isSupply() {
        return kind == PageCheck.Kind.DELIVERY_DATE || isPeriod();
    }

    private boolean isPeriod() {
        return kind == PageCheck.Kind.PERIOD_START || kind == PageCheck.Kind.PERIOD_END;
    }

    /**
     * Returns what counts the places where the pages state the value in another way than
     * the date, the month or a range it lies in.
     *
     * @param how how the pages state it; of two ways the first that was met is reported
     */
    PageValue nearby(PageCheck.Reason how) {
        if (nearby == null) {
            nearby = new PageValue(kind, path, value);
        }
        if (nearbyReason == null) {
            nearbyReason = how;
        }
        return nearby;
    }

    /** Notes that the pages show a complete date that belongs to no value of the invoice. */
    void otherDate() {
        otherDate = true;
    }

    /**
     * Returns the days from the invoice date to the due date, {@code -1} where they cannot be
     * counted.
     */
    int days() {
        return days;
    }

    /** Tells whether the due date is the invoice date, so that it says nothing of its own. */
    boolean isInvoiceDay() {
        return kind == PageCheck.Kind.DUE_DATE && days == 0;
    }

    /** Notes that the value stands on a page as a date. */
    void dated() {
        dated = true;
    }

    /** Notes that the due date stands on a page as a payment period in days. */
    void byDays() {
        byDays = true;
    }

    /** Notes that the due date ends a cash discount the pages grant a longer period beside. */
    void discounted(int longer) {
        if (granted == 0) {
            granted = longer;
        }
    }

    /** Returns the longer period beside the cash discount, {@code 0} for none. */
    int granted() {
        return granted;
    }

    /** Begins a page: the places of the page before say nothing about this one. */
    void nextPage() {
        places.clear();
        if (nearby != null) {
            nearby.nextPage();
        }
    }

    /**
     * Counts a place of the page that is being read, once however often it is met.
     *
     * @param first the first of its glyphs
     * @param last  the last of its glyphs
     * @param most  how many places are kept
     * @return whether the caller is to keep the place with {@link #keep}
     */
    boolean counts(int first, int last, int most) {
        if (count >= PageCheckReport.MAX_COUNT
                || !places.add((long) Math.min(first, last) << 32 | Math.max(first, last))) {
            return false;
        }
        count++;
        return count <= most;
    }

    void keep(PageOccurrence occurrence) {
        occurrences.add(occurrence);
    }

    boolean found() {
        return count > 0;
    }

    /** Notes that the value stands on a page where nobody sees it. */
    void invisible() {
        invisible = true;
    }

    /**
     * Notes that something stands on a page that may be the value and cannot be told: a rate
     * without its percent sign, a whole amount without a currency, a day and a year with a
     * month nobody knows here.
     *
     * @param why what keeps it from being told; the first of several is reported
     */
    void nearly(PageCheck.Reason why) {
        if (nearly == null) {
            nearly = why;
        }
    }

    /** Notes an account number the invoice does not know. */
    void other(String other) {
        if (otherIbans.size() < 10) {
            otherIbans.add(other);
        }
    }

    /** Notes an account number of the invoice that stands on a page, this or another one. */
    void sibling(String iban) {
        if (!iban.equals(this.iban) && siblings.size() < 10) {
            siblings.add(iban);
        }
    }

    /** Returns the other accounts of the invoice the pages name. */
    List<String> siblings() {
        return List.copyOf(siblings);
    }

    /** Returns how many characters the shortest way to write the value takes. */
    int shortest() {
        return switch (kind) {
            case IBAN -> iban == null ? 0 : iban.length();
            case INVOICE_NUMBER -> number.length;
            case INVOICE_DATE, DELIVERY_DATE, PERIOD_START, PERIOD_END, DUE_DATE -> 6;
            default -> Math.max(1, amount.precision());
        };
    }

    /**
     * Returns the result for this value.
     *
     * @param blind why a value that was not found is not missing, or {@code null} where all
     *              text of the pages was read
     * @param drawn whether the pages show pictures or drawings, in which a letterhead may
     *              carry the account number
     */
    PageCheck result(PageCheck.Reason blind, boolean drawn) {
        if (kind == PageCheck.Kind.DUE_DATE) {
            return due(blind);
        }
        if (!found() && nearby != null && nearby.found()) {
            return nearby.check(PageCheck.Status.FOUND, nearbyReason);
        }
        PageCheck.Status status = PageCheck.Status.FOUND;
        PageCheck.Reason reason = null;
        if (!found()) {
            // Where the text names an account, the one that is missing is in no picture.
            boolean pictured = siblings.isEmpty();
            reason = !isComparable() ? kind == PageCheck.Kind.IBAN
                    ? PageCheck.Reason.NOT_AN_IBAN : PageCheck.Reason.NOT_A_VALUE
                    // Another account was read. What was not read does not take that back.
                    : !otherIbans.isEmpty() ? null
                    : blind != null && (pictured || blind != PageCheck.Reason.IN_A_PICTURE)
                            ? blind
                    : nearly != null ? nearly
                    : drawn && kind == PageCheck.Kind.IBAN && !invisible && pictured
                            ? PageCheck.Reason.IN_A_PICTURE : null;
            if (reason == null && !invisible && isSupply() && isComparable() && !otherDate) {
                // All text was read, or the reason would say otherwise, and it names no other
                // time of supply: "siehe Lieferschein", "KW 50", or nothing at all.
                reason = PageCheck.Reason.NO_OTHER_DATE;
            }
            status = reason == null ? PageCheck.Status.MISSING : PageCheck.Status.NOT_COMPARED;
            if (reason == null && invisible) {
                reason = PageCheck.Reason.INVISIBLE;
            }
        }
        return check(status, reason);
    }

    /**
     * Returns the result for a due date. Pages state the terms of payment in many ways, and
     * only two of them say something about the date: the date itself, and a number of days
     * from the invoice date. What else a page says is no difference, so a due date that is
     * not found is not compared, and only a date that ends a cash discount the pages extend
     * is missing.
     */
    private PageCheck due(PageCheck.Reason blind) {
        if (isInvoiceDay()) {
            return check(PageCheck.Status.NOT_COMPARED, PageCheck.Reason.INVOICE_DAY);
        }
        if (dated && found()) {
            return check(PageCheck.Status.FOUND, null);
        }
        if (byDays && found()) {
            return check(PageCheck.Status.FOUND, PageCheck.Reason.PAYMENT_PERIOD);
        }
        if (granted > 0) {
            return check(PageCheck.Status.MISSING, PageCheck.Reason.CASH_DISCOUNT);
        }
        return check(PageCheck.Status.NOT_COMPARED, !isComparable()
                ? PageCheck.Reason.NOT_A_VALUE : blind != null ? blind
                        : nearly != null ? nearly : PageCheck.Reason.NO_PAYMENT_PERIOD);
    }

    private PageCheck check(PageCheck.Status status, PageCheck.Reason reason) {
        List<PageOccurrence> inOrder = new ArrayList<>(
                status == PageCheck.Status.FOUND ? occurrences : List.of());
        inOrder.sort((one, other) -> Integer.compare(one.page(), other.page()));
        return new PageCheck(kind, path, value, status, Optional.ofNullable(reason),
                status == PageCheck.Status.FOUND ? count : 0, inOrder, List.copyOf(otherIbans),
                status == PageCheck.Status.FOUND ? List.of() : onPage(reason),
                kind == PageCheck.Kind.DUE_DATE && days >= 0 ? OptionalInt.of(days)
                        : OptionalInt.empty(),
                pageDays(status, reason));
    }

    /**
     * Returns what the pages name in the place of a value that was not found: of a due date
     * that ends a cash discount first the day the pages grant without it, then what a word
     * for the value names, in the order of the pages.
     */
    private List<PageReading> onPage(PageCheck.Reason reason) {
        List<PageReading> named = new ArrayList<>(MOST_READINGS);
        if (reason == PageCheck.Reason.CASH_DISCOUNT && grantedAt != null && days >= 0
                && date != null) {
            named.add(new PageReading(date.minusDays(days).plusDays(granted).toString(),
                    grantedAt.text(), grantedAt.page(), grantedAt.boxes()));
        }
        List<PageReading> inOrder = new ArrayList<>(readings);
        inOrder.sort((one, other) -> Integer.compare(one.page(), other.page()));
        for (PageReading reading : inOrder) {
            if (named.size() < MOST_READINGS && named.stream()
                    .noneMatch(other -> other.value().equals(reading.value()))) {
                named.add(reading);
            }
        }
        return List.copyOf(named);
    }

    /** Returns the days of the period the pages name for a due date, where they name one. */
    private OptionalInt pageDays(PageCheck.Status status, PageCheck.Reason reason) {
        if (kind != PageCheck.Kind.DUE_DATE) {
            return OptionalInt.empty();
        }
        if (status == PageCheck.Status.FOUND && reason == PageCheck.Reason.PAYMENT_PERIOD) {
            return OptionalInt.of(days);
        }
        return reason == PageCheck.Reason.CASH_DISCOUNT ? OptionalInt.of(granted)
                : OptionalInt.empty();
    }
}

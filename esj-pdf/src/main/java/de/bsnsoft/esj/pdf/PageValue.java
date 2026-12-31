package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * One value of the invoice while the pages are being read, with what was found so far.
 */
final class PageValue {

    /** How many values of one invoice are looked for; it has a dozen. */
    static final int MAX_VALUES = 200;

    /** How much of what the invoice states a report shows. */
    private static final int LONGEST_SHOWN = 200;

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

    /** The values of an invoice, and what else of it the comparison needs to know. */
    record All(List<PageValue> values, String currency, Set<String> knownIbans,
               boolean complete) {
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
        String currency = "";
        int breakdowns = 0;
        boolean complete = true;
        for (Map.Entry<SemanticPath, SemanticValue> entry : invoice.values().entrySet()) {
            SemanticPath path = entry.getKey();
            String term = path.term();
            PageCheck.Kind kind = kind(term);
            if (path.hasExtensionSegment()
                    || kind == null && !"BT-5".equals(term) && !"BT-91".equals(term)) {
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
        return new All(byKind.stream().flatMap(List::stream).toList(), currency, known,
                complete);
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
            }
            case INVOICE_DATE -> {
                try {
                    value.date = LocalDate.parse(content);
                } catch (DateTimeException e) {
                    // No date, so none to look for: the structural layers say so.
                    value.date = null;
                }
            }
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

    LocalDate date() {
        return date;
    }

    BigDecimal amount() {
        return amount;
    }

    /** Begins a page: the places of the page before say nothing about this one. */
    void nextPage() {
        places.clear();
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
            case INVOICE_DATE -> 6;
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
            status = reason == null ? PageCheck.Status.MISSING : PageCheck.Status.NOT_COMPARED;
            if (reason == null && invisible) {
                reason = PageCheck.Reason.INVISIBLE;
            }
        }
        List<PageOccurrence> inOrder = new ArrayList<>(occurrences);
        inOrder.sort((one, other) -> Integer.compare(one.page(), other.page()));
        return new PageCheck(kind, path, value, status, Optional.ofNullable(reason),
                count, inOrder, List.copyOf(otherIbans));
    }
}

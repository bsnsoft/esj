package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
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

    /** The longest invoice number that is looked for. */
    private static final int LONGEST_NUMBER = 100;

    private final PageCheck.Kind kind;
    private final SemanticPath path;
    private final String value;

    /** The account number, the folded invoice number, the date or the amount to look for. */
    private String iban;
    private int[] number;
    private LocalDate date;
    private BigDecimal amount;

    private final List<PageOccurrence> occurrences = new ArrayList<>();
    private final Set<Long> places = new HashSet<>();
    private final Set<String> otherIbans = new LinkedHashSet<>();
    private int count;
    private boolean invisible;
    private boolean nearly;

    private PageValue(PageCheck.Kind kind, SemanticPath path, String value) {
        this.kind = kind;
        this.path = path;
        this.value = value;
    }

    /** The values of an invoice, and what else of it the comparison needs to know. */
    record All(List<PageValue> values, String currency, Set<String> knownIbans,
               boolean complete) {
    }

    /**
     * Collects the values a page check looks for, in the order a report shows them.
     *
     * <p>A zero is not looked for: a page that has nothing to say about VAT says nothing,
     * and that is no difference.
     */
    static All of(SemanticDocument invoice) {
        List<List<PageValue>> byKind = new ArrayList<>();
        for (int i = 0; i < PageCheck.Kind.values().length; i++) {
            byKind.add(new ArrayList<>());
        }
        Set<String> known = new HashSet<>();
        String currency = "";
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

    private static PageValue of(PageCheck.Kind kind, SemanticPath path, String content) {
        PageValue value = new PageValue(kind, path, content);
        switch (kind) {
            case IBAN -> value.iban = Ibans.of(content);
            case INVOICE_NUMBER -> {
                value.number = GlyphText.compact(content);
                if (value.number.length == 0 || value.number.length > LONGEST_NUMBER) {
                    return null;
                }
            }
            case INVOICE_DATE -> {
                try {
                    value.date = LocalDate.parse(content);
                } catch (DateTimeException e) {
                    // No date, so none to look for: the structural layers say so.
                    return null;
                }
            }
            default -> {
                try {
                    if (content.length() > 40) {
                        return null;
                    }
                    value.amount = new BigDecimal(content).abs().stripTrailingZeros();
                } catch (NumberFormatException e) {
                    return null;
                }
                if (value.amount.signum() == 0) {
                    return null;
                }
            }
        }
        return value;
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

    /** Notes that something stands on a page that may be the value and cannot be told. */
    void nearly() {
        nearly = true;
    }

    /** Notes an account number the invoice does not know. */
    void other(String other) {
        if (otherIbans.size() < 10) {
            otherIbans.add(other);
        }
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
     */
    PageCheck result(PageCheck.Reason blind) {
        PageCheck.Status status = PageCheck.Status.FOUND;
        PageCheck.Reason reason = null;
        if (!found()) {
            status = PageCheck.Status.NOT_COMPARED;
            if (kind == PageCheck.Kind.IBAN && iban == null) {
                reason = PageCheck.Reason.NOT_AN_IBAN;
            } else if (blind != null) {
                reason = blind;
            } else if (nearly) {
                reason = kind == PageCheck.Kind.VAT_RATE ? PageCheck.Reason.NO_PERCENT_SIGN
                        : PageCheck.Reason.UNKNOWN_MONTH;
            } else {
                status = PageCheck.Status.MISSING;
                reason = invisible ? PageCheck.Reason.INVISIBLE : null;
            }
        }
        List<PageOccurrence> inOrder = new ArrayList<>(occurrences);
        inOrder.sort((one, other) -> Integer.compare(one.page(), other.page()));
        return new PageCheck(kind, path, value, status, Optional.ofNullable(reason),
                count, inOrder,
                found() || iban == null ? List.of() : List.copyOf(otherIbans));
    }
}

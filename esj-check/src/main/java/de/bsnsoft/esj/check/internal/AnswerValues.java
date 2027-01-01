package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.check.AnswerLanguage;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The values of an invoice as the sentences of an answer name them: found through the paths
 * of a finding, and formatted for a person in each language.
 *
 * <p>Nothing of the invoice reaches a sentence unchanged. A value is put on one line, with
 * every character that steers a terminal or reverses the order of text written as an escape,
 * and cut to {@value #MAX_LENGTH} characters.
 */
public final class AnswerValues {

    /** The longest value a sentence names. */
    static final int MAX_LENGTH = 60;

    private static final DateTimeFormatter GERMAN_DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu");

    private final Optional<SemanticDocument> document;

    /**
     * Creates the values of one document.
     *
     * @param document the document, empty where none was read
     */
    public AnswerValues(Optional<SemanticDocument> document) {
        this.document = Objects.requireNonNull(document, "document");
    }

    /**
     * Returns the value at one path, as the document writes it.
     *
     * @param path the path
     * @return the value, empty where the document has none there
     */
    Optional<String> raw(String path) {
        if (document.isEmpty() || path.contains("*")) {
            return Optional.empty();
        }
        SemanticPath parsed;
        try {
            parsed = SemanticPath.of(path);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        SemanticValue value = document.orElseThrow().values().get(parsed);
        return value == null ? Optional.empty() : Optional.of(value.canonicalContent());
    }

    /**
     * Returns the invoice number, made safe to show.
     *
     * @return the number, empty where the invoice states none
     */
    Optional<String> number() {
        return raw("/BT-1").filter(text -> !text.isBlank()).map(AnswerValues::safe);
    }

    /**
     * Finds the path of a term that a finding is about: among the paths it names, else the
     * one value of that term within the groups it names, else the one value of the term in
     * the whole document.
     *
     * @param term  the term, such as {@code BT-117}
     * @param paths the paths of the finding
     * @return the path, empty where there is none or more than one
     */
    Optional<String> path(String term, List<String> paths) {
        for (String path : paths) {
            if (!path.contains("*") && path.endsWith("/" + term) && raw(path).isPresent()) {
                return Optional.of(path);
            }
        }
        if (document.isEmpty()) {
            return Optional.empty();
        }
        List<String> all = new ArrayList<>();
        for (SemanticPath path : document.orElseThrow().values().keySet()) {
            if (!path.isRoot() && path.isValuePath() && term.equals(path.term())
                    && !path.hasExtensionSegment()) {
                all.add(path.toString());
            }
        }
        List<String> scoped = new ArrayList<>();
        for (String path : paths) {
            int last = path.lastIndexOf('/');
            String scope = last <= 0 || path.contains("*") ? "" : path.substring(0, last);
            if (scope.isEmpty()) {
                continue;
            }
            for (String candidate : all) {
                if (candidate.startsWith(scope + "/") && !scoped.contains(candidate)) {
                    scoped.add(candidate);
                }
            }
        }
        if (scoped.size() == 1) {
            return Optional.of(scoped.get(0));
        }
        return all.size() == 1 ? Optional.of(all.get(0)) : Optional.empty();
    }

    /**
     * Returns the value of a placeholder such as {@code amount:BT-117} or
     * {@code text:BT-31|BT-63}, formatted for a language.
     *
     * @param kind     amount, percent, date, text or code
     * @param terms    the terms to try, in order
     * @param paths    the paths of the finding
     * @param language the language
     * @return the value, empty where none of the terms has one
     */
    Optional<String> placeholder(String kind, List<String> terms, List<String> paths,
                                 AnswerLanguage language) {
        for (String term : terms) {
            Optional<String> path = path(term, paths);
            if (path.isEmpty()) {
                continue;
            }
            String value = raw(path.orElseThrow()).orElseThrow();
            Optional<String> shown = switch (kind) {
                case "amount" -> decimal(value).map(number -> amount(number,
                        currency(term), language));
                case "percent" -> decimal(value).map(number -> percent(number, language));
                case "date" -> date(value).map(day -> date(day, language));
                case "text", "code" -> Optional.of(safe(value));
                default -> throw new IllegalArgumentException("no placeholder of the kind "
                        + kind);
            };
            if (shown.isPresent()) {
                return shown;
            }
        }
        return Optional.empty();
    }

    /**
     * Returns the first value a finding names, as the document writes it and made safe.
     *
     * @param paths the paths of the finding
     * @return the value, empty where none of them has one
     */
    Optional<String> first(List<String> paths) {
        return paths.stream().map(this::raw).flatMap(Optional::stream).findFirst()
                .map(AnswerValues::safe);
    }

    /**
     * Returns the currency an amount of a term is written in: the tax currency for the total
     * VAT in that currency, the invoice currency for every other amount.
     *
     * @param term the term of the amount
     * @return the currency code, empty where the invoice states none
     */
    Optional<String> currency(String term) {
        Optional<String> tax = "BT-111".equals(term) ? raw("/BT-6") : Optional.empty();
        return tax.or(() -> raw("/BT-5")).filter(code -> code.matches("[A-Z]{3}"));
    }

    /**
     * Returns the decimal of a path, where it is one.
     *
     * @param path            the path
     * @param zeroWhereAbsent whether a value the document does not state counts as zero
     * @return the number, empty where the document has none there or no decimal
     */
    Optional<BigDecimal> decimal(String path, boolean zeroWhereAbsent) {
        Optional<String> value = raw(path);
        if (value.isEmpty()) {
            return zeroWhereAbsent ? Optional.of(BigDecimal.ZERO) : Optional.empty();
        }
        return decimal(value.orElseThrow());
    }

    /**
     * Returns the sum of one term over every instance of a group.
     *
     * @param group the group, such as {@code BG-25}
     * @param term  the term below it, such as {@code BT-131}
     * @return the sum, empty where no instance states the term
     */
    Optional<BigDecimal> sum(String group, String term) {
        if (document.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal sum = BigDecimal.ZERO;
        boolean found = false;
        String start = "/" + group + "/";
        for (Map.Entry<SemanticPath, SemanticValue> entry
                : document.orElseThrow().values().entrySet()) {
            String path = entry.getKey().toString();
            if (path.startsWith(start) && path.endsWith("/" + term)
                    && path.substring(start.length()).indexOf('/')
                            == path.substring(start.length()).lastIndexOf('/')) {
                Optional<BigDecimal> number = decimal(entry.getValue().canonicalContent());
                if (number.isEmpty()) {
                    return Optional.empty();
                }
                sum = sum.add(number.orElseThrow());
                found = true;
            }
        }
        return found ? Optional.of(sum) : Optional.empty();
    }

    /**
     * Formats an amount: {@code 1.100,00 EUR} in German, {@code 1,100.00 EUR} in English.
     *
     * @param number   the amount
     * @param currency the currency, where known
     * @param language the language
     * @return the amount
     */
    static String amount(BigDecimal number, Optional<String> currency, AnswerLanguage language) {
        BigDecimal scaled = number.scale() < 2 ? number.setScale(2, RoundingMode.UNNECESSARY)
                : number;
        DecimalFormat format = format(language);
        format.setMinimumFractionDigits(scaled.scale());
        format.setMaximumFractionDigits(scaled.scale());
        format.setGroupingUsed(true);
        return format.format(scaled) + currency.map(code -> " " + code).orElse("");
    }

    /**
     * Formats a percentage: {@code 19 %} in German, {@code 19%} in English.
     *
     * @param number   the rate
     * @param language the language
     * @return the rate
     */
    static String percent(BigDecimal number, AnswerLanguage language) {
        BigDecimal plain = number.stripTrailingZeros();
        if (plain.scale() < 0) {
            plain = plain.setScale(0, RoundingMode.UNNECESSARY);
        }
        DecimalFormat format = format(language);
        format.setMinimumFractionDigits(plain.scale());
        format.setMaximumFractionDigits(plain.scale());
        format.setGroupingUsed(false);
        return format.format(plain) + (language == AnswerLanguage.DE ? " %" : "%");
    }

    /**
     * Formats a date: {@code 05.01.2026} in German, {@code 2026-01-05} in English.
     *
     * @param day      the date
     * @param language the language
     * @return the date
     */
    static String date(LocalDate day, AnswerLanguage language) {
        return language == AnswerLanguage.DE ? GERMAN_DATE.format(day) : day.toString();
    }

    /**
     * Formats a value of a page check, whose kind says what it is.
     *
     * @param kind     the token of the kind of value
     * @param value    the value as the XML carries it
     * @param currency the currency of the invoice, where known
     * @param language the language
     * @return the value
     */
    static String pageValue(String kind, String value, Optional<String> currency,
                            AnswerLanguage language) {
        Function<String, String> fallback = AnswerValues::safe;
        return switch (kind) {
            case "net-total", "gross-total", "amount-due", "vat-total", "vat-amount" ->
                    decimal(value).map(number -> amount(number, currency, language))
                            .orElseGet(() -> fallback.apply(value));
            case "vat-rate" -> decimal(value).map(number -> percent(number, language))
                    .orElseGet(() -> fallback.apply(value));
            case "invoice-date", "delivery-date", "period-start", "period-end", "due-date" ->
                    date(value).map(day -> date(day, language))
                            .orElseGet(() -> fallback.apply(value));
            default -> fallback.apply(value);
        };
    }

    private static DecimalFormat format(AnswerLanguage language) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.ROOT);
        symbols.setDecimalSeparator(language == AnswerLanguage.DE ? ',' : '.');
        symbols.setGroupingSeparator(language == AnswerLanguage.DE ? '.' : ',');
        symbols.setMinusSign('-');
        DecimalFormat format = new DecimalFormat("#,##0", symbols);
        format.setRoundingMode(RoundingMode.UNNECESSARY);
        return format;
    }

    static Optional<BigDecimal> decimal(String text) {
        if (!text.matches("-?[0-9]{1,40}(\\.[0-9]{1,20})?")) {
            return Optional.empty();
        }
        return Optional.of(new BigDecimal(text));
    }

    private static Optional<LocalDate> date(String text) {
        try {
            return Optional.of(LocalDate.parse(text));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    /**
     * Returns a value of the invoice as a sentence may name it: on one line, with the
     * characters that steer a terminal or the order of text escaped, and cut.
     *
     * @param text the value
     * @return the value, safe to show
     */
    static String safe(String text) {
        String line = ValueText.oneLine(text.strip());
        if (line.codePointCount(0, line.length()) <= MAX_LENGTH) {
            return line;
        }
        return line.substring(0, line.offsetByCodePoints(0, MAX_LENGTH - 1)) + "…";
    }
}

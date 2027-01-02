package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticType;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.check.AnswerLanguage;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.model.MinorUnits;
import de.bsnsoft.esj.model.Term;
import de.bsnsoft.esj.rules.RulePackSource;
import de.bsnsoft.esj.rules.RulePackSources;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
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
import java.util.OptionalInt;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /** The space between a number and its currency or its percent sign, which never breaks. */
    static final String NBSP = "\u00a0";

    /** The start of the path of a VAT breakdown, which may name a currency of its own. */
    private static final Pattern BREAKDOWN = Pattern.compile("/BG-23/\\d+/");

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

    /** The German names of the mandatory terms, from the data of this module. */
    private static final Properties GERMAN_NAMES = germanNames();

    /** The form of a VAT number by country, from the data of this module. */
    private static final Properties VAT_FORMS = properties("vat-forms.properties");

    /** The form of a VAT number shown where the country of the party is not known. */
    private static final String DEFAULT_VAT_FORM = "DE123456789";

    /** The code list of a term that names a currency, as the registry writes it. */
    private static final String CURRENCIES = "ISO 4217 alpha-3";

    /** The VAT numbers of the three parties, with the path of each one's country. */
    private static final Map<String, String> VAT_COUNTRY = Map.of(
            "/BG-4/BT-31", "/BG-4/BG-5/BT-40",
            "/BG-7/BT-48", "/BG-7/BG-8/BT-55",
            "/BG-11/BT-63", "/BG-11/BG-12/BT-69");

    /**
     * Returns the German names: those of the 2017 edition, and those the 2026 edition adds
     * where the build carries that edition, which lie in a file of their own.
     */
    private static Properties germanNames() {
        Properties names = properties("term-names-de.properties");
        if (Registry.editionKeys().contains("2026")) {
            names.putAll(properties("term-names-de-2026.properties"));
        }
        return names;
    }

    private static Properties properties(String name) {
        Properties properties = new Properties();
        try (InputStream in = AnswerValues.class.getResourceAsStream(
                "/de/bsnsoft/esj/check/answer/" + name)) {
            if (in == null) {
                throw new IllegalStateException("the data file " + name + " is missing");
            }
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return properties;
    }

    /**
     * Returns the name of a business term or group for a person: the German name of this
     * module or the English name of the registry of the document.
     *
     * @param id       the term, such as {@code BT-44}
     * @param language the language
     * @return the name, or the identifier where nothing names the term
     */
    String termName(String id, AnswerLanguage language) {
        if (language == AnswerLanguage.DE && GERMAN_NAMES.containsKey(id)) {
            return GERMAN_NAMES.getProperty(id);
        }
        Registry registry = document.flatMap(found -> Registry.forSemanticModel(
                found.semanticModel())).orElseGet(Registry::en16931);
        return registry.term(id).map(Term::name).map(AnswerValues::plainName).orElse(id);
    }

    /** The names of the terms a rule on decimals is about, in both languages. */
    private static final Map<AnswerLanguage, Properties> AMOUNT_NAMES = amountNames();

    /**
     * Returns the names of the terms a rule on decimals is about: those of the 2017 edition,
     * and those the 2026 edition adds where the build carries that edition, which lie in
     * files of their own.
     */
    private static Map<AnswerLanguage, Properties> amountNames() {
        Map<AnswerLanguage, Properties> names = new java.util.EnumMap<>(AnswerLanguage.class);
        for (AnswerLanguage language : AnswerLanguage.values()) {
            String tag = language.name().toLowerCase(Locale.ROOT);
            Properties found = properties("amount-names-" + tag + ".properties");
            if (Registry.editionKeys().contains("2026")) {
                found.putAll(properties("amount-names-" + tag + "-2026.properties"));
            }
            names.put(language, found);
        }
        return names;
    }

    /**
     * Returns the name of a term a rule on decimals is about, as a sentence writes it after
     * a verb: {@code der Nettobetrag einer Position}, or within one line just
     * {@code der Nettobetrag}.
     *
     * @param id       the term, such as {@code BT-131}
     * @param language the language
     * @param inLine   whether the sentence has already named the line
     * @return the name, empty where this module names the term not
     */
    static Optional<String> amountName(String id, AnswerLanguage language, boolean inLine) {
        Properties names = AMOUNT_NAMES.get(language);
        String name = inLine ? names.getProperty(id + ".line", names.getProperty(id))
                : names.getProperty(id);
        return Optional.ofNullable(name);
    }

    /**
     * Returns the term a rule on decimals is about: the last term of the paths it names,
     * else the first term the rule pack of the edition states for the rule; a second one,
     * where the rule has it, is the currency the amount is bound by.
     *
     * @param code  the rule, such as {@code BR-DEC-23}
     * @param paths the paths of the finding
     * @return the term, empty where neither names one
     */
    Optional<String> decimalTerm(String code, List<String> paths) {
        for (String path : paths) {
            String last = path.substring(path.lastIndexOf('/') + 1);
            if (last.matches("BT-[0-9]+")) {
                return Optional.of(last);
            }
        }
        Optional<Registry> registry = document.flatMap(found -> Registry.forSemanticModel(
                found.semanticModel()));
        try {
            return registry.flatMap(RulePackSources::forRegistry)
                    .flatMap(source -> source.pack().rules().stream()
                            .filter(rule -> rule.id().equals(code))
                            .filter(rule -> !rule.terms().isEmpty())
                            .map(rule -> rule.terms().get(0))
                            .findFirst());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * Finds the value a rule on decimals is about: the one of the paths a finding names that
     * the document has, else the first value of the term in the document that has more
     * decimals than its edition allows.
     *
     * @param term  the term, such as {@code BT-131}
     * @param paths the paths of the finding
     * @return the path, empty where none is found
     */
    Optional<String> decimalPath(String term, List<String> paths) {
        for (String path : paths) {
            if (!path.contains("*") && path.endsWith("/" + term) && raw(path).isPresent()) {
                return Optional.of(path);
            }
        }
        if (document.isEmpty()) {
            return Optional.empty();
        }
        for (Map.Entry<SemanticPath, SemanticValue> entry
                : document.orElseThrow().values().entrySet()) {
            SemanticPath path = entry.getKey();
            if (path.isRoot() || !path.isValuePath() || !term.equals(path.term())
                    || path.hasExtensionSegment()) {
                continue;
            }
            Optional<BigDecimal> number = decimal(entry.getValue().canonicalContent());
            OptionalInt allowed = fractionDigits(List.of(path.toString()));
            if (number.isPresent() && allowed.isPresent()
                    && Math.max(0, number.orElseThrow().scale()) > allowed.getAsInt()) {
                return Optional.of(path.toString());
            }
        }
        return Optional.empty();
    }

    /** Whether a term has a German name in this module, for the test of completeness. */
    static boolean hasGermanName(String id) {
        return GERMAN_NAMES.containsKey(id);
    }

    /** A group is named in capitals in the registry; a sentence writes it as a name. */
    private static String plainName(String name) {
        if (!name.equals(name.toUpperCase(Locale.ROOT))) {
            return name;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    /**
     * Returns the VAT number among the paths of a finding that does not begin with a country
     * code, made safe; the first where all of them do.
     *
     * @param paths the paths of the finding
     * @return the number, empty where none of the paths has one
     */
    Optional<String> wrongVatNumber(List<String> paths) {
        return vatPath(paths).flatMap(this::raw).map(AnswerValues::safe);
    }

    /**
     * Returns the form a VAT number takes in the country of the party it belongs to, or the
     * German form where the document names no country or one outside the European Union.
     *
     * @param paths the paths of the finding
     * @return the form, such as {@code DE123456789}
     */
    String vatForm(List<String> paths) {
        return vatPath(paths).map(VAT_COUNTRY::get).flatMap(this::raw)
                .map(code -> VAT_FORMS.getProperty(code.strip(), DEFAULT_VAT_FORM))
                .orElse(DEFAULT_VAT_FORM);
    }

    private Optional<String> vatPath(List<String> paths) {
        Set<String> countries = Set.of(Locale.getISOCountries());
        Optional<String> first = Optional.empty();
        for (String path : paths) {
            if (!VAT_COUNTRY.containsKey(path)) {
                continue;
            }
            Optional<String> value = raw(path);
            if (value.isEmpty()) {
                continue;
            }
            if (first.isEmpty()) {
                first = Optional.of(path);
            }
            String number = value.orElseThrow().strip();
            String prefix = number.length() < 2 ? number : number.substring(0, 2);
            if (!countries.contains(prefix) && !"EL".equals(prefix)) {
                return Optional.of(path);
            }
        }
        return first;
    }

    /**
     * Returns the identifier of the invoice line a finding is about, where its paths name
     * one line.
     *
     * @param paths the paths of the finding
     * @return the identifier of the line as the invoice writes it, made safe
     */
    Optional<String> line(List<String> paths) {
        for (String path : paths) {
            Matcher matcher = LINE.matcher(path);
            if (matcher.lookingAt()) {
                Optional<String> id = raw(matcher.group() + "/BT-126");
                if (id.isPresent()) {
                    return id.map(AnswerValues::safe);
                }
            }
        }
        return Optional.empty();
    }

    /** The start of a path into one invoice line. */
    private static final Pattern LINE = Pattern.compile("/BG-25/[0-9]+");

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
     * Returns the currency of the amount at a path: that of its VAT breakdown where the
     * breakdown names one of its own, else the currency of its term.
     */
    private Optional<String> currencyAt(String path, String term) {
        Matcher group = BREAKDOWN.matcher(path);
        Optional<String> own = group.lookingAt() ? raw(group.group() + "BT-184")
                .filter(code -> code.matches("[A-Z]{3}")) : Optional.empty();
        return own.or(() -> currency(term));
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
     * Returns how many fraction digits the term of the first path allows, as the registry of
     * the document states it: a number of its own, or the minor unit of the currency in use,
     * which the rule pack of the edition reads from its currency list. A value in a group
     * that names a currency of its own, as a VAT breakdown of an edition may, is bound by
     * that one, the VAT in accounting currency (BT-111) by BT-6, every other amount by BT-5.
     *
     * @param paths the paths a finding names
     * @return the number, empty where the registry, the pack or the currency leaves it open
     */
    OptionalInt fractionDigits(List<String> paths) {
        Optional<String> path = paths.stream().filter(found -> !found.contains("*")
                && found.contains("BT-")).findFirst();
        if (document.isEmpty() || path.isEmpty()) {
            return OptionalInt.empty();
        }
        String at = path.orElseThrow();
        String id = at.substring(at.lastIndexOf('/') + 1);
        Optional<Registry> registry = Registry.forSemanticModel(
                document.orElseThrow().semanticModel());
        Optional<Term> term = registry.flatMap(found -> found.term(id));
        if (term.isEmpty()) {
            return OptionalInt.empty();
        }
        if (term.orElseThrow().maxDecimals().isPresent()) {
            return term.orElseThrow().maxDecimals();
        }
        if (term.orElseThrow().maxDecimalsRule().isEmpty()) {
            return OptionalInt.empty();
        }
        String group = at.substring(0, at.lastIndexOf('/'));
        Optional<String> breakdown = term.orElseThrow().parent().stream()
                .flatMap(parent -> registry.orElseThrow().children(parent).stream())
                .filter(sibling -> sibling.codeList().filter(CURRENCIES::equals).isPresent())
                .findFirst()
                .flatMap(sibling -> raw(group + "/" + sibling.id()));
        Optional<String> currency = breakdown.or(() -> currency(id))
                .filter(code -> code.matches("[A-Z]{3}"));
        Optional<MinorUnits> units = registry.flatMap(RulePackSources::forRegistry)
                .flatMap(RulePackSource::currencyMinorUnits);
        if (currency.isEmpty() || units.isEmpty()) {
            return OptionalInt.empty();
        }
        try {
            return units.orElseThrow().fractionDigits(term.orElseThrow(), currency.orElseThrow());
        } catch (IllegalArgumentException e) {
            return OptionalInt.empty();
        }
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
        return format.format(scaled) + currency.map(code -> NBSP + code).orElse("");
    }

    /**
     * Returns the first value a finding names as a number of the language, with every
     * decimal it has: an amount with its currency, a percentage with its sign, any other
     * number bare. A value that is no number is given as the document writes it.
     *
     * @param paths    the paths of the finding
     * @param language the language
     * @return the value, empty where none of the paths has one
     */
    Optional<String> exact(List<String> paths, AnswerLanguage language) {
        for (String path : paths) {
            Optional<String> raw = raw(path);
            if (raw.isEmpty()) {
                continue;
            }
            Optional<BigDecimal> number = decimal(raw.orElseThrow());
            if (number.isEmpty()) {
                return Optional.of(safe(raw.orElseThrow()));
            }
            String id = path.substring(path.lastIndexOf('/') + 1);
            Optional<SemanticType> type = document.flatMap(found -> Registry.forSemanticModel(
                    found.semanticModel())).flatMap(registry -> registry.term(id))
                    .flatMap(Term::datatype);
            DecimalFormat format = format(language);
            BigDecimal value = number.orElseThrow();
            format.setMinimumFractionDigits(Math.max(0, value.scale()));
            format.setMaximumFractionDigits(Math.max(0, value.scale()));
            format.setGroupingUsed(true);
            String shown = format.format(value);
            return Optional.of(switch (type.orElse(SemanticType.QUANTITY)) {
                case AMOUNT, UNIT_PRICE_AMOUNT -> shown + currencyAt(path, id)
                        .map(code -> NBSP + code).orElse("");
                case PERCENTAGE -> shown + NBSP + "%";
                default -> shown;
            });
        }
        return Optional.empty();
    }

    /**
     * Formats a percentage: {@code 19 %} in German and {@code 19 %} in English, with a
     * no-break space before the sign.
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
        return format.format(plain) + NBSP + "%";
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

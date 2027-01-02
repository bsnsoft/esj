package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.check.AnswerKind;
import de.bsnsoft.esj.check.AnswerLanguage;
import de.bsnsoft.esj.check.AnswerText;
import de.bsnsoft.esj.check.NoInvoiceReason;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words of the answer: one file per language, read once.
 *
 * <p>The sentences are data and not code, so that they can be read and corrected without
 * reading Java. A placeholder in braces is filled by whoever asks for the sentence; a
 * sentence with a placeholder that cannot be filled is not given at all, and the caller
 * falls back to the key {@code .plain}.
 */
public final class Sentences {

    /** A placeholder: a name in braces. */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z0-9:|.-]+)\\}");

    private static final Map<AnswerLanguage, Properties> FILES = load();

    private Sentences() {
    }

    private static Map<AnswerLanguage, Properties> load() {
        Map<AnswerLanguage, Properties> files = new EnumMap<>(AnswerLanguage.class);
        for (AnswerLanguage language : AnswerLanguage.values()) {
            String name = "/de/bsnsoft/esj/check/answer/sentences-" + language.tag()
                    + ".properties";
            Properties properties = new Properties();
            try (InputStream in = Sentences.class.getResourceAsStream(name)) {
                if (in == null) {
                    throw new IllegalStateException(name + " is missing from the build");
                }
                properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            files.put(language, properties);
        }
        return files;
    }

    /**
     * Returns the keys of the file of one language.
     *
     * @param language the language
     * @return the keys, sorted
     */
    public static Set<String> keys(AnswerLanguage language) {
        return new TreeSet<>(FILES.get(language).stringPropertyNames());
    }

    /**
     * Returns the template of one key, as the file writes it.
     *
     * @param language the language
     * @param key      the key
     * @return the template, empty where the file has none
     */
    public static Optional<String> template(AnswerLanguage language, String key) {
        return Optional.ofNullable(FILES.get(language).getProperty(key)).map(String::strip);
    }

    /**
     * Tells whether a key is in the files.
     *
     * @param key the key
     * @return whether the German file has it; the test keeps both files equal
     */
    public static boolean has(String key) {
        return template(AnswerLanguage.DE, key).isPresent();
    }

    /**
     * Returns the text of a key without placeholders.
     *
     * @param key the key
     * @return the text
     * @throws IllegalStateException where the key is missing or has a placeholder
     */
    public static AnswerText text(String key) {
        return fill(key, (name, language) -> Optional.empty())
                .orElseThrow(() -> new IllegalStateException(key + " cannot be given"));
    }

    /**
     * Returns the text of a key with its placeholders filled.
     *
     * @param key    the key
     * @param values what a placeholder is filled with, per language; empty where it cannot
     *               be filled
     * @return the text, empty where the key is missing or a placeholder cannot be filled
     */
    public static Optional<AnswerText> fill(String key,
            BiFunction<String, AnswerLanguage, Optional<String>> values) {
        Optional<String> de = template(AnswerLanguage.DE, key)
                .flatMap(text -> fill(text, AnswerLanguage.DE, values));
        Optional<String> en = template(AnswerLanguage.EN, key)
                .flatMap(text -> fill(text, AnswerLanguage.EN, values));
        return de.isPresent() && en.isPresent()
                ? Optional.of(new AnswerText(de.orElseThrow(), en.orElseThrow()))
                : Optional.empty();
    }

    /**
     * Returns the text of a key, or of the key {@code .plain} where a placeholder of the first
     * cannot be filled.
     *
     * @param key    the key
     * @param values what a placeholder is filled with
     * @return the text, empty where neither can be given
     */
    public static Optional<AnswerText> fillOrPlain(String key,
            BiFunction<String, AnswerLanguage, Optional<String>> values) {
        return fill(key, values).or(() -> fill(key + ".plain", values));
    }

    private static Optional<String> fill(String template, AnswerLanguage language,
            BiFunction<String, AnswerLanguage, Optional<String>> values) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            Optional<String> value = values.apply(matcher.group(1), language);
            if (value.isEmpty()) {
                return Optional.empty();
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(value.orElseThrow()));
        }
        matcher.appendTail(out);
        return Optional.of(out.toString());
    }

    /**
     * Returns the headline of a kind.
     *
     * @param kind   the kind
     * @param points how many points the answer has
     * @return the headline
     */
    public static AnswerText headline(AnswerKind kind, int points) {
        return headline(kind, Optional.empty(), points);
    }

    /**
     * Returns the headline of a kind, with the words of its own for a PDF with a password.
     *
     * @param kind      the kind
     * @param noInvoice why there is no e-invoice, where there is none
     * @param points    how many points the answer has
     * @return the headline
     */
    public static AnswerText headline(AnswerKind kind, Optional<NoInvoiceReason> noInvoice,
                                      int points) {
        String key = switch (kind) {
            case CLEAR -> "headline.clear";
            case REVIEW -> points == 1 ? "headline.review.one" : "headline.review.many";
            case CORRECTION -> "headline.correction";
            case DO_NOT_PAY -> "headline.do-not-pay";
            case NO_INVOICE -> noInvoice.filter(reason -> reason == NoInvoiceReason.PASSWORD)
                    .isPresent() ? "headline.no-invoice.password" : "headline.no-invoice";
            case PARTIAL -> "headline.partial";
        };
        String count = Integer.toString(points);
        return fill(key, (name, language) -> "n".equals(name) ? Optional.of(count)
                : Optional.empty()).orElseThrow();
    }

    /**
     * Returns what ESJ never checks.
     *
     * @return the sentence
     */
    public static AnswerText neverChecked() {
        return text("never");
    }
}

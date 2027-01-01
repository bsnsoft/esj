package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One point of an answer: what is wrong, in a few words for a person in an accounts
 * department, with the values where they are known.
 *
 * @param topic    what kind of point it is
 * @param rule     the identifier of the rule behind it, such as {@code BR-CO-17}, where one is;
 *                 the first of {@code rules}
 * @param rules    every rule behind it: one point stands for several rules where they say the
 *                 same thing about the same values, such as {@code BR-CO-17} and
 *                 {@code BR-S-09} about one wrong tax amount; empty where no rule is behind it
 * @param paths    the business term paths it is about, such as {@code /BG-23/0/BT-117};
 *                 empty where they are not known
 * @param title    two to six words
 * @param text     one or two short sentences, with the values
 * @param request  a text that can be sent to the supplier as it is, where the answer is
 *                 {@link AnswerKind#CORRECTION}
 * @param values   the values the text names, with what each is
 * @param ruleText the text of the rule as the rule set words it, unchanged and in its own
 *                 language, where there is one
 */
@Preview
public record AnswerPoint(Topic topic,
                          Optional<String> rule,
                          List<String> rules,
                          List<String> paths,
                          AnswerText title,
                          AnswerText text,
                          Optional<AnswerText> request,
                          List<AnswerValue> values,
                          Optional<String> ruleText) {

    /** What kind of point it is. */
    @Preview
    public enum Topic {

        /** A rule of the standard is broken. */
        RULE("rule"),

        /** A rule of the profile the invoice names is broken; the standard is kept. */
        PROFILE_RULE("profile-rule"),

        /** The schema of the syntax refuses the XML. */
        SCHEMA("schema"),

        /** The XML is not well-formed, or not written in the encoding it declares. */
        NOT_WELL_FORMED("not-well-formed"),

        /** The invoice names an extension ESJ has no rules for, and departs from the standard. */
        EXTENSION("extension"),

        /** The PDF carries more than one invoice. */
        SEVERAL_INVOICES("several-invoices"),

        /** The pages of the PDF name another account than the data. */
        PAGE_ACCOUNT("page-account"),

        /** A value of the data does not stand on the pages of the PDF. */
        PAGE_VALUE("page-value"),

        /** The domain signature is broken, missing or could not be checked. */
        SIGNATURE("signature"),

        /** The PDF holds its invoice in an unsafe or ambiguous way. */
        CONTAINER("container");

        private final String token;

        Topic(String token) {
            this.token = token;
        }

        /**
         * Returns the word the JSON output writes.
         *
         * @return the word, for example {@code page-account}
         */
        public String token() {
            return token;
        }
    }

    /**
     * Checks that nothing is missing and copies the lists.
     *
     * @param topic    what kind of point it is
     * @param rule     the identifier of the rule behind it
     * @param rules    every rule behind it, the first being {@code rule}
     * @param paths    the business term paths it is about
     * @param title    two to six words
     * @param text     one or two short sentences
     * @param request  a text for the supplier, where a correction is due
     * @param values   the values the text names
     * @param ruleText the text of the rule as the rule set words it
     */
    public AnswerPoint {
        Objects.requireNonNull(topic, "topic");
        Objects.requireNonNull(rule, "rule");
        rules = List.copyOf(rules);
        if (rule.isPresent() != !rules.isEmpty()
                || rule.isPresent() && !rules.get(0).equals(rule.orElseThrow())) {
            throw new IllegalArgumentException("the rule is the first of the rules");
        }
        paths = List.copyOf(paths);
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(request, "request");
        values = List.copyOf(values);
        Objects.requireNonNull(ruleText, "ruleText");
    }

    /**
     * Creates a point with at most one rule behind it.
     *
     * @param topic    what kind of point it is
     * @param rule     the identifier of the rule behind it
     * @param paths    the business term paths it is about
     * @param title    two to six words
     * @param text     one or two short sentences
     * @param request  a text for the supplier, where a correction is due
     * @param values   the values the text names
     * @param ruleText the text of the rule as the rule set words it
     */
    public AnswerPoint(Topic topic, Optional<String> rule, List<String> paths, AnswerText title,
                       AnswerText text, Optional<AnswerText> request, List<AnswerValue> values,
                       Optional<String> ruleText) {
        this(topic, rule, rule.map(List::of).orElse(List.of()), paths, title, text, request,
                values, ruleText);
    }

    /**
     * Returns this point without the text for the supplier, for an answer that asks for no
     * correction.
     *
     * @return the point without a request
     */
    public AnswerPoint withoutRequest() {
        return request.isEmpty() ? this : new AnswerPoint(topic, rule, rules, paths, title,
                text, Optional.empty(), values, ruleText);
    }
}

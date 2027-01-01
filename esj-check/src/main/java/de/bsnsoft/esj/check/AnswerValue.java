package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import java.util.Objects;

/**
 * One value a point of an answer names, with what it is, so that a page can set two of them
 * side by side.
 *
 * @param role  what the value is
 * @param value the value, formatted for each language
 */
@Preview
public record AnswerValue(Role role, AnswerText value) {

    /** What a value is. */
    @Preview
    public enum Role {

        /** The value the invoice states. */
        STATED("stated", new AnswerText("angegeben", "stated")),

        /** The value the rule computes from other values of the invoice. */
        COMPUTED("computed", new AnswerText("nachgerechnet", "computed")),

        /** The value in the data of the invoice, the XML. */
        IN_DATA("in-data", new AnswerText("in den Daten", "in the data")),

        /** The value on the pages of the PDF. */
        ON_PAGE("on-page", new AnswerText("auf der Seite", "on the page"));

        private final String token;
        private final AnswerText label;

        Role(String token, AnswerText label) {
            this.token = token;
            this.label = label;
        }

        /**
         * Returns the word the JSON output writes.
         *
         * @return the word, for example {@code on-page}
         */
        public String token() {
            return token;
        }

        /**
         * Returns what a page writes beside the value.
         *
         * @return the label
         */
        public AnswerText label() {
            return label;
        }
    }

    /**
     * Checks that nothing is missing.
     *
     * @param role  what the value is
     * @param value the value
     */
    public AnswerValue {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(value, "value");
    }
}

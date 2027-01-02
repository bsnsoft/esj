package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import java.util.Locale;

/** A language an answer is written in. */
@Preview
public enum AnswerLanguage {

    /** German, with the formal address. */
    DE("de"),

    /** English. */
    EN("en");

    private final String tag;

    AnswerLanguage(String tag) {
        this.tag = tag;
    }

    /**
     * Returns the language tag.
     *
     * @return {@code de} or {@code en}
     */
    public String tag() {
        return tag;
    }

    /**
     * Returns the language of a tag.
     *
     * @param tag {@code de} or {@code en}, in any case
     * @return the language
     * @throws IllegalArgumentException for any other tag
     */
    public static AnswerLanguage of(String tag) {
        String wanted = tag.toLowerCase(Locale.ROOT);
        for (AnswerLanguage language : values()) {
            if (language.tag.equals(wanted)) {
                return language;
            }
        }
        throw new IllegalArgumentException("no answer is written in " + tag
                + "; give de or en");
    }
}

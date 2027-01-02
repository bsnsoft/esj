package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import java.util.Objects;

/**
 * One text of an answer, in every language an answer is written in.
 *
 * @param de the German text
 * @param en the English text
 */
@Preview
public record AnswerText(String de, String en) {

    /**
     * Checks that nothing is missing.
     *
     * @param de the German text
     * @param en the English text
     */
    public AnswerText {
        Objects.requireNonNull(de, "de");
        Objects.requireNonNull(en, "en");
    }

    /**
     * Returns the text in one language.
     *
     * @param language the language
     * @return the text
     */
    public String in(AnswerLanguage language) {
        return language == AnswerLanguage.DE ? de : en;
    }
}

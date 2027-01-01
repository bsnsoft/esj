package de.bsnsoft.esj.check.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.check.AnswerPoint;
import de.bsnsoft.esj.json.EsjReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The sentence of a rule on decimals names the number the rule allows in each edition: fixed
 * in 2017, taken from the currency in 2026, and no number where it is not known.
 */
class DecimalsOfBothEditionsTest {

    private static SemanticDocument example(String name, String from, String to)
            throws IOException {
        String json = Files.readString(Path.of("..", "examples", name));
        assertTrue(json.contains(from), from);
        return EsjReader.strict().read(json.replace(from, to).getBytes(StandardCharsets.UTF_8));
    }

    private static AnswerPoint rule(SemanticDocument document, String path) {
        return Answers.rule("BR-DEC-23", List.of(path), "words", Optional.of(document),
                Optional.empty());
    }

    @Test
    void edition2017AllowsTwoDecimals() throws IOException {
        SemanticDocument document = example("standard-invoice.esj.json",
                "\"/BG-22/BT-106\": \"2450\"", "\"/BG-22/BT-106\": \"2450.125\"");
        AnswerPoint point = rule(document, "/BG-22/BT-106");
        assertTrue(point.text().de().endsWith("mehr als zwei Nachkommastellen. Erlaubt sind"
                + " zwei."), point.text().de());
        assertTrue(point.text().en().endsWith("more than two decimals. Only two are allowed."),
                point.text().en());
    }

    @Test
    void edition2026TakesTheNumberFromTheCurrency() throws IOException {
        SemanticDocument euro = example("edition-2026.esj.json",
                "\"/BG-25/0/BT-131\": \"1000\"", "\"/BG-25/0/BT-131\": \"1000.125\"");
        AnswerPoint amount = rule(euro, "/BG-25/0/BT-131");
        assertTrue(amount.text().de().contains("mehr als zwei Nachkommastellen. Erlaubt sind"
                + " zwei."), amount.text().de());

        SemanticDocument price = example("edition-2026.esj.json",
                "\"/BG-25/0/BG-29/BT-146\": \"250\"", "\"/BG-25/0/BG-29/BT-146\": \"250.123456\"");
        AnswerPoint unit = rule(price, "/BG-25/0/BG-29/BT-146");
        assertTrue(unit.text().de().contains("mehr als vier Nachkommastellen. Erlaubt sind"
                + " vier."), unit.text().de());
        assertTrue(unit.text().en().contains("more than four decimals. Only four are"
                + " allowed."), unit.text().en());

        SemanticDocument yen = example("edition-2026.esj.json", "\"/BT-5\": \"EUR\"",
                "\"/BT-5\": \"JPY\"");
        AnswerPoint whole = rule(yen, "/BG-25/0/BT-131");
        assertTrue(whole.text().de().endsWith("Nachkommastellen. Erlaubt sind keine."),
                whole.text().de());
        assertTrue(whole.text().en().endsWith("with decimals. None are allowed."),
                whole.text().en());
    }

    @Test
    void aBreakdownInACurrencyOfItsOwnIsBoundByThatOne() throws IOException {
        SemanticDocument yen = example("edition-2026.esj.json", "\"/BG-23/0/BT-116\":",
                "\"/BG-23/0/BT-184\": \"JPY\", \"/BG-23/0/BT-116\":");
        AnswerPoint tax = rule(yen, "/BG-23/0/BT-117");
        assertTrue(tax.text().de().endsWith("Erlaubt sind keine."), tax.text().de());
    }

    @Test
    void anUnknownCurrencyNamesNoNumber() throws IOException {
        SemanticDocument document = example("edition-2026.esj.json", "\"/BT-5\": \"EUR\"",
                "\"/BT-5\": \"XYZ\"");
        AnswerPoint point = rule(document, "/BG-25/0/BT-131");
        assertTrue(point.text().de().endsWith("zu viele Nachkommastellen."), point.text().de());
        assertTrue(point.text().en().endsWith("too many decimals."), point.text().en());
    }
}

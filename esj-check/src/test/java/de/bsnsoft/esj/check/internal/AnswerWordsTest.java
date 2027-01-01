package de.bsnsoft.esj.check.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.check.AnswerLanguage;
import de.bsnsoft.esj.check.AnswerPoint;
import de.bsnsoft.esj.check.AnswerText;
import de.bsnsoft.esj.check.AnswerValue;
import de.bsnsoft.esj.json.EsjReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Every rule that has sentences of its own, worded over documents of {@code examples/}: each
 * place is filled with a value of the document, and every amount stands in the form of its
 * language.
 */
class AnswerWordsTest {

    /** The paths a finding of each rule names, as the native pack names them. */
    private static final Map<String, List<String>> PATHS = Map.ofEntries(
            Map.entry("BR-CO-09", List.of("/BG-4/BT-31")),
            Map.entry("BR-CO-10", List.of("/BG-22/BT-106")),
            Map.entry("BR-CO-11", List.of("/BG-22/BT-107")),
            Map.entry("BR-CO-12", List.of("/BG-22/BT-108")),
            Map.entry("BR-CO-13", List.of("/BG-22/BT-109")),
            Map.entry("BR-CO-14", List.of("/BG-22/BT-110")),
            Map.entry("BR-CO-15", List.of("/BG-22/BT-112")),
            Map.entry("BR-CO-16", List.of("/BG-22/BT-115")),
            Map.entry("BR-CO-17", List.of("/BG-23/0/BT-117", "/BG-23/0/BT-116",
                    "/BG-23/0/BT-119")),
            Map.entry("BR-S-08", List.of("/BG-23/0/BT-116", "/BG-23/0/BT-119")),
            Map.entry("BR-S-09", List.of("/BG-23/0/BT-117", "/BG-23/0/BT-116",
                    "/BG-23/0/BT-119")),
            Map.entry("BR-AE-10", List.of("/BG-23/0/BT-117")),
            Map.entry("BR-27", List.of("/BG-25/0/BG-29/BT-146")),
            Map.entry("BR-CL-04", List.of("/BT-5")),
            Map.entry("BR-DEC-09", List.of("/BG-22/BT-106")));

    /** An amount in the form of English, or a place left unfilled, in a German text. */
    private static final Pattern RAW_DE = Pattern.compile("\\d\\.\\d\\d EUR|\\d%|\\{");

    /** An amount in the form of German, or a place left unfilled, in an English text. */
    private static final Pattern RAW_EN = Pattern.compile("\\d,\\d\\d EUR|\\d %|\\{");

    @Test
    void everyRuleOfItsOwnIsWordedWithTheValuesOfTheDocument() throws IOException {
        SemanticDocument allowances = EsjReader.strict()
                .read(Files.readAllBytes(Path.of("..", "examples", "allowances.esj.json")));
        SemanticDocument charges = EsjReader.strict()
                .read(Files.readAllBytes(Path.of("..", "examples", "charges.esj.json")));
        TreeSet<String> codes = new TreeSet<>();
        for (String key : Sentences.keys(AnswerLanguage.DE)) {
            if (key.startsWith("rule.BR-") && key.endsWith(".title")) {
                String code = key.substring("rule.".length(), key.length() - ".title".length());
                codes.add(code.equals("BR-CL") ? "BR-CL-04"
                        : code.equals("BR-DEC") ? "BR-DEC-09" : code);
            }
        }
        assertTrue(codes.size() >= 25, codes.toString());
        List<String> broken = new ArrayList<>();
        for (String code : codes) {
            boolean ofProfile = code.startsWith("BR-DE-");
            SemanticDocument document = code.equals("BR-CO-12") ? charges : allowances;
            AnswerPoint point = Answers.rule(code, PATHS.getOrDefault(code, List.of()),
                    "The words of the rule set.", Optional.of(document),
                    ofProfile ? Optional.of("XRechnung 3.0") : Optional.empty());
            String family = code.startsWith("BR-CL-") ? "rule.BR-CL"
                    : code.startsWith("BR-DEC-") ? "rule.BR-DEC" : "rule." + code;
            for (AnswerLanguage language : AnswerLanguage.values()) {
                String template = Sentences.template(language, family + ".text").orElseThrow();
                List<AnswerText> texts = new ArrayList<>(List.of(point.title(), point.text()));
                point.request().ifPresent(texts::add);
                point.values().stream().map(AnswerValue::value).forEach(texts::add);
                for (AnswerText text : texts) {
                    String said = text.in(language);
                    Pattern raw = language == AnswerLanguage.DE ? RAW_DE : RAW_EN;
                    if (said.isBlank() || raw.matcher(said).find()) {
                        broken.add(code + " " + language + ": " + said);
                    }
                }
                if (template.contains("{")) {
                    String plain = Sentences.template(language, family + ".plain").orElse("");
                    if (point.text().in(language).equals(plain)) {
                        broken.add(code + " " + language + ": not filled, " + plain);
                    }
                }
            }
            assertEquals(Optional.of(code), point.rule());
            assertTrue(point.request().isPresent(), code);
        }
        assertEquals(List.of(), broken);
    }

    @Test
    void aTotalThatDoesNotAddUpShowsTheStatedAndTheComputedAmount() throws IOException {
        String json = Files.readString(Path.of("..", "examples", "allowances.esj.json"))
                .replace("\"/BG-22/BT-112\": \"", "\"/BG-22/BT-112\": \"1");
        SemanticDocument document = EsjReader.strict().read(json.getBytes());
        AnswerPoint point = Answers.rule("BR-CO-15", List.of("/BG-22/BT-112"), "words",
                Optional.of(document), Optional.empty());
        assertEquals(2, point.values().size());
        assertEquals(AnswerValue.Role.STATED, point.values().get(0).role());
        assertEquals(AnswerValue.Role.COMPUTED, point.values().get(1).role());
        assertNotEquals(point.values().get(0).value(), point.values().get(1).value());
        assertTrue(point.values().get(0).value().de().endsWith(" EUR"));
        assertFalse(point.text().de().contains("{"));
        assertTrue(point.request().orElseThrow().de().startsWith("In Ihrer Rechnung "),
                point.request().orElseThrow().de());
    }

    @Test
    void aRuleWhoseValueCannotBeFoundKeepsItsOwnWordsWithoutTheValue() {
        AnswerPoint point = Answers.rule("BR-CL-10", List.of(), "words", Optional.empty(),
                Optional.empty());
        assertEquals("Ein Code der Rechnung steht in keiner zulässigen Liste.",
                point.text().de());
        assertEquals("Unbekannter Code", point.title().de());
    }

    @Test
    void theExampleOfTheBriefIsWordedAsItSays() {
        assertEquals("1.100,00 EUR", AnswerValues.amount(new java.math.BigDecimal("1100"),
                Optional.of("EUR"), AnswerLanguage.DE));
        assertEquals("1,100.00 EUR", AnswerValues.amount(new java.math.BigDecimal("1100"),
                Optional.of("EUR"), AnswerLanguage.EN));
        assertEquals("19 %", AnswerValues.percent(new java.math.BigDecimal("19"),
                AnswerLanguage.DE));
    }
}

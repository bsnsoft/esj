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
        assertTrue(point.values().get(0).value().de().endsWith("\u00a0EUR"));
        assertTrue(point.text().de().startsWith("In der Rechnung 1"), point.text().de());
        assertTrue(point.text().de().contains(", richtig "), point.text().de());
        assertTrue(point.text().en().startsWith("In the invoice 1"), point.text().en());
        assertFalse(point.text().de().contains("{"));
        assertTrue(point.request().orElseThrow().de().startsWith("In Ihrer Rechnung "),
                point.request().orElseThrow().de());
        assertTrue(point.request().orElseThrow().de().contains(
                " stimmt etwas nicht: Bruttobetrag falsch berechnet. In der Rechnung "),
                point.request().orElseThrow().de());
    }

    @Test
    void aRuleWhoseValueCannotBeFoundKeepsItsOwnWordsWithoutTheValue() {
        AnswerPoint point = Answers.rule("BR-CL-10", List.of(), "words", Optional.empty(),
                Optional.empty());
        assertEquals("Unbekannter Code.", point.text().de());
        assertTrue(Answers.repeats(point.title(), point.text(), AnswerLanguage.DE));
        assertEquals("In Ihrer Rechnung stimmt etwas nicht: Unbekannter Code. Bitte senden Sie"
                + " uns eine berichtigte E-Rechnung.", point.request().orElseThrow().de());
        assertEquals("Unbekannter Code", point.title().de());
    }

    @Test
    void theExampleOfTheBriefIsWordedAsItSays() {
        assertEquals("1.100,00\u00a0EUR", AnswerValues.amount(new java.math.BigDecimal("1100"),
                Optional.of("EUR"), AnswerLanguage.DE));
        assertEquals("1,100.00\u00a0EUR", AnswerValues.amount(new java.math.BigDecimal("1100"),
                Optional.of("EUR"), AnswerLanguage.EN));
        assertEquals("19\u00a0%", AnswerValues.percent(new java.math.BigDecimal("19"),
                AnswerLanguage.DE));
        assertEquals("19\u00a0%", AnswerValues.percent(new java.math.BigDecimal("19"),
                AnswerLanguage.EN));
    }

    private static SemanticDocument example(String name, String from, String to)
            throws IOException {
        String json = Files.readString(Path.of("..", "examples", name));
        assertTrue(from.isEmpty() || json.contains(from), from);
        return EsjReader.strict().read((from.isEmpty() ? json : json.replace(from, to))
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void aMissingFieldIsNamedInPlainWords() throws IOException {
        SemanticDocument document = example("allowances.esj.json", "", "");
        Answers.Rule rule = new Answers.Rule("ESJ-L3-MISSING-TERM", false,
                new AnswerValues(Optional.of(document)), Optional.empty()).layer();
        rule.native_(List.of("/BG-7"), "BT-44 is declared 1..1 and is missing");
        rule.subject("BT-44");
        AnswerPoint point = rule.point(false, false);
        assertEquals("Es fehlt: Name des Käufers.", point.text().de());
        assertEquals("Missing: Buyer name.", point.text().en());
        assertEquals("Pflichtangabe fehlt", point.title().de());
        rule.subject("BG-8");
        assertEquals("Es fehlt: Name des Käufers und Anschrift des Käufers.",
                rule.point(false, false).text().de());
        assertEquals("Missing: Buyer name and Buyer postal address.",
                rule.point(false, false).text().en());
    }

    @Test
    void everyMandatoryTermOfBothEditionsHasAGermanName() {
        for (String edition : de.bsnsoft.esj.model.Registry.editionKeys()) {
            de.bsnsoft.esj.model.Registry registry =
                    de.bsnsoft.esj.model.Registry.forEdition(edition);
            for (de.bsnsoft.esj.model.Term term : registry.terms()) {
                if (term.isMandatory()) {
                    assertTrue(AnswerValues.hasGermanName(term.id()), edition + " " + term.id());
                }
            }
        }
    }

    @Test
    void aVatNumberWithoutCountryShowsTheWrongOneAndTheRightForm() throws IOException {
        SemanticDocument document = example("standard-invoice.esj.json",
                "\"/BG-7/BT-48\": \"DE987654321\"", "\"/BG-7/BT-48\": \"987654321\"");
        AnswerPoint point = Answers.rule("BR-CO-09", List.of("/BG-4/BT-31", "/BG-7/BT-48"),
                "words", Optional.of(document), Optional.empty());
        assertEquals("In der Rechnung „987654321“, richtig etwa „DE123456789“.",
                point.text().de());
        assertEquals("In the invoice \"987654321\", correct a form like \"DE123456789\".",
                point.text().en());
        String json = Files.readString(Path.of("..", "examples", "standard-invoice.esj.json"))
                .replace("\"/BG-7/BG-8/BT-55\": \"DE\"", "\"/BG-7/BG-8/BT-55\": \"AT\"")
                .replace("\"/BG-7/BT-48\": \"DE987654321\"", "\"/BG-7/BT-48\": \"U1234\"");
        SemanticDocument austrian = EsjReader.strict()
                .read(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertTrue(Answers.rule("BR-CO-09", List.of("/BG-4/BT-31", "/BG-7/BT-48"), "words",
                Optional.of(austrian), Optional.empty()).text().de()
                .endsWith("„ATU12345678“."));
    }

    @Test
    void tooManyDecimalsNameTheLineAndTheAmountAsWritten() throws IOException {
        SemanticDocument document = example("standard-invoice.esj.json",
                "\"/BG-25/0/BT-131\": \"250\"", "\"/BG-25/0/BT-131\": \"250.125\"");
        AnswerPoint point = Answers.rule("BR-DEC-23", List.of("/BG-25/0/BT-131"), "words",
                Optional.of(document), Optional.empty());
        String line = document.values().get(de.bsnsoft.esj.SemanticPath.of("/BG-25/0/BT-126"))
                .canonicalContent();
        // German writes the number as German writes it, with every decimal it has.
        assertEquals("Position " + line + ", Nettobetrag 250,125\u00a0EUR: erlaubt sind zwei.",
                point.text().de());
        assertEquals("Line " + line + ", net amount 250.125\u00a0EUR: two are allowed.",
                point.text().en());
        assertEquals("Zu viele Nachkommastellen", point.title().de());
        AnswerPoint total = Answers.rule("BR-DEC-09", List.of("/BG-22/BT-106"), "words",
                Optional.of(document), Optional.empty());
        assertTrue(total.text().de().startsWith("Summe der Positionen "),
                total.text().de());
        assertTrue(total.text().en().startsWith("Sum of the lines "),
                total.text().en());
    }

    @Test
    void aRuleOnDecimalsWithoutAPathFindsTheValueInTheDocument() throws IOException {
        SemanticDocument document = example("standard-invoice.esj.json",
                "\"/BG-22/BT-115\": \"2915.5\"", "\"/BG-22/BT-115\": \"2915.505\"");
        AnswerPoint point = Answers.rule("BR-DEC-18", List.of(), "words",
                Optional.of(document), Optional.empty());
        assertEquals("Zahlbetrag 2.915,505\u00a0EUR: erlaubt sind zwei.", point.text().de());
        assertEquals("Amount due 2,915.505\u00a0EUR: two are allowed.", point.text().en());
        assertEquals(List.of("/BG-22/BT-115"), point.paths());
    }

    @Test
    void aLineOfWhichNoValueIsFoundIsNamedAsALine() {
        AnswerPoint point = Answers.rule("BR-DEC-23", List.of("/BG-25/*/BT-131"), "words",
                Optional.empty(), Optional.empty());
        assertEquals("Nettobetrag einer Position.", point.text().de());
        assertEquals("Net amount of a line.", point.text().en());
    }

    @Test
    void everyTermOfARuleOnDecimalsHasANameInBothLanguages() {
        for (String edition : de.bsnsoft.esj.model.Registry.editionKeys()) {
            de.bsnsoft.esj.model.Registry registry =
                    de.bsnsoft.esj.model.Registry.forEdition(edition);
            de.bsnsoft.esj.rules.RulePackSources.forRegistry(registry).orElseThrow().pack()
                    .rules().stream()
                    .filter(rule -> rule.id().startsWith("BR-DEC-"))
                    .map(rule -> rule.terms().get(0))
                    .forEach(term -> {
                        for (de.bsnsoft.esj.check.AnswerLanguage language
                                : de.bsnsoft.esj.check.AnswerLanguage.values()) {
                            assertTrue(AnswerValues.amountName(term, language, false)
                                    .isPresent(), edition + " " + term + " " + language);
                        }
                    });
        }
    }

    @Test
    void oneWrongTaxAmountIsOnePointWithBothRules() throws IOException {
        SemanticDocument document = example("allowances.esj.json", "", "");
        AnswerValues values = new AnswerValues(Optional.of(document));
        List<String> paths = PATHS.get("BR-S-09");
        Answers.Rule breakdown = new Answers.Rule("BR-S-09", false, values, Optional.empty());
        breakdown.native_(paths, "the category rule");
        Answers.Rule core = new Answers.Rule("BR-CO-17", false, values, Optional.empty());
        core.native_(paths, "the core rule");
        List<AnswerPoint> points = Answers.joined(List.of(breakdown, core), false, false);
        assertEquals(1, points.size(), points.toString());
        AnswerPoint point = points.get(0);
        assertEquals(Optional.of("BR-S-09"), point.rule());
        assertEquals(List.of("BR-S-09", "BR-CO-17"), point.rules());
        assertTrue(point.request().orElseThrow().de().contains(
                " stimmt etwas nicht: Umsatzsteuer falsch berechnet. 19\u00a0% auf "),
                "the request carries the title and the text: " + point.request());
        assertTrue(point.text().de().contains(" sind "), point.text().de());
        assertTrue(point.text().de().contains(", in der Rechnung stehen "), point.text().de());
    }

    @Test
    void aTransferWithoutAccountIsOnePoint() throws IOException {
        SemanticDocument document = example("allowances.esj.json", "", "");
        AnswerValues values = new AnswerValues(Optional.of(document));
        Answers.Rule account = new Answers.Rule("BR-61", false, values, Optional.empty());
        account.native_(List.of("/BG-16/0/BT-81"), "no account");
        Answers.Rule number = new Answers.Rule("BR-50", false, values, Optional.empty());
        number.native_(List.of("/BG-16/0/BG-17/0/BT-84"), "no account number");
        List<AnswerPoint> points = Answers.joined(List.of(account, number), false, false);
        assertEquals(1, points.size(), points.toString());
        assertEquals(List.of("BR-61", "BR-50"), points.get(0).rules());
    }

    @Test
    void twoRulesWithTheGeneralSentenceStayTwoPoints() throws IOException {
        AnswerValues values = new AnswerValues(Optional.of(example("allowances.esj.json", "",
                "")));
        Answers.Rule one = new Answers.Rule("BR-52", false, values, Optional.empty());
        one.native_(List.of(), "one");
        Answers.Rule two = new Answers.Rule("BR-53", false, values, Optional.empty());
        two.native_(List.of(), "two");
        assertEquals(2, Answers.joined(List.of(one, two), false, false).size());
    }
}

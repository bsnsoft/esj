package de.bsnsoft.esj.check.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.check.AnswerKind;
import de.bsnsoft.esj.check.AnswerLanguage;
import de.bsnsoft.esj.check.NoInvoiceReason;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The sentences of the answer are data, one file per language. Both files hold the same
 * keys with the same places to fill, and every sentence keeps to the rules of the words:
 * short, without a rule number and without the words of a specification.
 */
class SentencesTest {

    private static final Pattern PLACE = Pattern.compile("\\{([A-Za-z0-9:|.-]+)}");

    /** The words a reader of an answer is never given. */
    private static final List<String> BANNED = List.of("syntax", "profilregel",
            "profile rule", "konform", "conformant", "spezifikationskennung",
            "specification identifier", "schematron", "xpath");

    /** The end of a sentence; the point of an abbreviation such as "Nr." ends none. */
    private static final String SENTENCE_END = "(?<=[.!?])(?<!Nr\\.)\\s+";

    /** A rule or term number written into a sentence rather than filled in. */
    private static final Pattern NUMBER = Pattern.compile("\\b(BR|BT|BG)-[A-Z0-9]");

    @Test
    void bothLanguagesHoldTheSameKeys() {
        assertEquals(Sentences.keys(AnswerLanguage.DE), Sentences.keys(AnswerLanguage.EN));
        assertTrue(Sentences.keys(AnswerLanguage.DE).size() > 100);
    }

    @Test
    void bothLanguagesFillTheSamePlaces() {
        List<String> differ = new ArrayList<>();
        for (String key : Sentences.keys(AnswerLanguage.DE)) {
            Set<String> de = places(Sentences.template(AnswerLanguage.DE, key).orElseThrow());
            Set<String> en = places(Sentences.template(AnswerLanguage.EN, key).orElseThrow());
            if (!de.equals(en)) {
                differ.add(key + " de " + de + " en " + en);
            }
        }
        assertEquals(List.of(), differ);
    }

    @Test
    void everySentenceKeepsToTheRulesOfTheWords() {
        List<String> broken = new ArrayList<>();
        for (AnswerLanguage language : AnswerLanguage.values()) {
            for (String key : Sentences.keys(language)) {
                String text = Sentences.template(language, key).orElseThrow();
                String words = PLACE.matcher(text).replaceAll("x");
                String lower = words.toLowerCase(Locale.ROOT);
                for (String banned : BANNED) {
                    if (lower.contains(banned)) {
                        broken.add(language + " " + key + ": " + banned);
                    }
                }
                if (NUMBER.matcher(words).find()) {
                    broken.add(language + " " + key + ": a number of a rule or a term");
                }
                if (key.endsWith(".title")) {
                    int count = words.trim().split("\\s+").length;
                    if (count < 2 || count > 6) {
                        broken.add(language + " " + key + ": a title of " + count + " words");
                    }
                } else if (!key.startsWith("request") && !key.endsWith(".request")
                        && !key.equals("never") && !key.startsWith("checked")) {
                    for (String sentence : words.split(SENTENCE_END)) {
                        int count = sentence.trim().split("\\s+").length;
                        if (count > 16) {
                            broken.add(language + " " + key + ": a sentence of " + count
                                    + " words");
                        }
                    }
                    // The warning of an account abroad, and the one of a PDF with active
                    // content, say what is seen, what it means and what to do; they are the
                    // texts that need three sentences.
                    int most = key.startsWith("page.abroad.")
                            || key.equals("active-content.text") ? 3 : 2;
                    if (words.split(SENTENCE_END).length > most) {
                        broken.add(language + " " + key + ": more than " + most + " sentences");
                    }
                }
            }
        }
        assertEquals(List.of(), broken);
    }

    @Test
    void theGermanWordsUseUmlautsAndTheFormalAddress() {
        List<String> broken = new ArrayList<>();
        Pattern substitute = Pattern.compile("(?i)\\b\\w*(ae|oe|ue)\\w*\\b");
        Set<String> allowed = Set.of("neue", "neuen", "dauer", "steuer", "steuerbetrag",
                "umsatzsteuer", "steuerbeträge", "steuersatz", "steuersätze", "steuerbetrags",
                "steuerkategorie", "steuerbefreiung", "aktuell", "aktuellen", "quelle",
                "euer", "erneut", "bauen", "trauen", "steuerlich", "steuern", "blue", "ae");
        for (String key : Sentences.keys(AnswerLanguage.DE)) {
            String text = Sentences.template(AnswerLanguage.DE, key).orElseThrow();
            Matcher matcher = substitute.matcher(PLACE.matcher(text).replaceAll(""));
            while (matcher.find()) {
                String word = matcher.group().toLowerCase(Locale.ROOT);
                if (!allowed.contains(word) && !word.startsWith("steuer")
                        && !word.contains("steuer")) {
                    broken.add(key + ": " + word);
                }
            }
            if (Pattern.compile("\\b(du|dein|deine|dich|dir)\\b", Pattern.CASE_INSENSITIVE)
                    .matcher(text).find()) {
                broken.add(key + ": informal address");
            }
        }
        assertEquals(List.of(), broken);
    }

    @Test
    void theHeadlinesCountThePoints() {
        assertEquals("Bitte ansehen: 1 Punkt", Sentences.headline(AnswerKind.REVIEW, 1).de());
        assertEquals("Bitte ansehen: 3 Punkte", Sentences.headline(AnswerKind.REVIEW, 3).de());
        assertEquals("Please review: 1 point", Sentences.headline(AnswerKind.REVIEW, 1).en());
        assertEquals("Please review: 3 points", Sentences.headline(AnswerKind.REVIEW, 3).en());
        assertEquals("Keine Auffälligkeiten", Sentences.headline(AnswerKind.CLEAR, 0).de());
        assertEquals("Ask for a correction", Sentences.headline(AnswerKind.CORRECTION, 2).en());
        assertEquals("Keine E-Rechnung gefunden",
                Sentences.headline(AnswerKind.NO_INVOICE, 0).de());
        assertEquals("Only partly checked", Sentences.headline(AnswerKind.PARTIAL, 0).en());
        assertEquals("Nicht zahlen: Konto prüfen", Sentences.headline(AnswerKind.DO_NOT_PAY,
                Optional.empty(), 2).de());
        assertEquals("Do not pay: check the account", Sentences.headline(AnswerKind.DO_NOT_PAY,
                Optional.empty(), 1).en());
        assertEquals("PDF mit Passwort", Sentences.headline(AnswerKind.NO_INVOICE,
                Optional.of(NoInvoiceReason.PASSWORD), 0).de());
    }

    private static Set<String> places(String text) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = PLACE.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Test
    void everyKeyStandsOnceInItsFile() throws java.io.IOException {
        List<String> twice = new ArrayList<>();
        for (AnswerLanguage language : AnswerLanguage.values()) {
            Set<String> seen = new TreeSet<>();
            java.nio.file.Path file = java.nio.file.Path.of("src", "main", "resources", "de",
                    "bsnsoft", "esj", "check", "answer",
                    "sentences-" + language.tag() + ".properties");
            for (String line : java.nio.file.Files.readAllLines(file)) {
                int equals = line.indexOf(" = ");
                if (line.isBlank() || line.startsWith("#") || equals < 0) {
                    continue;
                }
                if (!seen.add(line.substring(0, equals))) {
                    twice.add(language + " " + line.substring(0, equals));
                }
            }
        }
        assertEquals(List.of(), twice, "a later line would silently win");
    }
}

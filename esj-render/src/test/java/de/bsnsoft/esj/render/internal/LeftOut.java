package de.bsnsoft.esj.render.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticType;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.NotPrinted;
import de.bsnsoft.esj.render.RenderLanguage;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * What a letter or a text may leave out, and the question whether it left out anything else.
 *
 * <p>The list is written down here a second time, on purpose: a term added to {@link Omission}
 * alone is a term these tests miss on the page.
 */
final class LeftOut {

    /** The terms that stand nowhere, and the reason a caller is told. */
    static final Map<String, NotPrinted.Reason> TERMS = Map.of(
            "BT-23", NotPrinted.Reason.TECHNICAL,
            "BT-24", NotPrinted.Reason.TECHNICAL,
            "BT-49", NotPrinted.Reason.TECHNICAL,
            "BT-47", NotPrinted.Reason.BUYER_ORGANIZATION,
            "BT-56", NotPrinted.Reason.BUYER_ORGANIZATION,
            "BT-57", NotPrinted.Reason.BUYER_ORGANIZATION,
            "BT-58", NotPrinted.Reason.BUYER_ORGANIZATION);

    /** The details of the seller a letter leaves to the letterhead where it is told to. */
    static final List<String> LETTERHEAD = List.of("/BG-4/BT-28", "/BG-4/BT-29", "/BG-4/BT-30",
            "/BG-4/BT-33", "/BG-4/BT-34", "/BG-4/BG-5/BT-39", "/BG-4/BG-5/BT-40",
            "/BG-4/BG-6/BT-41", "/BG-4/BG-6/BT-42", "/BG-4/BG-6/BT-43");

    /** The sums that are a row of the totals only where they are not zero. */
    private static final List<String> SUMS =
            List.of("/BG-22/BT-107", "/BG-22/BT-108", "/BG-22/BT-113", "/BG-22/BT-114");

    /** The codes a letter leaves out beside the sender's own words for them, and the words. */
    private static final Map<String, String> IN_WORDS = Map.of(
            "/BG-23/BT-121", "BT-120",
            "/BG-20/BT-98", "BT-97",
            "/BG-21/BT-105", "BT-104",
            "/BG-25/BG-27/BT-140", "BT-139",
            "/BG-25/BG-28/BT-145", "BT-144",
            "/BG-1/BT-21", "BT-22");

    private LeftOut() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the values of a document that are neither in a rendering nor in its report, and
     * checks the report itself: it names every value of the document on the list, with its
     * reason, in canonical order, and nothing else.
     *
     * <p>A code counts as shown where its name is, in the words of the table the letter takes
     * it from, and the VAT category {@code S} where the rate beside it is.
     *
     * @param registry the registry of the edition of the document
     * @param document the document
     * @param language the language of the rendering
     * @param shown    tells whether a text stands in the rendering
     * @param report   what the rendering says it left out
     * @param what     what is rendered, for the message of a failure
     * @return the values that are lost without a word, empty for a rendering that keeps its
     *         promise
     */
    static List<String> unsaid(Registry registry, SemanticDocument document,
                               RenderLanguage language, Predicate<String> shown,
                               List<NotPrinted> report, String what) {
        return unsaid(registry, document, language, shown, report, List.of(), what);
    }

    /**
     * The same for a letter that leaves details of the seller to its letterhead.
     *
     * @param letterhead the paths of {@link #LETTERHEAD} this letter leaves out
     */
    static List<String> unsaid(Registry registry, SemanticDocument document,
                               RenderLanguage language, Predicate<String> shown,
                               List<NotPrinted> report, List<String> letterhead, String what) {
        Map<String, String> expected = new LinkedHashMap<>();
        for (SemanticPath path : document.values().keySet()) {
            if (TERMS.containsKey(path.term())) {
                expected.put(path.toString(), TERMS.get(path.term()).name());
            } else if (inWords(document, path)) {
                expected.put(path.toString(), NotPrinted.Reason.TECHNICAL.name());
            } else if (zeroSum(path, document.value(path).orElseThrow())) {
                expected.put(path.toString(), NotPrinted.Reason.ZERO.name());
            } else if (letterhead.contains(place(path))) {
                expected.put(path.toString(), NotPrinted.Reason.LETTERHEAD.name());
            }
        }
        Map<String, String> said = new LinkedHashMap<>();
        report.forEach(one -> said.put(one.path().toString(), one.reason().name()));
        assertEquals(List.copyOf(expected.entrySet()), List.copyOf(said.entrySet()),
                what + ": the report names every value on the list and no other");
        List<String> unsaid = new ArrayList<>();
        for (Map.Entry<SemanticPath, SemanticValue> entry : document.values().entrySet()) {
            SemanticPath path = entry.getKey();
            if (said.containsKey(path.toString())
                    || stands(registry, entry.getValue(), path, language, shown)
                    || named(registry, document, path, language, shown)) {
                continue;
            }
            unsaid.add(path + " = " + entry.getValue().content());
        }
        return unsaid;
    }

    /** Tells whether a value is one of the sums a letter writes only where they are not zero. */
    private static boolean zeroSum(SemanticPath path, SemanticValue value) {
        return SUMS.contains(place(path)) && new BigDecimal(value.content()).signum() == 0;
    }

    /** Returns a path without the numbers of its group instances. */
    private static String place(SemanticPath path) {
        return path.toString().replaceAll("/\\d+(?=/|$)", "");
    }

    /** Tells whether a value is a code whose meaning stands beside it in words. */
    private static boolean inWords(SemanticDocument document, SemanticPath code) {
        String text = IN_WORDS.get(place(code));
        return text != null && document.value(SemanticPath.of(
                        code.toString().replace(code.term(), text)))
                .filter(words -> !words.content().isBlank()).isPresent();
    }

    /** Tells whether a value stands in a rendering, with every component it carries. */
    static boolean stands(Registry registry, SemanticValue value, SemanticPath path,
                          RenderLanguage language, Predicate<String> shown) {
        SemanticType type = registry.datatype(path.term()).orElse(SemanticType.TEXT);
        if (type != SemanticType.BINARY_OBJECT
                && !shown.test(Formats.asWritten(type, value.content(), language))) {
            return false;
        }
        for (String component : new String[] {value.scheme(), value.schemeVersion(),
                                              value.mimeCode(), value.filename()}) {
            if (component != null && !shown.test(component)) {
                return false;
            }
        }
        return true;
    }

    private static boolean named(Registry registry, SemanticDocument document,
                                 SemanticPath path, RenderLanguage language,
                                 Predicate<String> shown) {
        String code = document.value(path).orElseThrow().content();
        Optional<DisplayNames.CodeList> list = registry.term(path.term())
                .flatMap(term -> term.codeList()).flatMap(DisplayNames.CodeList::of);
        if (list.isEmpty()) {
            return false;
        }
        for (Optional<String> name : List.of(DisplayNames.of(list.get(), code, language),
                DisplayNames.ofSeveral(list.get(), code, language))) {
            if (name.isPresent() && (shown.test(name.get())
                    || shown.test(LetterLayout.onPage(name.get())))) {
                return true;
            }
        }
        return list.get() == DisplayNames.CodeList.VAT_CATEGORY && "S".equals(code)
                && rate(document, path).signum() > 0;
    }

    /** Returns the rate beside a VAT category, and zero where the document states none. */
    private static BigDecimal rate(SemanticDocument document, SemanticPath category) {
        SemanticPath group = category.prefix(category.segments().size() - 1);
        for (Map.Entry<SemanticPath, SemanticValue> entry : document.values().entrySet()) {
            if (entry.getKey().startsWith(group)
                    && List.of("BT-96", "BT-103", "BT-119", "BT-152")
                            .contains(entry.getKey().term())) {
                return new BigDecimal(entry.getValue().content());
            }
        }
        return BigDecimal.ZERO;
    }
}

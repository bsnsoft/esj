package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticType;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.Codes;
import de.bsnsoft.esj.render.FurtherDetails;
import de.bsnsoft.esj.render.Layout;
import de.bsnsoft.esj.render.PageSize;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import de.bsnsoft.esj.render.Rendering;
import de.bsnsoft.esj.xr.XrImporter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The claim the letter layout makes: it loses no value without saying so.
 *
 * <p>{@code PdfCoverageTest} makes the claim of the generic layout, which prints every value.
 * The letter makes two. Asked for further details ({@link FurtherDetails#ALL}) it prints every
 * value as well and reports nothing. By default it leaves out a closed list of terms, and then
 * the values that are not on its pages are exactly the ones
 * {@link PdfRenderer#renderWithReport} names ({@link LeftOut}). Both are held over the whole
 * conformance corpus, over the examples of the repository and over a document of every term,
 * in both languages and on both papers.
 *
 * <p>A code the letter writes under a name counts as shown where that name is. A letter asked
 * for everything, and one that writes codes beside names ({@link Codes#SHOWN}), has the code
 * itself on the page, and is held to that.
 *
 * <p>A value is looked for in the form the letter writes it, which is
 * {@link Formats#asWritten(SemanticType, String, RenderLanguage)}: this layout writes a
 * percentage with the decimal places the document wrote, so 19.00 is looked for as
 * {@code 19 %}. That keeps this a test of the layout rather than of the formatting.
 */
class LetterCoverageTest {

    private static final Registry REGISTRY = Registry.en16931WithXrechnung();

    static List<String> instances() {
        return Corpus.instances();
    }

    static List<String> examples() {
        return Corpus.EXAMPLES;
    }

    @ParameterizedTest
    @MethodSource("instances")
    void everyValueOfAnInstanceIsInItsLetter(String instance) {
        SemanticDocument document = Corpus.instance(instance);
        for (RenderLanguage language : RenderLanguage.values()) {
            for (PageSize size : PageSize.values()) {
                assertEverythingIsShown(document, language, size, instance);
                assertNothingIsLostUnsaid(document, language, size, instance);
            }
            assertEveryCodeIsShown(document, language, instance);
        }
    }

    /**
     * A letter whose letterhead prints the seller's details leaves them out, names each one it
     * left out and keeps the seller's name and whole address.
     */
    @ParameterizedTest
    @MethodSource("instances")
    void whatTheLetterheadPrintsIsMissingAndReported(String instance) {
        SemanticDocument document = Corpus.instance(instance);
        RenderOptions options = RenderOptions.defaults().withTemplate(Templates.of("""
                {"template": "esj-render-template/0.1", "layout": "letter",
                 "letter": {"sellerDetails": "none"}}"""));
        for (RenderLanguage language : RenderLanguage.values()) {
            Rendering rendering = new PdfRenderer().renderWithReport(document,
                    options.withLanguage(language));
            String text = Pdf.text(rendering.pdf());
            List<String> letterhead = new ArrayList<>(LeftOut.LETTERHEAD);
            // The line behind the payment block has the whole address, and the one over the
            // address field the country of a seller in another one than the buyer's.
            boolean line = text.lines().anyMatch(Word.SELLER.in(language)::equals);
            if (line || !content(document, "/BG-4/BG-5/BT-40")
                    .equals(content(document, "/BG-7/BG-8/BT-55"))) {
                letterhead.remove("/BG-4/BG-5/BT-40");
            }
            if (line) {
                letterhead.remove("/BG-4/BG-5/BT-39");
            }
            String where = instance + " in " + language;
            assertEquals(List.of(), LeftOut.unsaid(REGISTRY, document, language,
                    value -> Pdf.shows(text, value), rendering.notPrinted(), letterhead, where),
                    where + ": every value is in the letter or in its report");
        }
    }

    private static String content(SemanticDocument document, String path) {
        return document.value(SemanticPath.of(path)).map(SemanticValue::content).orElse("");
    }

    /**
     * No document of the corpus needs the section <i>Further details</i>: every value of a
     * real invoice has a place in the letter or is on the list of what it leaves out. The
     * section is the net under a term nobody thought of, and a letter that shows it for an
     * ordinary invoice is a letter that lacks a place.
     */
    @ParameterizedTest
    @MethodSource("instances")
    void noInstanceNeedsFurtherDetails(String instance) {
        for (RenderLanguage language : RenderLanguage.values()) {
            String text = Pdf.flat(new PdfRenderer().render(Corpus.instance(instance),
                    RenderOptions.defaults().withLanguage(language)));
            assertFalse(text.contains(Word.FURTHER_DETAILS.in(language)),
                    instance + " in " + language);
        }
    }

    @ParameterizedTest
    @MethodSource("examples")
    void everyValueOfAnExampleIsInItsLetter(String example) {
        SemanticDocument document = Corpus.example(example);
        for (RenderLanguage language : RenderLanguage.values()) {
            for (PageSize size : PageSize.values()) {
                assertEverythingIsShown(document, language, size, "examples/" + example);
                assertNothingIsLostUnsaid(document, language, size, "examples/" + example);
            }
            assertEveryCodeIsShown(document, language, "examples/" + example);
        }
    }

    /**
     * A document with a value at every path of the registry is printed whole by the letter
     * too. The corpus cannot make that statement: no real invoice uses every business term
     * of EN 16931-1 at once, and the letter has a place of its own for only a part of them.
     */
    @Test
    void everyTermOfTheRegistryIsInTheLetter() {
        for (RenderLanguage language : RenderLanguage.values()) {
            assertEverythingIsShown(Documents.everyTerm(), language, PageSize.A4,
                    "a document of every term");
            assertNothingIsLostUnsaid(Documents.everyTerm(), language, PageSize.A4,
                    "a document of every term");
            assertEveryCodeIsShown(Documents.everyTerm(), language,
                    "a document of every term");
        }
    }

    /** And so is a document rendered on the example letter template. */
    @Test
    void everyValueIsInTheLetterOnTheExampleTemplate() {
        SemanticDocument document = Corpus.example("standard-invoice");
        for (RenderLanguage language : RenderLanguage.values()) {
            byte[] pdf = new PdfRenderer().render(document, RenderOptions.defaults()
                    .withLanguage(language).withFurtherDetails(FurtherDetails.ALL)
                    .withTemplate(Templates.example("letter.json")));
            assertEquals(List.of(), missing(document, Pdf.text(pdf), language),
                    "every value is in the branded letter in " + language);
        }
    }

    /**
     * A letter asked for everything names every code it wrote a name for, once, under its
     * closing heading. Without that line the page would say {@code Stück} where the document
     * says {@code H87}, and a reader comparing the page with the file would find a value that
     * is not there.
     */
    @Test
    void aCodeWrittenUnderItsNameIsListedOnce() {
        String text = Pdf.flat(new PdfRenderer().render(Corpus.example("multiple-lines"),
                RenderOptions.defaults().withFurtherDetails(FurtherDetails.ALL)));

        String line = Word.CODE_UNIT.in(RenderLanguage.GERMAN) + " H87 = Stück";
        assertTrue(text.contains(line), "the code line is there: " + text);
        assertEquals(text.indexOf(line), text.lastIndexOf(line),
                "and it is there once, however many lines use the unit");
    }

    /**
     * A document of the 2026 edition is drawn by the letter as completely as by the
     * generic layout, and the two are measured against each other rather than each against
     * itself.
     *
     * <p>{@code PdfCoverageTest} makes the claim for the generic layout over a document of
     * every term of that registry. This makes it for the letter over the example the
     * repository ships, and asserts the same list of missing values for both layouts, so
     * that a term the letter loses cannot hide behind a term the generic layout loses too.
     *
     * <p>Skipped where this build carries no registry of that edition.
     */
    @Test
    @EnabledIf("carries2026")
    void aDocumentOfTheOtherEditionIsInBothLayoutsAlike() {
        Registry registry = Registry.forEdition("2026");
        SemanticDocument document = Corpus.example("edition-2026");
        for (RenderLanguage language : RenderLanguage.values()) {
            assertEquals(List.of(), shownBy(registry, document, language, Layout.GENERIC),
                    "every value of the 2026 example is in the generic rendering in "
                            + language);
            assertEquals(List.of(), shownBy(registry, document, language, Layout.LETTER),
                    "every value of the 2026 example is in the letter in " + language);
            for (SemanticDocument one : List.of(document, Documents.everyTerm(registry))) {
                assertNothingIsLostUnsaid(registry, one, language, PageSize.A4,
                        "a 2026 document");
            }
        }
    }

    static boolean carries2026() {
        return Registry.editionKeys().contains("2026");
    }

    /**
     * Returns the values a layout of a registry other than the default one leaves out,
     * each value looked for in the form that layout writes it: the letter writes a
     * percentage with the decimal places the document wrote, the generic layout with two.
     */
    private static List<String> shownBy(Registry registry, SemanticDocument document,
                                        RenderLanguage language, Layout layout) {
        byte[] pdf = new PdfRenderer(registry).render(document,
                RenderOptions.defaults().withLanguage(language).withLayout(layout)
                        .withFurtherDetails(FurtherDetails.ALL));
        return missing(registry, document, Pdf.text(pdf), language, layout);
    }

    private void assertEverythingIsShown(SemanticDocument document, RenderLanguage language,
                                         PageSize size, String what) {
        Rendering rendering = new PdfRenderer().renderWithReport(document,
                RenderOptions.defaults().withLanguage(language).withPageSize(size)
                        .withFurtherDetails(FurtherDetails.ALL));
        assertEquals(List.of(), missing(document, Pdf.text(rendering.pdf()), language),
                what + " in " + language + " on " + size + ": every value is in the letter");
        assertEquals(List.of(), rendering.notPrinted(), what + ": and nothing is reported");
    }

    /** Holds the default letter to its report. */
    private static void assertNothingIsLostUnsaid(SemanticDocument document,
                                                  RenderLanguage language, PageSize size,
                                                  String what) {
        assertNothingIsLostUnsaid(REGISTRY, document, language, size, what);
    }

    private static void assertNothingIsLostUnsaid(Registry registry, SemanticDocument document,
                                                  RenderLanguage language, PageSize size,
                                                  String what) {
        Rendering rendering = new PdfRenderer(registry).renderWithReport(document,
                RenderOptions.defaults().withLanguage(language).withPageSize(size));
        String text = Pdf.text(rendering.pdf());
        String where = what + " in " + language + " on " + size;
        assertEquals(List.of(), LeftOut.unsaid(registry, document, language,
                value -> Pdf.shows(text, value), rendering.notPrinted(), where),
                where + ": every value is in the letter or in its report");
    }

    /** Holds a letter that writes codes beside names to having every code on its pages. */
    private static void assertEveryCodeIsShown(SemanticDocument document,
                                               RenderLanguage language, String what) {
        Rendering rendering = new PdfRenderer().renderWithReport(document,
                RenderOptions.defaults().withLanguage(language).withCodes(Codes.SHOWN));
        List<String> missing = missing(document, Pdf.text(rendering.pdf()), language);
        missing.removeIf(one -> rendering.notPrinted().stream()
                .anyMatch(left -> one.startsWith(left.path() + " ")));
        document.values().forEach((path, value) -> {
            if (LeftOut.zeroSum(path, value)) {
                missing.remove(path + " = " + value.content());
            }
        });
        assertEquals(List.of(), missing, what + " in " + language + ": every code is there");
    }

    /** Returns the values of a document that the text of its letter does not carry. */
    private static List<String> missing(SemanticDocument document, String text,
                                        RenderLanguage language) {
        return missing(REGISTRY, document, text, language, Layout.LETTER);
    }

    /** The same, for the registry of the document's own edition and a chosen layout. */
    private static List<String> missing(Registry registry, SemanticDocument document,
                                        String text, RenderLanguage language, Layout layout) {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<SemanticPath, SemanticValue> entry : document.values().entrySet()) {
            SemanticPath path = entry.getKey();
            SemanticValue value = entry.getValue();
            SemanticType type = registry.datatype(path.term()).orElse(SemanticType.TEXT);
            String shown = layout == Layout.LETTER
                    ? Formats.asWritten(type, value.content(), language)
                    : Formats.value(type, value.content(), language);
            if (type != SemanticType.BINARY_OBJECT && !Pdf.shows(text, shown)) {
                missing.add(path + " = " + value.content());
            }
            for (String component : components(value)) {
                if (!Pdf.shows(text, component)) {
                    missing.add(path + " component = " + component);
                }
            }
        }
        return missing;
    }

    private static List<String> components(SemanticValue value) {
        List<String> components = new ArrayList<>();
        for (String component : new String[] {
                value.scheme(), value.schemeVersion(), value.mimeCode(), value.filename()}) {
            if (component != null) {
                components.add(component);
            }
        }
        return components;
    }
}

package de.bsnsoft.esj.render.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.pdf.EmbedOptions;
import de.bsnsoft.esj.pdf.FacturX;
import de.bsnsoft.esj.pdf.FacturXProfile;
import de.bsnsoft.esj.pdf.PageCheck;
import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.pdf.PageChecks;
import de.bsnsoft.esj.render.Layout;
import de.bsnsoft.esj.render.PdfRenderer;
import de.bsnsoft.esj.render.RenderLanguage;
import de.bsnsoft.esj.render.RenderOptions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The esj checks over the pages this project draws itself: whatever the layout, the language
 * and the template, every value they look for stands on the page of every instance of the
 * corpus, so an invoice sent with this tool raises no warning at whoever receives it.
 *
 * <p>It is the test against a false alarm. The renderer and the check know nothing of each
 * other: one writes 1.190,00 because a German reader does, the other finds it because it
 * knows how an amount of 1190 is written.
 */
class RenderedPagesTest {

    /** The templates of the repository, the default being the one with none. */
    private static final List<String> TEMPLATES = List.of("letterhead.json", "image.json",
            "letter.json", "letter-codes.json", "gross.json", "gross-letter.json");

    private static final PdfRenderer RENDERER = new PdfRenderer(Templates.withB2c());

    /**
     * The ways a document is drawn here: each layout in each language, and on templates, an
     * example on every one and an instance of the corpus on one of them, by its name.
     */
    private static Map<String, RenderOptions> pages(String name) {
        List<String> templates = name.indexOf('/') < 0 ? TEMPLATES
                : List.of(TEMPLATES.get(Math.floorMod(name.hashCode(), TEMPLATES.size())));
        Map<String, RenderOptions> pages = new LinkedHashMap<>();
        for (RenderLanguage language : RenderLanguage.values()) {
            RenderOptions options = RenderOptions.defaults().withLanguage(language)
                    .withHybrid(true);
            for (Layout layout : Layout.values()) {
                pages.put(layout + " " + language, options.withLayout(layout));
            }
            for (String template : templates) {
                pages.put(template + " " + language,
                        options.withTemplate(Templates.example(template)));
            }
        }
        return pages;
    }

    static Stream<String> documents() {
        return Stream.concat(Corpus.instances().stream(),
                Stream.concat(Corpus.EXAMPLES.stream(), Stream.of("b2c-gross")));
    }

    @ParameterizedTest
    @MethodSource("documents")
    void everyValueIsFoundOnThePagesOfItsOwnInvoice(String name) {
        SemanticDocument document = name.indexOf('/') < 0 ? Corpus.example(name)
                : Corpus.instance(name);
        // The renderings of one document have nothing to do with one another.
        List<String> alarms = pages(name).entrySet().parallelStream()
                .flatMap(page -> alarms(document, page.getValue(), page.getKey()).stream())
                .toList();
        assertEquals(List.of(), alarms, name);
    }

    private static List<String> alarms(SemanticDocument document, RenderOptions options,
                                       String how) {
        byte[] pages = RENDERER.render(document, options);
        FacturXProfile profile = FacturXProfile.ofSpecificationIdentifier(
                document.value(SemanticPath.of("/BG-2/BT-24")).orElseThrow().content())
                .orElseThrow();
        PageCheckReport report = PageChecks.run(FacturX.embed(pages, document,
                EmbedOptions.defaults().withProfile(profile)), document);
        List<String> alarms = new ArrayList<>();
        report.findings().forEach(finding -> alarms.add(how + ": " + finding));
        // The dates this project prints stand on its pages as dates, the due date too, apart
        // from a due date on the invoice date, which is the invoice date.
        for (PageCheck check : report.values()) {
            boolean date = switch (check.kind()) {
                case DELIVERY_DATE, PERIOD_START, PERIOD_END, DUE_DATE -> true;
                default -> false;
            };
            if (date && (check.status() != PageCheck.Status.FOUND || check.reason().isPresent())
                    && check.reason().orElse(null) != PageCheck.Reason.INVOICE_DAY) {
                alarms.add(how + ": " + check.kind().label() + " " + check.status().id()
                        + " " + check.reason().map(PageCheck.Reason::id).orElse(""));
            }
        }
        if (report.status() == PageCheckReport.Status.MATCH
                && report.values(PageCheck.Status.FOUND).isEmpty()) {
            alarms.add(how + ": nothing was found");
        }
        return alarms;
    }

    /** The other half: a page of another invoice is told apart, value by value. */
    @ParameterizedTest
    @MethodSource("layouts")
    void aValueThatIsNotTheOneOfThePageIsNamed(Layout layout, RenderLanguage language) {
        SemanticDocument shown = Corpus.example("standard-invoice");
        byte[] pages = new PdfRenderer().render(shown, RenderOptions.defaults()
                .withLanguage(language).withLayout(layout));
        Map<String, String> changed = Map.of(
                "/BT-1", "RE-2026-0043",
                "/BT-2", "2026-02-04",
                "/BG-13/BT-72", "2026-01-31",
                "/BG-16/BG-17/0/BT-84", "DE12500105170648489890",
                "/BG-22/BT-109", "24500",
                "/BG-22/BT-110", "4655",
                "/BG-22/BT-112", "29155",
                "/BG-22/BT-115", "29155",
                "/BG-23/0/BT-117", "4655",
                "/BG-23/0/BT-119", "7");
        changed.forEach((path, value) -> {
            SemanticPath at = SemanticPath.of(path);
            SemanticDocument other = shown.toBuilder()
                    .set(at, SemanticValue.of(value)).build();
            PageCheckReport report = PageChecks.run(pages, other);
            assertEquals(List.of(at), report.values(PageCheck.Status.MISSING).stream()
                    .map(PageCheck::path).toList(), layout + " " + language + " " + path);
            assertEquals(PageCheckReport.Status.MISMATCH, report.status(), path);
        });
        // The page prints the due date and the 30 days of its terms. Another due date is
        // neither, and the page does not say that the XML is wrong: that weighs nothing.
        PageCheckReport report = PageChecks.run(pages, shown.toBuilder()
                .set(SemanticPath.of("/BT-9"), SemanticValue.of("2026-03-06")).build());
        PageCheck due = report.values().stream()
                .filter(check -> check.kind() == PageCheck.Kind.DUE_DATE).findFirst()
                .orElseThrow();
        assertEquals(PageCheck.Status.NOT_COMPARED, due.status(), layout + " " + language);
        assertEquals(PageCheckReport.Status.MATCH, report.status(), layout + " " + language);
    }

    static Stream<Arguments> layouts() {
        return Stream.of(Layout.values()).flatMap(layout ->
                Stream.of(RenderLanguage.values()).map(language ->
                        Arguments.of(layout, language)));
    }
}

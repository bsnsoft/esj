package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.render.HtmlRenderer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What an invoice from a stranger can put into its own rendering.
 *
 * <p>An invoice is a document somebody else wrote, and a rendering of it is HTML that
 * somebody may open in a browser. This test states what the baseline rendering does with
 * content that was written to be more than content: markup stays text, a location the
 * rendering would have to follow is written as text unless its scheme is one a document may
 * ask a reader to follow, a value on its way into a script call is escaped for the string
 * literal it stands in, and a character that directs the reading order does not reach the
 * page. The last three are the work of {@code xsl/esj-html.xsl}, which imports the vendored
 * stylesheet and overrides the one rule that writes those places; the vendored bytes are
 * untouched.
 */
class UntrustedContentTest {

    /** Markup and the characters that would end an attribute or a string, in one value. */
    private static final String MARKUP = "<script>alert('x')</script> & \" ' <b>bold</b>";

    /** A location and a file name that are only what they say they are. */
    private static final String HARMLESS_LOCATION = "https://example.org/document.pdf";

    private static final String HARMLESS_FILENAME = "document.pdf";

    /** One literal of a script call: anything but a quote or a line end, or an escape. */
    private static final String LITERAL = "'((?:[^'\\\\\\r\\n]|\\\\.)*)'";

    /** The whole call that offers an attachment. */
    private static final Pattern DOWNLOAD = Pattern.compile("downloadData\\(" + LITERAL + ", "
            + LITERAL + ", " + LITERAL + "\\)");

    @Test
    void markupInTheTextOfAnInvoiceStaysText() {
        String html = new HtmlRenderer().render(withMarkup());

        assertEquals(2, Html.count(html, "<script"),
                "the two scripts the stylesheet inlines are still the only ones");
        assertFalse(html.contains("<script>alert('x')"),
                "the script element of the invoice did not become a script element");
        assertTrue(html.contains("&lt;script&gt;"),
                "it became the text it is");
        assertFalse(html.contains("<b>bold</b>"),
                "and neither did the invoice get to choose a font");
        assertTrue(Html.text(html).contains(MARKUP),
                "a reader sees exactly what the invoice wrote");
    }

    /**
     * BT-124, the location of an external document, decides where a link goes, so a
     * location of a scheme a reader would not want to follow is written as the text it is
     * and not as a link. The location is still on the page: a rendering that dropped it
     * would hide from the reader what the invoice says.
     */
    @Test
    void anExternalDocumentLocationOfAnUnknownSchemeIsNotALink() {
        String html = new HtmlRenderer().render(withMarkup());

        assertFalse(html.contains("href=\"javascript:"),
                "no link of the page goes where BT-124 asked it to go");
        assertTrue(Html.text(html).contains("javascript:alert('pwned')"),
                "and the reader still sees what BT-124 says");
    }

    /**
     * The same scheme in the spellings a browser reads as that scheme, or that a filter
     * looking for one word would let through, and other schemes that carry their own content.
     * No attribute of the page that a click follows holds any of them.
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "javascript:void(document.title='esj')",
            "JavaScript:void(0)",
            " \tjavascript:void(0)",
            "java\tscript:void(0)",
            "java\nscript:void(0)",
            "javascript://example.org/%0Avoid(0)",
            "vbscript:MsgBox(1)",
            "data:text/html,<i>esj</i>",
            "file:///etc/hosts",
            "//example.org/document.pdf",
            "x https://example.org/document.pdf"})
    void aLocationThatIsNoWebOrMailAddressIsNeverALink(String location) {
        String html = new HtmlRenderer().render(
                fixture("plain text", location, HARMLESS_FILENAME));

        List<String> targets = attributes(html, "href");
        assertEquals(List.of("#reference"), targets.stream()
                        .filter(target -> !target.startsWith("#") || target.contains("reference"))
                        .toList(),
                "the attachment is the one link of the document, and it stays on the page");
        assertTrue(Html.text(html).replaceAll("\\s+", "").contains(
                location.replaceAll("\\s+", "")), "the reader still sees the location");
    }

    /** A location of an ordinary scheme is a link, which is what the field is for. */
    @Test
    void anOrdinaryExternalDocumentLocationIsStillALink() {
        String html = new HtmlRenderer().render(
                fixture("plain text", HARMLESS_LOCATION, HARMLESS_FILENAME));

        assertTrue(html.contains("href=\"" + HARMLESS_LOCATION + "\""),
                "an http location is linked as it always was");
    }

    /**
     * The download link of an attachment carries BT-122, the media type and the file name
     * into the arguments of a script call, inside single quotes. An HTML serializer does
     * not escape an apostrophe inside an attribute delimited by double quotes, so an
     * apostrophe of the document would end the string literal it sits in and what follows
     * would be script. The three values are escaped for that literal instead.
     */
    @Test
    void anAttachmentCannotEndTheScriptCallItIsPassedTo() {
        String html = new HtmlRenderer().render(withMarkup());

        assertTrue(html.contains("onClick=\"downloadData("),
                "an attachment is offered through a script call");
        assertFalse(html.contains("'file'); alert('pwned'); //.pdf'"),
                "the apostrophe of the file name does not reach that call unescaped");
        assertTrue(html.contains("'file\\'); alert(\\'pwned\\'); //.pdf'"),
                "it reaches it escaped, so the file name is still the file name");
    }

    /**
     * The reference (BT-122) and the file name (BT-125) reach the script call as two of its
     * arguments. Read the way a browser reads them, as an attribute first and as script
     * then, the call has three string literals and nothing beside them, and the file name is
     * the one the document states.
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "Annex 1');document.title=('esj",
            "Annex \\');document.title=('esj",
            "Annex \\\\');document.title='esj';//",
            "Annex 1&#39;);document.title=(&#39;esj",
            "Annex \"1\" onmouseover=\"document.title='esj'",
            "Annex\n1');document.title='esj';//",
            "Annex 1\\"})
    void aQuoteInTheReferenceOrTheFileNameStaysInsideItsLiteral(String hostile) {
        String html = new HtmlRenderer().render(Corpus.example("standard-invoice").toBuilder()
                .set(SemanticPath.of("/BG-24/0/BT-122"), SemanticValue.of(hostile))
                .set(SemanticPath.of("/BG-24/0/BT-125"), attachment(hostile))
                .build());

        List<String> calls = attributes(html, "onClick").stream()
                .filter(call -> call.contains("downloadData")).toList();
        assertEquals(1, calls.size(), "one attachment, one call");
        Matcher call = DOWNLOAD.matcher(calls.get(0));
        assertTrue(call.matches(), "three string literals and nothing else: " + calls.get(0));
        assertEquals("application/pdf", literal(call.group(2)));
        assertEquals(hostile.replace('\n', ' '), literal(call.group(3)));
        assertEquals(1, attributes(html, "id").stream()
                .filter(literal(call.group(1))::equals).count(),
                "and the first names the element that holds the attachment");
        assertEquals(List.of(), attributes(html, "onmouseover"));
    }

    /**
     * A character that directs the reading order is invisible and makes a page read
     * differently from the document it was made from, so neither rendering passes one on.
     */
    @Test
    void aReadingOrderOverrideDoesNotReachThePage() {
        String reversed = "invoice\u202Efdp.txt";
        String html = new HtmlRenderer().render(
                fixture(reversed, HARMLESS_LOCATION, HARMLESS_FILENAME));

        assertFalse(html.contains("\u202E"),
                "the override did not reach the page");
        assertTrue(Html.text(html).contains("invoice fdp.txt"),
                "and what it sat in is still there, a space in its place");
    }

    /**
     * The same document twice, once with hostile content and once with content of the same
     * shape that is only text, gives renderings with the same elements in them. Whatever
     * the invoice wrote landed inside those elements and not between them.
     */
    @Test
    void theStylesheetIsTheOnlyAuthorOfTheMarkup() {
        String hostile = new HtmlRenderer().render(fixture(MARKUP, HARMLESS_LOCATION,
                HARMLESS_FILENAME));
        String harmless = new HtmlRenderer().render(fixture("plain text", HARMLESS_LOCATION,
                HARMLESS_FILENAME));

        assertEquals(Html.count(harmless, "<div"), Html.count(hostile, "<div"),
                "hostile content added no element to the rendering");
        assertEquals(Html.count(harmless, "<a "), Html.count(hostile, "<a "),
                "and no link");
    }

    private static SemanticDocument withMarkup() {
        return fixture(MARKUP, "javascript:alert('pwned')", "file'); alert('pwned'); //.pdf");
    }

    private static SemanticDocument fixture(String text, String location, String filename) {
        return Corpus.example("standard-invoice").toBuilder()
                .set(SemanticPath.of("/BG-1/0/BT-22"), SemanticValue.of(text))
                .set(SemanticPath.of("/BG-24/0/BT-122"), SemanticValue.of("reference"))
                .set(SemanticPath.of("/BG-24/0/BT-123"), SemanticValue.of("description " + text))
                .set(SemanticPath.of("/BG-24/0/BT-124"), SemanticValue.of(location))
                .set(SemanticPath.of("/BG-24/0/BT-125"), attachment(filename))
                .build();
    }

    private static SemanticValue attachment(String filename) {
        return new SemanticValue(Base64.getEncoder().encodeToString(
                "attachment".getBytes(StandardCharsets.UTF_8)),
                null, null, "application/pdf", filename);
    }

    /** The values of every attribute of that name, as a browser holds them. */
    private static List<String> attributes(String html, String name) {
        String markup = html.replaceAll("(?s)<(style|script).*?</\\1>", "");
        Pattern attribute = Pattern.compile("([^\\s\"=]+)=\"([^\"]*)\"");
        return Pattern.compile("<[A-Za-z](?:[^>\"]|\"[^\"]*\")*>").matcher(markup).results()
                .flatMap(tag -> attribute.matcher(tag.group()).results())
                .filter(found -> found.group(1).equalsIgnoreCase(name))
                .map(found -> unescape(found.group(2))).toList();
    }

    /** The character references an HTML serializer writes into an attribute, resolved. */
    private static String unescape(String attribute) {
        String text = Pattern.compile("&#(\\d+);").matcher(attribute).replaceAll(found ->
                Matcher.quoteReplacement(Character.toString(
                        Integer.parseInt(found.group(1)))));
        return text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&amp;", "&");
    }

    /** What a single-quoted script literal says: a backslash stands for what follows it. */
    private static String literal(String written) {
        return written.replaceAll("\\\\(.)", "$1");
    }
}

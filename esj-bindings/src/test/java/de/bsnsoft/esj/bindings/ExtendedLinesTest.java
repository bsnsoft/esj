package de.bsnsoft.esj.bindings;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.imports.ImportNote;
import de.bsnsoft.esj.imports.ImportResult;
import de.bsnsoft.esj.imports.InvoiceReader;
import de.bsnsoft.esj.json.Canonicalizer;
import de.bsnsoft.esj.json.EsjWriter;
import de.bsnsoft.esj.json.Limits;
import de.bsnsoft.esj.xr.XrImporter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The lines of a document of the profile EXTENDED of ZUGFeRD / Factur-X that are no invoice
 * lines, read by both importers.
 *
 * <p>{@code conformance/factur-x/extended-sub-lines.xml} states five lines: a heading, two
 * detail lines below it, a remark, and a line without a status. Three of them are invoiced.
 */
class ExtendedLinesTest {

    private static final String XML = "factur-x/extended-sub-lines.xml";

    private static final String EXTENDED =
            "urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended";

    /** What ZUGFeRD 2.0 wrote, which the code list of the profile still admits. */
    private static final String EXTENDED_2P0 =
            "urn:cen.eu:en16931:2017#conformant#urn:zugferd.de:2p0:extended";

    private static final String XRECHNUNG =
            "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0";

    static Stream<InvoiceReader> readers() {
        return Stream.of(new StreamingReader(), new XrImporter());
    }

    @ParameterizedTest
    @MethodSource("readers")
    void leavesOutTheHeadingAndTheRemark(InvoiceReader reader) {
        SemanticDocument document = reader.read(xml()).document();

        assertEquals(List.of("0101", "0102", "02"), lines(document));
        assertEquals("Desk lamp", content(document, "/BG-25/0/BG-31/BT-153"));
        assertEquals("-12.5", content(document, "/BG-25/2/BG-29/BT-146"));
        assertArrayEquals(Corpus.bytes(Corpus.ROOT + "factur-x/extended-sub-lines.esj.json"),
                EsjWriter.pretty().toBytes(document),
                "conformance/factur-x carries what both importers build");
    }

    @ParameterizedTest
    @MethodSource("readers")
    void reportsEachLineItLeftOut(InvoiceReader reader) {
        List<ImportNote> notes = reader.read(xml()).report().notes(ImportNote.Level.WARNING);

        assertEquals(2, notes.size(), notes.toString());
        for (ImportNote note : notes) {
            assertEquals(ImportNote.Kind.LINE_NOT_COUNTED, note.kind());
            assertEquals("BG-25", note.location());
        }
        assertTrue(notes.get(0).message().startsWith(
                "the line \"01\" (BT-126) has the status GROUP"), notes.get(0).message());
        assertTrue(notes.get(0).message().endsWith(
                "the detail lines it groups carry the amounts"), notes.get(0).message());
        assertTrue(notes.get(1).message().startsWith(
                "the line \"0103\" (BT-126) has the status INFORMATION"),
                notes.get(1).message());
    }

    @ParameterizedTest
    @MethodSource("readers")
    void leavesOutTheSameLinesUnderTheIdentifierOfZugferd20(InvoiceReader reader) {
        ImportResult result = reader.read(xml(EXTENDED, EXTENDED_2P0));

        assertEquals(EXTENDED_2P0, content(result.document(), "/BG-2/BT-24"));
        assertEquals(List.of("0101", "0102", "02"), lines(result.document()));
        assertEquals(2, result.report().notes(ImportNote.Kind.LINE_NOT_COUNTED).size());
    }

    /** XRechnung writes the same element with another meaning, and so may any other profile. */
    @ParameterizedTest
    @MethodSource("readers")
    void readsEveryLineOfAnotherProfile(InvoiceReader reader) {
        for (String profile : List.of(XRECHNUNG, "urn:cen.eu:en16931:2017",
                "urn:cen.eu:en16931:2017#compliant#urn:factur-x.eu:1p0:basic",
                "urn:cen.eu:en16931:2017#compliant#urn:zugferd.de:2p0:basic")) {
            ImportResult result = reader.read(xml(EXTENDED, profile));

            assertEquals(List.of("01", "0101", "0102", "0103", "02"), lines(result.document()));
            assertEquals(List.of(), result.report().notes(ImportNote.Kind.LINE_NOT_COUNTED));
        }
    }

    /** A status the profile does not know is a finding of its rules, not a line to drop. */
    @ParameterizedTest
    @MethodSource("readers")
    void keepsALineOfAStatusTheProfileDoesNotKnow(InvoiceReader reader) {
        ImportResult result = reader.read(xml(">INFORMATION<", ">REMARK<"));

        assertEquals(List.of("0101", "0102", "0103", "02"), lines(result.document()));
        assertEquals(1, result.report().notes(ImportNote.Kind.LINE_NOT_COUNTED).size());
    }

    /** Nothing a line that is left out carries is left in the document or in the report. */
    @ParameterizedTest
    @MethodSource("readers")
    void leavesNothingOfTheLineBehind(InvoiceReader reader) {
        byte[] noted = xml("<ram:LineID>01</ram:LineID>\n"
                        + "        <ram:LineStatusReasonCode>GROUP</ram:LineStatusReasonCode>",
                "<ram:LineID/>\n"
                        + "        <ram:LineStatusReasonCode> GROUP </ram:LineStatusReasonCode>\n"
                        + "        <ram:IncludedNote><ram:Content>A heading</ram:Content>"
                        + "</ram:IncludedNote>");

        ImportResult result = reader.read(noted);

        assertEquals(List.of("0101", "0102", "02"), lines(result.document()));
        assertEquals(List.of(ImportNote.Kind.LINE_NOT_COUNTED, ImportNote.Kind.LINE_NOT_COUNTED),
                result.report().notes(ImportNote.Level.WARNING).stream().map(ImportNote::kind)
                        .toList(),
                "the empty identifier of the heading is no observation about the invoice");
        assertTrue(result.report().notes().get(0).message().startsWith(
                "a line without an identifier (BT-126)"), result.report().notes().toString());
    }

    /** A line identifier is content a stranger wrote, so a note escapes and shortens it. */
    @ParameterizedTest
    @MethodSource("readers")
    void doesNotLetALineIdentifierWriteTheReport(InvoiceReader reader) {
        String message = reader.read(xml("<ram:LineID>01</ram:LineID>",
                "<ram:LineID>\u202e\"" + "9".repeat(5000) + "</ram:LineID>"))
                .report().notes().get(0).message();

        assertTrue(message.startsWith("the line \"\\u202e\\\"999"), message.substring(0, 60));
        assertTrue(message.length() < 400, "a note is a line: " + message.length());
    }

    /**
     * The room a line took is given back with it: a document that fits its bounds exactly is
     * read whole, although the source states more than fits.
     */
    @Test
    void theBoundsAreThoseOfTheDocumentThatIsWritten() {
        SemanticDocument whole = new StreamingReader().read(xml()).document();
        int values = whole.values().size();
        long bytes = Canonicalizer.canonicalBytes(whole).length;

        ImportResult exact = new StreamingReader(ReaderOptions.defaults().withLimits(
                Limits.defaults().withMaxValues(values).withMaxDocumentBytes(bytes)))
                .read(xml());

        assertEquals(whole.values(), exact.document().values());
        assertEquals(List.of(), exact.report().notes(ImportNote.Kind.LIMIT_REACHED));

        ImportResult tight = new StreamingReader(ReaderOptions.defaults().withLimits(
                Limits.defaults().withMaxDocumentBytes(bytes - 1))).read(xml());
        assertFalse(tight.report().notes(ImportNote.Kind.LIMIT_REACHED).isEmpty());
    }

    private static List<String> lines(SemanticDocument document) {
        return IntStream.range(0, 9).mapToObj(i -> content(document, "/BG-25/" + i + "/BT-126"))
                .takeWhile(line -> line != null).toList();
    }

    private static String content(SemanticDocument document, String path) {
        return document.value(SemanticPath.of(path)).map(value -> value.canonicalContent())
                .orElse(null);
    }

    private static byte[] xml() {
        return Corpus.bytes(Corpus.ROOT + XML);
    }

    private static byte[] xml(String from, String to) {
        String xml = new String(xml(), StandardCharsets.UTF_8);
        assertTrue(xml.contains(from), from);
        return xml.replace(from, to).getBytes(StandardCharsets.UTF_8);
    }
}

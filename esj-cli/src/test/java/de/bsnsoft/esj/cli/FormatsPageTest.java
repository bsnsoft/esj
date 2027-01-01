package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The marks of {@code docs/formats.md}: for each BT-24 the page names, in each syntax it
 * names, {@code esj validate} checks the core and the profile, or says that it does not.
 *
 * <p>Every document is an instance of the corpus with its BT-24 replaced, so a mark is about
 * which rules run and not about whether this invoice meets them.
 */
class FormatsPageTest {

    private static final String PAGE = "docs/formats.md";

    private static final String INSTANCE = "conformance/kosit/business-cases/standard/"
            + "01.01a-INVOICE_";

    private static final String XRECHNUNG =
            "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0";

    /** A row: the name, BT-24 in backquotes, the syntaxes, the core and the profile. */
    private static final Pattern ROW = Pattern.compile(
            "(?m)^\\| ([^|]+) \\| `(urn:[^`]+)` \\| ([^|]+) \\| ([^|]+) \\| ([^|]+) \\|$");

    private static final Pattern CORE = Pattern.compile("\"core\"\\s*:\\s*\"([a-z-]+)\"");

    private static final Pattern PROFILE = Pattern.compile(
            "\"profile\"\\s*:\\s*\\{[^}]*\"status\"\\s*:\\s*\"([a-z-]+)\"");

    @TempDir
    private Path directory;

    /** One line of the table in one of its syntaxes. */
    record Mark(String invoice, String id, String syntax, String core, String profile) {
        @Override
        public String toString() {
            return invoice + ", " + syntax;
        }
    }

    static Stream<Mark> marks() {
        Matcher row = ROW.matcher(Fixtures.text(PAGE));
        Stream.Builder<Mark> marks = Stream.builder();
        while (row.find()) {
            for (String syntax : row.group(3).split(", ")) {
                marks.add(new Mark(row.group(1), row.group(2), syntax,
                        row.group(4).split(" ")[0], row.group(5).split(" ")[0]));
            }
        }
        return marks.build();
    }

    @Test
    void thePageHasItsRows() {
        List<Mark> marks = marks().toList();

        assertEquals(20, marks.size(), marks.toString());
        assertTrue(marks.stream().anyMatch(mark -> mark.profile().equals("✓")));
        assertTrue(marks.stream().anyMatch(mark -> mark.profile().equals("–")));
    }

    @ParameterizedTest
    @MethodSource("marks")
    void aMarkIsWhatTheToolDoes(Mark mark) throws IOException {
        String source = Fixtures.text(INSTANCE
                + (mark.syntax().equals("UBL") ? "ubl.xml" : "uncefact.xml"));
        assertTrue(source.contains(">" + XRECHNUNG + "<"), "BT-24 of the instance");
        Path file = directory.resolve("invoice.xml");
        Files.write(file, source.replace(">" + XRECHNUNG + "<", ">" + mark.id() + "<")
                .getBytes(StandardCharsets.UTF_8));

        Cli.Run run = Cli.run("validate", "--output", "json", file.toString());

        assertEquals("✓", mark.core());
        assertFalse(found(CORE, run.text()).equals("not-decided"), run.text());
        String profile = found(PROFILE, run.text());
        switch (mark.profile()) {
            case "✓" -> assertTrue(List.of("met", "violated").contains(profile), profile);
            case "–" -> {
                assertEquals("not-decided", profile);
                assertEquals(ExitCode.INDETERMINATE, run.exitCode(), run.text());
            }
            default -> assertEquals(mark.profile(), profile);
        }
    }

    /** What the page says about ZUGFeRD 1.0: refused, and its XML still handed out. */
    @Test
    void theOldFormatIsRecognisedAndItsXmlHandedOut() throws IOException {
        Path pdf = directory.resolve("old.pdf");
        Files.write(pdf, TestPdfs.facturX(TestPdfs.ZUGFERD_1, TestPdfs.ZUGFERD_1_INVOICE,
                "BASIC"));
        Path xml = directory.resolve("old.xml");

        Cli.Run refused = Cli.run("validate", pdf.toString());
        Cli.Run extracted = Cli.run("extract", pdf.toString(), "--out", xml.toString());

        assertEquals(ExitCode.UNSUPPORTED, refused.exitCode(), refused.err());
        assertTrue(refused.err().contains("ZUGFeRD 1.0"), refused.err());
        assertEquals(ExitCode.SUCCESS, extracted.exitCode(), extracted.err());
        assertArrayEquals(TestPdfs.ZUGFERD_1_INVOICE, Files.readAllBytes(xml));
    }

    /** What the page says about the two profiles that are no invoice of the standard. */
    @ParameterizedTest
    @CsvSource({"MINIMUM, urn:factur-x.eu:1p0:minimum", "BASIC WL, urn:factur-x.eu:1p0:basicwl"})
    void aProfileOfBookingDataIsNoInvoice(String profile, String id) throws IOException {
        byte[] xml = Fixtures.text(INSTANCE + "uncefact.xml")
                .replace(">" + XRECHNUNG + "<", ">" + id + "<").getBytes(StandardCharsets.UTF_8);
        Path pdf = directory.resolve("booking.pdf");
        Files.write(pdf, TestPdfs.facturX("factur-x.xml", xml, profile));

        Cli.Run run = Cli.run("validate", pdf.toString());

        assertTrue(run.text().contains("not an EN 16931 invoice"), run.text() + run.err());
        assertFalse(run.text().strip().endsWith("\nVALID"), run.text());
    }

    private static String found(Pattern pattern, String json) {
        Matcher matcher = pattern.matcher(json);
        assertTrue(matcher.find(), json);
        return matcher.group(1);
    }
}

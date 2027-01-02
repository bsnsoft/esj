package de.bsnsoft.esj.check;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.check.internal.BadgeGlyphs;
import de.bsnsoft.esj.xr.internal.XmlFrontDoor;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

/**
 * The badge: the same picture for the same answer, self-contained, readable in both
 * appearances, and drawn from outlines that the program in {@code dist/artwork} makes.
 *
 * <p>{@code -Desj.badge.writeGoldens=true} writes the twenty-four goldens anew.
 */
class BadgeTest {

    private static final Path GOLDENS = Path.of("src/test/resources/de/bsnsoft/esj/check/badge");

    private static final AnswerText CHECKED = new AnswerText(
            "Geprüft: Aufbau, EN 16931.", "Checked: structure, EN 16931.");

    /** An answer of each kind, as the goldens show it. */
    static Answer answer(AnswerKind kind) {
        return answer(kind, 2);
    }

    /** An answer of each kind, with some points where the kind has points. */
    static Answer answer(AnswerKind kind, int points) {
        AnswerPoint point = new AnswerPoint(AnswerPoint.Topic.RULE, Optional.of("BR-CO-15"),
                List.of("/BG-22/BT-112"), new AnswerText("Gesamtbetrag stimmt nicht",
                        "Total does not add up"), new AnswerText("Text.", "Text."),
                Optional.empty(), List.of(), Optional.empty());
        return switch (kind) {
            case CLEAR, PARTIAL -> new Answer(kind, Optional.empty(), List.of(), List.of(),
                    CHECKED);
            case REVIEW, CORRECTION, DO_NOT_PAY -> new Answer(kind, Optional.empty(),
                    java.util.Collections.nCopies(points, point), List.of(), CHECKED);
            case NO_INVOICE -> new Answer(kind, Optional.of(NoInvoiceReason.NO_INVOICE_IN_PDF),
                    List.of(), List.of(), CHECKED);
        };
    }

    static String name(AnswerKind kind, AnswerLanguage language, Badge.Appearance look) {
        return kind.token() + "-" + language.tag() + "-"
                + look.name().toLowerCase(Locale.ROOT) + ".svg";
    }

    /** The version in the description, which changes with every release, made constant. */
    static String withoutVersion(String svg) {
        return svg.replaceAll("ESJ [0-9][0-9A-Za-z.-]*\\.</desc>", "ESJ VERSION.</desc>");
    }

    @Test
    void everyAnswerInBothLanguagesAndBothAppearancesMatchesItsGolden() throws IOException {
        boolean write = Boolean.getBoolean("esj.badge.writeGoldens");
        List<String> differ = new ArrayList<>();
        for (AnswerKind kind : AnswerKind.values()) {
            for (AnswerLanguage language : AnswerLanguage.values()) {
                for (Badge.Appearance look : Badge.Appearance.values()) {
                    String svg = withoutVersion(Badge.svg(answer(kind), language, look));
                    Path golden = GOLDENS.resolve(name(kind, language, look));
                    if (write) {
                        Files.createDirectories(GOLDENS);
                        Files.writeString(golden, svg, StandardCharsets.UTF_8);
                    } else if (!svg.equals(Files.readString(golden, StandardCharsets.UTF_8))) {
                        differ.add(golden.getFileName().toString());
                    }
                }
            }
        }
        assertEquals(List.of(), differ);
    }

    @Test
    void thePicturesOfTheDocumentationAreWhatEsjDraws() throws IOException {
        boolean write = Boolean.getBoolean("esj.badge.writeGoldens");
        Path pages = Path.of("..", "docs", "answer");
        List<String> differ = new ArrayList<>();
        for (AnswerKind kind : AnswerKind.values()) {
            for (AnswerLanguage language : AnswerLanguage.values()) {
                for (Badge.Appearance look : Badge.Appearance.values()) {
                    // The English pages show both appearances, README.de.md the light one.
                    boolean german = language == AnswerLanguage.DE;
                    if (german && look != Badge.Appearance.LIGHT) {
                        continue;
                    }
                    String svg = Badge.svg(answer(kind), language, look)
                            .replaceAll(" ESJ [0-9][0-9A-Za-z.-]*\\.</desc>", " ESJ.</desc>");
                    Path picture = pages.resolve(kind.token() + "-" + (german ? "de-" : "")
                            + look.name().toLowerCase(Locale.ROOT) + ".svg");
                    if (write) {
                        Files.createDirectories(pages);
                        Files.writeString(picture, svg, StandardCharsets.UTF_8);
                    } else if (!svg.equals(Files.readString(picture, StandardCharsets.UTF_8))) {
                        differ.add(picture.toString());
                    }
                }
            }
        }
        assertEquals(List.of(), differ, "write them with -Desj.badge.writeGoldens=true");
    }

    @Test
    void theSameAnswerGivesTheSameBytes() {
        for (AnswerKind kind : AnswerKind.values()) {
            assertEquals(Badge.svg(answer(kind), AnswerLanguage.DE, Badge.Appearance.LIGHT),
                    Badge.svg(answer(kind), AnswerLanguage.DE, Badge.Appearance.LIGHT));
        }
    }

    @Test
    void theInkStandsOutFromTheGroundByAtLeastFourAndAHalf() {
        for (AnswerKind kind : AnswerKind.values()) {
            for (Badge.Appearance look : Badge.Appearance.values()) {
                String[] colours = Badge.colours(kind, look);
                double ratio = contrast(colours[0], colours[1]);
                assertTrue(ratio >= 4.5, kind + " " + look + ": " + ratio);
            }
        }
    }

    @Test
    void theBadgeParsesWithTheHardenedReaderAndLoadsNothing() throws Exception {
        for (AnswerKind kind : AnswerKind.values()) {
            for (AnswerLanguage language : AnswerLanguage.values()) {
                for (Badge.Appearance look : Badge.Appearance.values()) {
                    String svg = Badge.svg(answer(kind), language, look);
                    List<String> seen = new ArrayList<>();
                    XMLReader reader = XmlFrontDoor.newXmlReader();
                    reader.setContentHandler(new DefaultHandler() {
                        @Override
                        public void startElement(String uri, String local, String qName,
                                                 Attributes attributes) {
                            seen.add(local);
                            for (int i = 0; i < attributes.getLength(); i++) {
                                String name = attributes.getLocalName(i);
                                String value = attributes.getValue(i);
                                assertFalse(name.contains("href") || name.equals("style")
                                        || name.startsWith("on"), name);
                                assertFalse(value.contains("url("), value);
                            }
                        }
                    });
                    reader.parse(new InputSource(new ByteArrayInputStream(
                            svg.getBytes(StandardCharsets.UTF_8))));
                    assertEquals("svg", seen.get(0));
                    assertTrue(List.of("svg", "title", "desc", "rect", "path", "g", "circle")
                            .containsAll(seen), seen.toString());
                    for (String banned : List.of("<script", "href", "<style", "url(",
                            "<image", "<text", "@font-face")) {
                        assertFalse(svg.contains(banned), banned);
                    }
                    assertTrue(svg.contains("role=\"img\""));
                    // Two badges in one page must not share an id.
                    assertFalse(svg.contains(" id="), svg);
                }
            }
        }
    }

    @Test
    void theBadgeSaysItsHeadlineAndWhatWasChecked() {
        String svg = Badge.svg(answer(AnswerKind.CORRECTION), AnswerLanguage.DE,
                Badge.Appearance.LIGHT);
        assertTrue(svg.contains("aria-label=\"Berichtigung nötig (ESJ)\""), svg);
        assertTrue(svg.contains("<title>Berichtigung nötig (ESJ)</title>"), svg);
        assertTrue(svg.contains("<desc>Geprüft: Aufbau, EN 16931. ESJ "), svg);
    }

    /**
     * Every badge has one size, in both languages and for every kind, up to 99 points: the
     * width the widest headline needs. No headline reaches the line before the mark.
     */
    @Test
    void everyBadgeHasOneSizeAndNoTextReachesTheLine() {
        java.util.Set<String> sizes = new java.util.TreeSet<>();
        java.util.regex.Pattern size = java.util.regex.Pattern.compile(
                "width=\"(\\d+)\" height=\"(\\d+)\"");
        java.util.regex.Pattern line = java.util.regex.Pattern.compile(
                "<path d=\"M([0-9.]+) 7V21\"");
        for (AnswerKind kind : AnswerKind.values()) {
            int most = kind == AnswerKind.REVIEW ? 99 : 1;
            for (int n = 1; n <= most; n++) {
                for (AnswerLanguage language : AnswerLanguage.values()) {
                    for (Badge.Appearance appearance : Badge.Appearance.values()) {
                        Answer answer = answer(kind, n);
                        String svg = Badge.svg(answer, language, appearance);
                        java.util.regex.Matcher found = size.matcher(svg);
                        assertTrue(found.find(), svg);
                        sizes.add(found.group(1) + "x" + found.group(2));
                        java.util.regex.Matcher at = line.matcher(svg);
                        assertTrue(at.find(), svg);
                        double end = Badge.width(answer.headline().in(language));
                        assertTrue(end + 4 <= Double.parseDouble(at.group(1)),
                                answer.headline().in(language) + " reaches the line");
                    }
                }
            }
        }
        Answer password = new Answer(AnswerKind.NO_INVOICE,
                Optional.of(NoInvoiceReason.PASSWORD), List.of(), List.of(),
                new AnswerText("Geprüft: Art der Datei.", "Checked: kind of file."));
        for (AnswerLanguage language : AnswerLanguage.values()) {
            java.util.regex.Matcher found = size.matcher(Badge.svg(password, language,
                    Badge.Appearance.LIGHT));
            assertTrue(found.find());
            sizes.add(found.group(1) + "x" + found.group(2));
        }
        assertEquals(1, sizes.size(), sizes.toString());
    }

    @Test
    void everyCharacterOfEveryHeadlineHasAnOutline() {
        for (AnswerKind kind : AnswerKind.values()) {
            for (int n = 1; n <= 120; n++) {
                for (AnswerLanguage language : AnswerLanguage.values()) {
                    String text = de.bsnsoft.esj.check.internal.Sentences.headline(kind, n)
                            .in(language);
                    assertTrue(BadgeGlyphs.covers(BadgeGlyphs.Face.BOLD, text), text);
                }
            }
        }
        assertTrue(BadgeGlyphs.covers(BadgeGlyphs.Face.REGULAR, "ESJ"));
    }

    @Test
    void theOutlinesAreWhatTheProgramInTheRepositoryMakes() throws Exception {
        Path root = Path.of("..").toAbsolutePath().normalize();
        Path program = root.resolve("dist/artwork/Glyphs.java");
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Process process = new ProcessBuilder(java.toString(), "-Djava.awt.headless=true",
                program.toString(), "--print").directory(root.toFile()).start();
        byte[] printed;
        try (InputStream out = process.getInputStream()) {
            printed = out.readAllBytes();
        }
        assertTrue(process.waitFor(120, TimeUnit.SECONDS));
        assertEquals(0, process.exitValue(),
                new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8));
        byte[] file;
        try (InputStream in = Badge.class.getResourceAsStream(
                "/de/bsnsoft/esj/check/badge/glyphs.txt")) {
            file = in.readAllBytes();
        }
        assertEquals(new String(file, StandardCharsets.UTF_8),
                new String(printed, StandardCharsets.UTF_8));
    }

    private static double contrast(String a, String b) {
        double x = luminance(a);
        double y = luminance(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }

    private static double luminance(String colour) {
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = Integer.parseInt(colour.substring(1 + 2 * i, 3 + 2 * i), 16) / 255.0;
            c[i] = v <= .03928 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
        }
        return .2126 * c[0] + .7152 * c[1] + .0722 * c[2];
    }
}

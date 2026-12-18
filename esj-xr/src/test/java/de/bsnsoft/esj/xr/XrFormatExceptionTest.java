package de.bsnsoft.esj.xr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.Problem;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * One exception type reports both a document the importer cannot read and a failure of the
 * importer's own setup, so that a caller that catches it today keeps catching it; the kind
 * of its problem tells the two apart.
 */
class XrFormatExceptionTest {

    @Test
    void aFailureOfTheDocumentIsData() {
        assertEquals(Problem.Kind.DATA, new XrFormatException("m").problem().kind());
        assertEquals(Problem.Kind.DATA,
                new XrFormatException("m", new IllegalStateException()).problem().kind());
    }

    @Test
    void aFailureOfTheSetupIsSetupAndKeepsMessageAndCause() {
        IllegalStateException cause = new IllegalStateException("no parser");
        XrFormatException setup = XrFormatException.setup("no parser here", cause);
        Problem problem = setup.problem();
        assertEquals(Problem.Kind.SETUP, problem.kind());
        assertEquals(Optional.empty(), problem.code());
        assertEquals(Optional.empty(), problem.path());
        assertEquals("no parser here", problem.message());
        assertSame(cause, setup.getCause());
        assertNull(XrFormatException.setup("missing", null).getCause());
    }

    @Test
    void theKindSurvivesSerialization() throws IOException, ClassNotFoundException {
        XrFormatException copy = roundTrip(XrFormatException.setup("missing", null));
        assertEquals(Problem.Kind.SETUP, copy.problem().kind());
        assertEquals(Problem.Kind.DATA, roundTrip(new XrFormatException("m")).problem().kind());
    }

    /** The three places that fail on the setup and not on the document say so. */
    @Test
    void theStylesheetsAndTheParserReportTheirFailureAsSetup() throws IOException {
        Path sources = Path.of("src/main/java/de/bsnsoft/esj/xr");
        String transformer = Files.readString(sources.resolve("XrTransformer.java"),
                StandardCharsets.UTF_8);
        String frontDoor = Files.readString(sources.resolve("internal/XmlFrontDoor.java"),
                StandardCharsets.UTF_8);
        assertEquals(2, count(transformer, "XrFormatException.setup(\"the stylesheet "));
        assertEquals(1, count(frontDoor, "XrFormatException.setup(\"no XML parser"));
        assertTrue(transformer.contains("new XrFormatException(\"the document could not be"),
                "a document that fails the transformation stays a failure of the document");
    }

    private static int count(String text, String needle) {
        int count = 0;
        for (int at = text.indexOf(needle); at >= 0; at = text.indexOf(needle, at + 1)) {
            count++;
        }
        return count;
    }

    private static XrFormatException roundTrip(XrFormatException exception)
            throws IOException, ClassNotFoundException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(exception);
        }
        try (ObjectInputStream in = new ObjectInputStream(
                new ByteArrayInputStream(bytes.toByteArray()))) {
            return assertInstanceOf(XrFormatException.class, in.readObject());
        }
    }
}

package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.render.RenderTemplate;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The templates and the extension registry the tests of this module render with.
 *
 * <p>The example templates of {@code examples/templates/} are the ones a reader of the
 * repository sees, so they are the ones the tests use: a template that is broken is a
 * failing build rather than a surprise for whoever copies it.
 *
 * <p>{@link #withB2c()} is the core registry with the B2C extension of {@code model/b2c/}
 * loaded beside it, which is the registry {@code esj render --extension b2c} works
 * against. The layout does not need it — a template carries the identifier, the place, the
 * label and the data type of every term it gives a place to — and the tests that render
 * without it say so.
 */
final class Templates {

    /** Where the example templates sit on the test classpath. */
    private static final String DIRECTORY = "/examples/templates/";

    private Templates() {
        throw new AssertionError("no instances");
    }

    /** Returns the directory the example templates were copied into for the tests. */
    static Path directory() {
        return directory(DIRECTORY);
    }

    /** Returns the directory the artwork of the smoke cases was copied into for the tests. */
    static Path artwork() {
        return directory("/dist/artwork/");
    }

    private static Path directory(String resource) {
        URL url = Templates.class.getResource(resource);
        assertNotNull(url, resource + " is on the test classpath");
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Reads an example template of the repository the way a caller of the library reads
     * one: from its file, with the files it names beside it.
     *
     * @param file the name of the template file
     * @return the template
     */
    static RenderTemplate example(String file) {
        return RenderTemplate.read(directory().resolve(file));
    }

    /**
     * Reads an example template into the model the layouts read, for a test that asks
     * what the file says rather than what a rendering shows.
     *
     * @param file the name of the template file
     * @return the parsed template
     */
    static Template parsed(String file) {
        return Template.read(directory().resolve(file));
    }

    /**
     * Reads a template written in the test itself into the model the layouts read, with
     * its references answered out of the example directory.
     *
     * @param json the template
     * @return the parsed template
     */
    static Template parse(String json) {
        return Template.of(json.getBytes(StandardCharsets.UTF_8), Templates::beside);
    }

    /**
     * Reads a template written in the test itself, whose references are answered out of
     * the example directory.
     *
     * @param json the template
     * @return the template
     */
    static RenderTemplate of(String json) {
        return RenderTemplate.of(json.getBytes(StandardCharsets.UTF_8), Templates::beside);
    }

    /**
     * Reads a template written in the test itself that refers to one file the test drew,
     * with every other reference answered out of the example directory.
     *
     * <p>The busy letterhead of {@link Artwork#busyLetterhead()} is such a file: it is a
     * test fixture rather than an example of the repository, because what it is for is to
     * be in the way.
     *
     * @param json      the template
     * @param reference the name the template refers to that file by
     * @param file      the file
     * @return the template
     */
    static RenderTemplate of(String json, String reference, byte[] file) {
        return RenderTemplate.of(json.getBytes(StandardCharsets.UTF_8),
                name -> reference.equals(name) ? file : beside(name));
    }

    /** Returns the core registry with the B2C extension registry loaded beside it. */
    static Registry withB2c() {
        return Registry.en16931().withExtension(Registry.b2cExtension());
    }

    /** Answers a reference out of the example directory, or with nothing where there is none. */
    private static byte[] beside(String reference) {
        try (InputStream in = Templates.class.getResourceAsStream(DIRECTORY + reference)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

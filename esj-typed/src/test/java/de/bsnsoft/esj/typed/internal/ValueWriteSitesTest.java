package de.bsnsoft.esj.typed.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Holds every module but {@code esj-core} to one way of turning a Java value into a value
 * of a document: through {@link Writing}, which names the path a refused value was to be
 * written at.
 *
 * <p>A factory of {@code SemanticValue} may appear outside {@code esj-core} only as the
 * supplier handed to {@code Writing.set} — written {@code () -> SemanticValue.…} in a file
 * that imports {@code Writing} — or in a file named below, with the reason it needs no
 * place.
 */
class ValueWriteSitesTest {

    private static final Path REPOSITORY = Path.of("..");

    private static final Pattern FACTORY = Pattern.compile(
            "(\\(\\)\\s*->\\s*)?(?:SemanticValue\\s*(?:\\.|::)\\s*"
                    + "(?:of\\w*|identifier|binary)\\b|new\\s+SemanticValue\\s*\\()");

    private static final Map<String, String> ALLOWED = Map.of(
            "esj-typed/src/main/java/de/bsnsoft/esj/typed/internal/Writers.java",
            "the writer table: every writer is applied inside Writing.set, by Editors.set and"
                    + " TermValueList.append",
            "esj-typed/src/main/java/de/bsnsoft/esj/typed/build/Profile.java",
            "profile defaults: literals of the generated profile tables; a refusal is a defect"
                    + " of the generator, not of the caller's data",
            "esj-generator/src/main/java/de/bsnsoft/esj/generator/BuilderSources.java",
            "writes the source of Profile.java",
            "esj-cli/src/main/java/de/bsnsoft/esj/cli/GetCommand.java",
            "a probe document with the fixed content \"?\", never a value of the input",
            "esj-bindings/src/main/java/de/bsnsoft/esj/bindings/SemanticEmitter.java",
            "a reader: a refused content becomes an import note at its path, or a"
                    + " BindingFormatException that names the path and the code",
            "esj-xr/src/main/java/de/bsnsoft/esj/xr/XrMapper.java",
            "a reader: a refused content becomes an import note at its path",
            "esj-render/src/main/java/de/bsnsoft/esj/render/internal/Aside.java",
            "a copy of a value of the document with two noncharacters replaced, which nothing"
                    + " refuses: the document held a value there already");

    @Test
    void noModuleBuildsAValueOutsideTheWritingHelper() throws IOException {
        List<String> found = new ArrayList<>();
        List<String> unused = new ArrayList<>(ALLOWED.keySet());
        int files;
        try (Stream<Path> modules = Files.list(REPOSITORY)) {
            List<Path> sources = modules
                    .filter(module -> !module.getFileName().toString().equals("esj-core"))
                    .map(module -> module.resolve("src/main/java"))
                    .filter(Files::isDirectory)
                    .flatMap(ValueWriteSitesTest::javaFiles)
                    .toList();
            files = sources.size();
            for (Path source : sources) {
                String name = REPOSITORY.relativize(source).toString().replace('\\', '/');
                String text = Files.readString(source, StandardCharsets.UTF_8);
                Matcher factory = FACTORY.matcher(text);
                boolean any = false;
                while (factory.find()) {
                    any = true;
                    if (ALLOWED.containsKey(name)) {
                        continue;
                    }
                    boolean supplied = factory.group(1) != null
                            && text.contains("import de.bsnsoft.esj.typed.internal.Writing;");
                    if (!supplied) {
                        found.add(name + ": " + factory.group());
                    }
                }
                if (any) {
                    unused.remove(name);
                }
            }
        }
        assertTrue(files > 100, () -> "the scan found only " + files + " source files");
        assertEquals(List.of(), found);
        assertEquals(List.of(), unused, "a file is allowed that no longer needs it");
    }

    private static Stream<Path> javaFiles(Path directory) {
        try {
            return Files.walk(directory).filter(path -> path.toString().endsWith(".java"))
                    .toList().stream();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

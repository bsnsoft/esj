package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.EsjException;
import de.bsnsoft.esj.HasProblem;
import de.bsnsoft.esj.Problem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every concrete exception of this project states the kind of its problem itself, so that a
 * caller can tell a defect of the data from a limit, a setup that cannot serve the request
 * and a defect of the project, whichever module threw it.
 *
 * <p>The test finds the classes in the sources of every module, so that an exception added
 * later is held to the rule without being listed here; this module has all of them on its
 * test class path.
 */
class ExceptionKindsTest {

    private static final Path REPOSITORY = Path.of("..");

    private static final Pattern PACKAGE = Pattern.compile("^package\\s+([\\w.]+);",
            Pattern.MULTILINE);

    private static final Pattern TYPE = Pattern.compile(
            "^(?:public\\s+|final\\s+|abstract\\s+|sealed\\s+|non-sealed\\s+)*"
                    + "(?:class|record)\\s+(\\w+)", Pattern.MULTILINE);

    @Test
    void everyConcreteExceptionStatesItsKind() throws Exception {
        Set<String> names = new TreeSet<>();
        List<String> silent = new ArrayList<>();
        for (Class<?> type : exceptions()) {
            if (Modifier.isAbstract(type.getModifiers())) {
                continue;
            }
            Method problem = type.getMethod("problem");
            if (problem.getDeclaringClass() != type
                    || problem.getDeclaringClass() == EsjException.class) {
                silent.add(type.getName());
            }
            names.add(type.getSimpleName());
        }
        assertEquals(List.of(), silent, "these exceptions leave their kind to EsjException");
        assertTrue(names.size() >= 25, () -> "found only " + names);
        assertTrue(names.contains("InvoiceArgumentException"), names::toString);
        assertTrue(names.contains("PolicyPreconditionException"), names::toString);
    }

    @Test
    void theKindsAreTheOnesTheDocumentationLists() {
        assertEquals(Problem.Kind.SETUP, new de.bsnsoft.esj.syntax.PackException("m")
                .problem().kind());
        assertEquals(Problem.Kind.SETUP, new de.bsnsoft.esj.rules.RulePackException("m")
                .problem().kind());
        assertEquals(Problem.Kind.SETUP, new de.bsnsoft.esj.render.TemplateException("m")
                .problem().kind());
        assertEquals(Problem.Kind.SETUP,
                new de.bsnsoft.esj.syntax.SyntaxNotSupportedException("m").problem().kind());
        assertEquals(Problem.Kind.SETUP,
                new de.bsnsoft.esj.bindings.BindingEditionException("m").problem().kind());
        assertEquals(Problem.Kind.INTERNAL,
                new de.bsnsoft.esj.render.RenderEngineException("m").problem().kind());
        assertEquals(Problem.Kind.DATA,
                new de.bsnsoft.esj.render.RenderContentException("m", null).problem().kind());
        assertEquals(Problem.Kind.DATA, new de.bsnsoft.esj.pdf.PdfFormatException("m")
                .problem().kind());
        assertEquals(Problem.Kind.DATA, new de.bsnsoft.esj.xr.XrFormatException("m")
                .problem().kind());
        assertEquals(Problem.Kind.SETUP, de.bsnsoft.esj.xr.XrFormatException.setup("m", null)
                .problem().kind());
        assertEquals(Problem.Kind.DATA,
                new de.bsnsoft.esj.bindings.BindingFormatException("m").problem().kind());
        assertEquals(Problem.Kind.LIMIT, new de.bsnsoft.esj.EsjLimitException("m")
                .problem().kind());
    }

    @Test
    void theMessageOfAProblemIsTheMessageOfItsException() {
        for (EsjException exception : List.of(
                new de.bsnsoft.esj.pdf.EmbedRefusedException("refused"),
                new de.bsnsoft.esj.xr.XrSyntaxException("other syntax", "urn:x", "Order"),
                new de.bsnsoft.esj.bindings.BindingSyntaxException("other syntax", "urn:x",
                        "Order"))) {
            assertEquals(exception.getMessage(), exception.problem().message());
        }
        assertEquals(Map.of("namespace", "urn:x", "localName", "Order"),
                new de.bsnsoft.esj.xr.XrSyntaxException("m", "urn:x", "Order").problem()
                        .arguments());
    }

    /** Every class in the sources of the repository that is an exception of this project. */
    private static List<Class<?>> exceptions() throws IOException, ClassNotFoundException {
        List<Class<?>> found = new ArrayList<>();
        List<Path> sources;
        try (Stream<Path> modules = Files.list(REPOSITORY)) {
            sources = modules.map(module -> module.resolve("src/main/java"))
                    .filter(Files::isDirectory)
                    .flatMap(ExceptionKindsTest::javaFiles)
                    .filter(path -> path.getFileName().toString().endsWith("Exception.java"))
                    .toList();
        }
        for (Path source : sources) {
            String text = Files.readString(source, StandardCharsets.UTF_8);
            Matcher pack = PACKAGE.matcher(text);
            Matcher type = TYPE.matcher(text);
            if (!pack.find() || !type.find()) {
                continue;
            }
            Class<?> loaded = Class.forName(pack.group(1) + "." + type.group(1));
            if (EsjException.class.isAssignableFrom(loaded)
                    || HasProblem.class.isAssignableFrom(loaded)) {
                found.add(loaded);
            }
        }
        return found;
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

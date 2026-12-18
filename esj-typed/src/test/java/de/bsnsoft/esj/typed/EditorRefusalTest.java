package de.bsnsoft.esj.typed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.EsjFormatException;
import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * Every write of the generated editors names the path it was refused at.
 *
 * <p>The walk reaches every editor of both editions from the entry point — every single
 * group, one new instance of every repeatable group — and calls every setter twice: first
 * with a value the factory refuses (a year of three digits, a number of 101 digits, a time
 * with a fraction of a second, an empty scheme, an empty media type), then with a value it
 * takes. The refused write must name the path the accepted one then wrote to, carry a
 * code, and keep the refusal of the factory as its cause; nothing may have been written
 * by it.
 */
class EditorRefusalTest {

    private static final LocalDate BAD_DATE = LocalDate.of(226, 1, 1);

    private static final BigDecimal BAD_DECIMAL = new BigDecimal("1E+100");

    private static final OffsetTime BAD_TIME = OffsetTime.of(10, 0, 0, 5, ZoneOffset.UTC);

    @Test
    void theIncidentNamesTheStartOfTheInvoicingPeriod() {
        InvoiceEditor invoice = En16931.newInvoice();
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> invoice.delivery(d -> d.invoicingPeriod(p -> p.startDate(BAD_DATE))));
        Problem problem = refused.problem();
        assertEquals(Problem.Kind.DATA, problem.kind());
        assertEquals(Optional.of("ESJ-L2-DATE"), problem.code());
        assertEquals(Optional.of(SemanticPath.of("/BG-13/BG-14/BT-73")), problem.path());
        assertEquals(Optional.of("BT-73"), problem.term());
        assertEquals(Map.of("value", "226", "min", "1000", "max", "9999"), problem.arguments());
        EsjFormatException cause = assertInstanceOf(EsjFormatException.class, refused.getCause());
        assertEquals(Optional.empty(), cause.problem().path());
        assertEquals(problem.message(), refused.getMessage());
        assertTrue(refused.getMessage().endsWith("(at /BG-13/BG-14/BT-73)"),
                refused.getMessage());
        assertTrue(invoice.document().values().isEmpty());
    }

    @Test
    void everyWriterOfTheEdition2017NamesItsPath() throws Exception {
        Walk walk = new Walk();
        walk.editor(En16931.newInvoice(), 0);
        walk.check(20);
    }

    /**
     * The view of the 2026 edition is loaded by name, because a build without that edition
     * compiles this test without it (model/en16931/2026.paths); Edition2026SeparationTest
     * holds the view to the registry.
     */
    @Test
    void everyWriterOfTheEdition2026NamesItsPath() throws Exception {
        Class<?> view;
        try {
            view = Class.forName("de.bsnsoft.esj.typed.v2026.En16931");
        } catch (ClassNotFoundException notCarried) {
            Assumptions.abort("this build carries no 2026 edition");
            return;
        }
        Walk walk = new Walk();
        walk.editor(view.getMethod("newInvoice").invoke(null), 0);
        walk.check(20);
        assertTrue(walk.refused.getOrDefault("OffsetTime", 0) > 0, () -> walk.refused.toString());
    }

    /** Walks the editors, writes through every setter and collects what went wrong. */
    private static final class Walk {

        private final Map<String, Integer> refused = new TreeMap<>();

        private final List<String> wrong = new ArrayList<>();

        private final Set<String> visited = new HashSet<>();

        /** Makes every accepted value differ from the one written before it. */
        private int count;

        void editor(Object editor, int depth) throws Exception {
            assertTrue(depth < 12, "the editors nest deeper than the model");
            Class<?> type = editorInterface(editor.getClass());
            for (Method method : type.getMethods()) {
                if (Modifier.isStatic(method.getModifiers())) {
                    continue;
                }
                Class<?>[] parameters = method.getParameterTypes();
                Class<?> result = method.getReturnType();
                if (parameters.length == 0 && isEditor(result)) {
                    editor(method.invoke(editor), depth + 1);
                } else if (parameters.length == 0 && result == EditorList.class) {
                    editor(((EditorList<?>) method.invoke(editor)).add(), depth + 1);
                } else if (parameters.length == 0 && result == IdentifierList.class) {
                    list(editor, method, "Identifier");
                } else if (parameters.length == 0 && result == SchemedIdentifierList.class) {
                    list(editor, method, "SchemedIdentifier");
                } else if (isEditor(result) && parameters.length > 0
                        && parameters[0] != java.util.function.Consumer.class) {
                    setter(editor, method);
                }
            }
        }

        private void setter(Object editor, Method method) throws Exception {
            Object[] bad = values(method.getParameterTypes(), false, 0);
            if (bad == null) {
                return;
            }
            Object[] good = values(method.getParameterTypes(), true, ++count);
            String name = method.getDeclaringClass().getSimpleName() + "." + method.getName()
                    + List.of(method.getParameterTypes()).stream().map(Class::getSimpleName)
                            .toList();
            if (!visited.add(name + "@" + pathOf(editor))) {
                return;
            }
            compare(name, editor, () -> method.invoke(editor, bad),
                    () -> method.invoke(editor, good), key(method.getParameterTypes()));
        }

        private void list(Object editor, Method method, String shape) throws Exception {
            Object list = method.invoke(editor);
            String name = method.getDeclaringClass().getSimpleName() + "." + method.getName();
            if (shape.equals("Identifier")) {
                Method add = IdentifierList.class.getMethod("add", Identifier.class);
                compare(name, editor, () -> add.invoke(list, new Identifier("x",
                                Optional.of(""), Optional.empty())),
                        () -> add.invoke(list, Identifier.of("x", "0088")), "Identifier");
            } else {
                Method add = SchemedIdentifierList.class.getMethod("add", String.class,
                        String.class);
                compare(name, editor, () -> add.invoke(list, "x", ""),
                        () -> add.invoke(list, "x", "0088"), "String,String");
            }
        }

        private void compare(String name, Object editor, Call bad, Call good, String shape)
                throws Exception {
            SemanticDocument.Builder builder = builderOf(editor);
            Map<SemanticPath, ?> before = builder.build().values();
            Throwable thrown = null;
            try {
                bad.call();
            } catch (InvocationTargetException e) {
                thrown = e.getCause();
            }
            if (!before.equals(builder.build().values())) {
                wrong.add(name + ": the refused write wrote something");
                return;
            }
            good.call();
            Set<SemanticPath> written = new HashSet<>();
            builder.build().values().forEach((path, value) -> {
                if (!value.equals(before.get(path))) {
                    written.add(path);
                }
            });
            if (thrown == null) {
                wrong.add(name + ": nothing was refused");
                return;
            }
            if (!(thrown instanceof EsjFormatException refusal)) {
                wrong.add(name + ": " + thrown);
                return;
            }
            Problem problem = refusal.problem();
            if (written.size() != 1) {
                wrong.add(name + ": the accepted write wrote " + written);
                return;
            }
            SemanticPath path = written.iterator().next();
            if (!problem.path().equals(Optional.of(path))) {
                wrong.add(name + ": " + problem.path() + " is not " + path);
            }
            if (problem.code().isEmpty()) {
                wrong.add(name + ": no code");
            }
            if (!(refusal.getCause() instanceof EsjFormatException cause)
                    || cause.problem().path().isPresent()) {
                wrong.add(name + ": the refusal of the factory is not the cause");
            }
            refused.merge(shape, 1, Integer::sum);
        }

        void check(int minimum) {
            assertEquals(List.of(), wrong);
            int total = refused.values().stream().mapToInt(Integer::intValue).sum();
            assertTrue(total >= minimum, () -> "only " + refused);
            for (String shape : List.of("LocalDate", "BigDecimal", "Identifier",
                    "String,String", "byte[],String,String", "BinaryObject")) {
                assertNotNull(refused.get(shape), () -> shape + " was never written: " + refused);
            }
        }

        private static Object[] values(Class<?>[] types, boolean good, int n) {
            String shape = key(types);
            String text = "x" + n;
            return switch (shape) {
                case "LocalDate" -> new Object[] {good
                        ? LocalDate.of(2026, 1, 1).plusDays(n) : BAD_DATE};
                case "BigDecimal" -> new Object[] {good ? BigDecimal.valueOf(n) : BAD_DECIMAL};
                case "OffsetTime" -> new Object[] {good
                        ? OffsetTime.of(10, n % 60, 0, 0, ZoneOffset.UTC) : BAD_TIME};
                case "Identifier" -> new Object[] {good
                        ? Identifier.of(text, "0088")
                        : new Identifier(text, Optional.of(""), Optional.empty())};
                case "String,String" -> new Object[] {text, good ? "0088" : ""};
                case "byte[],String,String" -> new Object[] {new byte[] {(byte) n},
                    good ? "application/pdf" : "", "a.pdf"};
                case "BinaryObject" -> new Object[] {new BinaryObject(new byte[] {(byte) n},
                        good ? "application/pdf" : "", "a.pdf")};
                default -> null;
            };
        }

        private static String key(Class<?>[] types) {
            return String.join(",", List.of(types).stream().map(Class::getSimpleName).toList());
        }

        private static boolean isEditor(Class<?> type) {
            return type.isInterface() && type.getSimpleName().endsWith("Editor");
        }

        private static Class<?> editorInterface(Class<?> type) {
            for (Class<?> candidate : type.getInterfaces()) {
                if (isEditor(candidate)) {
                    return candidate;
                }
            }
            throw new AssertionError(type + " implements no editor interface");
        }

        private static SemanticDocument.Builder builderOf(Object editor) throws Exception {
            return (SemanticDocument.Builder) editorInterface(editor.getClass())
                    .getMethod("builder").invoke(editor);
        }

        private static Object pathOf(Object editor) throws Exception {
            return editorInterface(editor.getClass()).getMethod("path").invoke(editor);
        }
    }

    @FunctionalInterface
    private interface Call {
        void call() throws Exception;
    }

    @Test
    void anIdentifierListAppendNamesTheIndexItWasRefusedAt() {
        InvoiceEditor invoice = En16931.newInvoice();
        invoice.seller().identifiers().add("A", "0088");
        EsjFormatException refused = assertThrows(EsjFormatException.class,
                () -> invoice.seller().identifiers().add(new Identifier("B", Optional.of(""),
                        Optional.empty())));
        assertEquals(Optional.of("ESJ-L1-EMPTY-STRING"), refused.problem().code());
        assertEquals("values[\"/BG-4/BT-29/1\"].scheme",
                refused.problem().arguments().get("subject"));
        assertEquals(SemanticPath.of("/BG-4/BT-29/1"), refused.path());
        assertSame(EsjFormatException.class, refused.getCause().getClass());
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("member", "scheme");
        expected.put("subject", "values[\"/BG-4/BT-29/1\"].scheme");
        assertEquals(expected, refused.problem().arguments());
    }
}

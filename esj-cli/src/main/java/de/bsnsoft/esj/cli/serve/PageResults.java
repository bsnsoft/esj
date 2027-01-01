package de.bsnsoft.esj.cli.serve;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The esj checks of a validation report, in the form a result carries them: whether the
 * values of the invoice stand on the pages of the PDF, and on which.
 *
 * <p>The boxes stay in the report of the command line; a result names the pages. At most
 * {@link #VALUES} values are carried, and where the invoice states more, the ones that are
 * not on the pages come before the ones that are: a list that was cut never lost a mismatch
 * to a match.
 */
final class PageResults {

    /** The most values a result lists. */
    static final int VALUES = 20;

    /** The most pages of one value, and the most other account numbers, a result names. */
    private static final int PLACES = 20;

    private static final String MISSING = "missing";

    private String status = "";
    private String reason;
    private long pages;
    private long pagesRead;
    private long total;
    private boolean cut;
    private final List<Value> missing = new ArrayList<>();
    private final List<Value> others = new ArrayList<>();

    /** What the report says about each value that is not on the pages, in its words. */
    private final List<String> warnings = new ArrayList<>();
    private long warned;

    private record Value(long at, Jv.Obj json) {
    }

    private PageResults() {
    }

    /**
     * Reads the member {@code checks} of a validation report.
     *
     * @param cursor the cursor, on the object of the member
     * @return the checks
     * @throws IOException where the report cannot be read or is not JSON
     */
    static PageResults read(JsonCursor cursor) throws IOException {
        PageResults checks = new PageResults();
        while (cursor.next() != JsonCursor.Token.END_OBJECT) {
            String name = cursor.name();
            JsonCursor.Token token = cursor.next();
            switch (name) {
                case "status" -> checks.status = checks.text(cursor, token);
                case "reason" -> checks.reason = checks.text(cursor, token);
                case "pages" -> checks.pages = number(cursor, token);
                case "pagesRead" -> checks.pagesRead = number(cursor, token);
                case "values", "findings" -> {
                    if (token != JsonCursor.Token.BEGIN_ARRAY) {
                        cursor.skip();
                        continue;
                    }
                    while (cursor.next() != JsonCursor.Token.END_ARRAY) {
                        if (cursor.current() != JsonCursor.Token.BEGIN_OBJECT) {
                            cursor.skip();
                        } else if ("values".equals(name)) {
                            checks.value(cursor);
                        } else {
                            checks.finding(cursor);
                        }
                    }
                }
                default -> cursor.skip();
            }
        }
        return checks;
    }

    private void value(JsonCursor cursor) throws IOException {
        String kind = "";
        String path = "";
        String value = "";
        String state = "";
        String why = null;
        Set<Long> on = new LinkedHashSet<>();
        List<Jv> ibans = new ArrayList<>();
        List<Jv> named = new ArrayList<>();
        while (cursor.next() != JsonCursor.Token.END_OBJECT) {
            String name = cursor.name();
            JsonCursor.Token token = cursor.next();
            switch (name) {
                case "kind" -> kind = text(cursor, token);
                case "path" -> path = text(cursor, token);
                case "value" -> value = text(cursor, token);
                case "status" -> state = text(cursor, token);
                case "reason" -> why = text(cursor, token);
                case "occurrences" -> places(cursor, token, on);
                case "onPage" -> named(cursor, token, named);
                case "otherIbans" -> {
                    if (token != JsonCursor.Token.BEGIN_ARRAY) {
                        cursor.skip();
                        continue;
                    }
                    while (cursor.next() != JsonCursor.Token.END_ARRAY) {
                        if (ibans.size() < PLACES) {
                            ibans.add(Jv.of(orEmpty(text(cursor, cursor.current()))));
                        } else {
                            cut = true;
                            cursor.skip();
                        }
                    }
                }
                default -> cursor.skip();
            }
        }
        List<Value> list = MISSING.equals(state) ? missing : others;
        long at = total++;
        if (list.size() == VALUES) {
            cut = true;
            return;
        }
        Jv.Builder json = Jv.object().put("kind", orEmpty(kind)).put("path", orEmpty(path))
                .put("value", orEmpty(value)).put("status", orEmpty(state));
        if (why != null) {
            json.put("reason", why);
        }
        if (!on.isEmpty()) {
            json.put("pages", Jv.array(on.stream().map(Jv::of).toList()));
        }
        if (!ibans.isEmpty()) {
            json.put("otherIbans", Jv.array(ibans));
        }
        if (!named.isEmpty()) {
            json.put("onPage", Jv.array(named));
        }
        list.add(new Value(at, json.build()));
    }

    /**
     * Reads what the pages name in the place of one value: the value of each reading, and
     * past everything else of them.
     */
    private void named(JsonCursor cursor, JsonCursor.Token opened, List<Jv> named)
            throws IOException {
        if (opened != JsonCursor.Token.BEGIN_ARRAY) {
            cursor.skip();
            return;
        }
        while (cursor.next() != JsonCursor.Token.END_ARRAY) {
            if (cursor.current() != JsonCursor.Token.BEGIN_OBJECT) {
                cursor.skip();
                continue;
            }
            while (cursor.next() != JsonCursor.Token.END_OBJECT) {
                String name = cursor.name();
                JsonCursor.Token token = cursor.next();
                if (!"value".equals(name)) {
                    cursor.skip();
                } else if (named.size() < PLACES) {
                    named.add(Jv.of(orEmpty(text(cursor, token))));
                } else {
                    cut = true;
                    cursor.skip();
                }
            }
        }
    }

    /** Reads the pages of the places of one value, and past everything else of them. */
    private void places(JsonCursor cursor, JsonCursor.Token opened, Set<Long> on)
            throws IOException {
        if (opened != JsonCursor.Token.BEGIN_ARRAY) {
            cursor.skip();
            return;
        }
        while (cursor.next() != JsonCursor.Token.END_ARRAY) {
            if (cursor.current() != JsonCursor.Token.BEGIN_OBJECT) {
                cursor.skip();
                continue;
            }
            while (cursor.next() != JsonCursor.Token.END_OBJECT) {
                String name = cursor.name();
                JsonCursor.Token token = cursor.next();
                if (!"page".equals(name)) {
                    cursor.skip();
                } else {
                    long page = number(cursor, token);
                    if (on.size() < PLACES) {
                        on.add(page);
                    }
                }
            }
        }
    }

    private String text(JsonCursor cursor, JsonCursor.Token token) throws IOException {
        if (token != JsonCursor.Token.STRING) {
            cursor.skip();
            return null;
        }
        JsonCursor.Text text = cursor.text(Results.FIELD);
        cut |= !text.complete();
        return text.cut();
    }

    private static long number(JsonCursor cursor, JsonCursor.Token token) throws IOException {
        if (token != JsonCursor.Token.NUMBER) {
            cursor.skip();
            return 0;
        }
        try {
            return Long.parseLong(cursor.number());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Tells whether something was left out. */
    boolean cut() {
        return cut || total > VALUES;
    }

    /** Returns the checks as the result carries them. */
    Jv.Obj json() {
        List<Value> shown = new ArrayList<>(missing);
        for (Value value : others) {
            if (shown.size() < VALUES) {
                shown.add(value);
            }
        }
        shown.sort((a, b) -> Long.compare(a.at(), b.at()));
        Jv.Builder checks = Jv.object().put("status", orEmpty(status));
        if (reason != null) {
            checks.put("reason", reason);
        }
        checks.put("pages", pages).put("pagesRead", pagesRead)
                .put("values", Jv.array(shown.stream().map(Value::json).toList()));
        if (total > shown.size()) {
            checks.put("valuesTotal", total);
        }
        return checks.build();
    }

    /**
     * Returns the sentences the text of a result says about the pages: the values that are
     * not on them, in the words of the report, or that they were not compared; nothing where
     * everything matched.
     */
    String text() {
        StringBuilder text = new StringBuilder();
        if (warned > 0) {
            text.append("\nThe PDF and the data of the invoice differ:");
            warnings.forEach(warning -> text.append("\n- ").append(warning));
            if (warned > warnings.size()) {
                text.append("\n(").append(warned - warnings.size())
                        .append(" more in the structured result)");
            }
        } else if ("not-compared".equals(status)) {
            text.append("\nThe values of the invoice were not compared with the pages of the"
                    + " PDF, or not all of them (").append(reason == null ? "?" : reason)
                    .append(").");
        }
        return text.toString();
    }

    private void finding(JsonCursor cursor) throws IOException {
        String code = "";
        String severity = "";
        String message = "";
        while (cursor.next() != JsonCursor.Token.END_OBJECT) {
            String name = cursor.name();
            JsonCursor.Token token = cursor.next();
            switch (name) {
                case "code" -> code = orEmpty(text(cursor, token));
                case "severity" -> severity = orEmpty(text(cursor, token));
                case "message" -> {
                    if (token == JsonCursor.Token.STRING) {
                        message = cursor.text(Results.MESSAGE).cut();
                    } else {
                        cursor.skip();
                    }
                }
                default -> cursor.skip();
            }
        }
        if ("warning".equals(severity)) {
            warned++;
            if (warnings.size() < Results.FINDINGS_IN_TEXT) {
                warnings.add(code + " (warning): " + message);
            }
        }
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}

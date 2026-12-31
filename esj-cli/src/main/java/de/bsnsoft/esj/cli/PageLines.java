package de.bsnsoft.esj.cli;

import com.fasterxml.jackson.core.JsonGenerator;
import de.bsnsoft.esj.pdf.PageBox;
import de.bsnsoft.esj.pdf.PageCheck;
import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.pdf.PageFinding;
import de.bsnsoft.esj.pdf.PageOccurrence;
import de.bsnsoft.esj.validate.Severity;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Writes what the comparison of an invoice with its pages came to, as lines and as JSON.
 *
 * <p>{@code esj validate}, {@code esj view --text --report} and {@code esj embed} print the
 * same lines, and their JSON carries the same object under {@code checks}.
 *
 * <p>What the pages show is content of a stranger's file. The lines print no text of a page,
 * only the values of the invoice and account numbers, which are letters and digits; the JSON
 * carries the text as printed, escaped as every string of it is.
 */
final class PageLines {

    /** The heading of the block. */
    private static final String HEADING = "esj checks";

    /** How wide the label of a row is, as in the container block above it. */
    private static final int ROW_WIDTH = 29;

    private PageLines() {
        throw new AssertionError("no instances");
    }

    /**
     * Writes everything this class can write of a report, to nowhere, so that a report that
     * cannot be written is found out before a run writes it between its own lines.
     *
     * @param report what the comparison came to
     */
    static void rehearse(PageCheckReport report) {
        Console nowhere = new Console(InputStream.nullInputStream(),
                OutputStream.nullOutputStream(), OutputStream.nullOutputStream(),
                new GlobalOptions());
        block(nowhere, report);
        warn(nowhere, "", report);
        verdict(report);
        Json.write(nowhere, generator -> {
            generator.writeStartObject();
            json(generator, "checks", Optional.of(report));
            generator.writeEndObject();
        });
    }

    /**
     * Writes the block: one row per value with the pages it is on, under a value that is on
     * none or was not compared the finding that says so, and under an account the others the
     * pages name.
     *
     * @param console the streams of the process
     * @param report  what the comparison came to
     */
    static void block(Console console, PageCheckReport report) {
        console.line();
        console.line(HEADING);
        if (report.values(PageCheck.Status.NOT_COMPARED).size() == report.values().size()
                && report.reason().isPresent()) {
            console.line("  not compared: " + reason(report));
            return;
        }
        for (PageCheck check : report.values()) {
            console.line(label(check.kind().label()) + check.shownValue() + ": " + result(check));
            if (check.status() == PageCheck.Status.FOUND && !check.otherIbans().isEmpty()) {
                console.line("    also on the page: "
                        + String.join(", ", check.shownOtherIbans()));
            }
            for (PageFinding finding : report.findings()) {
                if (finding.path().equals(Optional.of(check.path()))) {
                    console.line(finding(finding));
                }
            }
        }
        for (PageFinding finding : report.findings()) {
            if (finding.path().isEmpty()) {
                console.line(finding(finding));
            }
        }
    }

    /** Returns one finding as an indented line, in the form of every finding of a report. */
    private static String finding(PageFinding finding) {
        return "    " + finding.code() + " [" + finding.severity().token() + "] "
                + finding.message();
    }

    /** Returns what became of one value: the pages it is on, or that it is on none. */
    private static String result(PageCheck check) {
        return switch (check.status()) {
            case FOUND -> pages(check);
            case MISSING -> "not on the page";
            case NOT_COMPARED -> "not compared";
        };
    }

    /**
     * Returns the pages a value is on, each once. The places are counted beyond the ones a
     * report carries, so a list that was cut says so.
     */
    private static String pages(PageCheck check) {
        Set<Integer> pages = pageNumbers(check);
        String list = pages.stream().map(String::valueOf).collect(Collectors.joining(", "));
        return (pages.size() == 1 ? "page " : "pages ") + list
                + (check.count() > check.occurrences().size() ? ", …" : "");
    }

    /**
     * Returns the numbers of the pages a value is on, ascending as the check reports them.
     *
     * @param check the value
     * @return the numbers, each once
     */
    static Set<Integer> pageNumbers(PageCheck check) {
        Set<Integer> pages = new LinkedHashSet<>();
        for (PageOccurrence occurrence : check.occurrences()) {
            pages.add(occurrence.page());
        }
        return pages;
    }

    private static String reason(PageCheckReport report) {
        return report.detail().orElseGet(() ->
                report.reason().map(PageCheck.Reason::description).orElse(""));
    }

    private static String label(String text) {
        StringBuilder padded = new StringBuilder("  ").append(text);
        while (padded.length() < ROW_WIDTH) {
            padded.append(' ');
        }
        return padded.toString();
    }

    /**
     * Writes what a person has to know to the error stream: a warning per value that is not
     * on the pages, and an information line where values were not compared.
     *
     * @param console the streams of the process
     * @param name    the name of the file
     * @param report  what the comparison came to
     */
    static void warn(Console console, String name, PageCheckReport report) {
        for (PageFinding finding : report.findings()) {
            String line = name + ": " + finding.code() + ": " + finding.message();
            if (finding.severity() == Severity.WARNING) {
                console.warning(line);
            } else {
                console.information(line);
            }
        }
    }

    /**
     * Returns what the last lines of a run say about the pages: the kinds of value that are
     * not on them, and why an account was not compared, which nobody takes for a match.
     *
     * @param report what the comparison came to
     * @return the text, empty where every account and every value that was compared is on a
     *         page
     */
    static Optional<String> verdict(PageCheckReport report) {
        List<PageCheck> missing = report.values(PageCheck.Status.MISSING);
        Optional<String> account = report.values(PageCheck.Status.NOT_COMPARED).stream()
                .filter(check -> check.kind() == PageCheck.Kind.IBAN)
                .flatMap(check -> check.reason().stream()).findFirst()
                .map(why -> PageCheck.Kind.IBAN.label() + ": " + (report.reason()
                        .equals(Optional.of(why)) ? reason(report) : why.description()));
        if (missing.isEmpty()) {
            return account.map(why -> "NOT COMPARED (" + why + ")");
        }
        return Optional.of("MISMATCH (not on the page: " + missing.stream()
                .map(check -> check.kind().label()).distinct()
                .collect(Collectors.joining(", "))
                + account.map(why -> "; not compared: " + why).orElse("") + ")");
    }

    /**
     * Writes the comparison as a member of an object that is being written.
     *
     * @param generator where it goes
     * @param field     the name of the member
     * @param found     what the comparison came to; {@code null} is written for none
     * @throws IOException if the generator cannot write
     */
    static void json(JsonGenerator generator, String field, Optional<PageCheckReport> found)
            throws IOException {
        if (found.isEmpty()) {
            generator.writeNullField(field);
            return;
        }
        PageCheckReport report = found.orElseThrow();
        generator.writeObjectFieldStart(field);
        generator.writeStringField("status", report.status().id());
        generator.writeStringField("reason",
                report.reason().map(PageCheck.Reason::id).orElse(null));
        generator.writeStringField("detail", report.detail().orElse(null));
        generator.writeNumberField("pages", report.pages());
        generator.writeNumberField("pagesRead", report.pagesRead());
        generator.writeArrayFieldStart("values");
        for (PageCheck check : report.values()) {
            value(generator, check);
        }
        generator.writeEndArray();
        generator.writeArrayFieldStart("findings");
        for (PageFinding finding : report.findings()) {
            generator.writeStartObject();
            generator.writeStringField("code", finding.code());
            generator.writeStringField("severity", finding.severity().token());
            generator.writeStringField("path",
                    finding.path().map(Object::toString).orElse(null));
            generator.writeStringField("message", finding.message());
            generator.writeEndObject();
        }
        generator.writeEndArray();
        generator.writeEndObject();
    }

    private static void value(JsonGenerator generator, PageCheck check) throws IOException {
        generator.writeStartObject();
        generator.writeStringField("kind", check.kind().id());
        generator.writeStringField("path", check.path().toString());
        generator.writeStringField("value", check.value());
        generator.writeStringField("status", check.status().id());
        generator.writeStringField("reason",
                check.reason().map(PageCheck.Reason::id).orElse(null));
        generator.writeNumberField("count", check.count());
        generator.writeArrayFieldStart("occurrences");
        for (PageOccurrence occurrence : check.occurrences()) {
            generator.writeStartObject();
            generator.writeNumberField("page", occurrence.page());
            generator.writeStringField("text", occurrence.text());
            generator.writeArrayFieldStart("boxes");
            for (PageBox box : occurrence.boxes()) {
                generator.writeStartObject();
                coordinate(generator, "left", box.left());
                coordinate(generator, "bottom", box.bottom());
                coordinate(generator, "right", box.right());
                coordinate(generator, "top", box.top());
                generator.writeEndObject();
            }
            generator.writeEndArray();
            generator.writeEndObject();
        }
        generator.writeEndArray();
        generator.writeArrayFieldStart("otherIbans");
        for (String iban : check.otherIbans()) {
            generator.writeString(iban);
        }
        generator.writeEndArray();
        generator.writeEndObject();
    }

    /** Writes a coordinate in points, to a hundredth of one: finer is no information. */
    private static void coordinate(JsonGenerator generator, String field, double value)
            throws IOException {
        generator.writeNumberField(field,
                BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP));
    }
}

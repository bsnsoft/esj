package de.bsnsoft.esj.cli;

import com.fasterxml.jackson.core.JsonGenerator;
import de.bsnsoft.esj.pdf.PageBox;
import de.bsnsoft.esj.pdf.PageCheck;
import de.bsnsoft.esj.pdf.PageCheckReport;
import de.bsnsoft.esj.pdf.PageFinding;
import de.bsnsoft.esj.pdf.PageOccurrence;
import de.bsnsoft.esj.pdf.PageReading;
import de.bsnsoft.esj.validate.Severity;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Writes what the comparison of an invoice with its pages came to, as lines and as JSON.
 *
 * <p>{@code esj validate}, {@code esj view --text --report} and {@code esj embed} print the
 * same lines, and their JSON carries the same object under {@code checks}.
 *
 * <p>What the pages show is content of a stranger's file. The lines print no text of a page,
 * only the values of the invoice, account numbers, and what a page names in the place of a
 * value: a date in the form of the invoice, or an invoice number of letters, digits and the
 * signs between them; the JSON carries the text as printed, escaped as every string of it
 * is.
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
        if (isBlind(report)) {
            console.line("  not compared: " + reason(report));
            return;
        }
        for (PageCheck check : report.values()) {
            console.line(label(check.kind().label()) + check.shownValue() + ": "
                    + result(check, report));
            if (check.status() == PageCheck.Status.FOUND && !check.otherIbans().isEmpty()) {
                console.line("    also on the page: "
                        + String.join(", ", check.shownOtherIbans()));
            }
            if (!check.onPage().isEmpty()) {
                console.line("    on the page: " + String.join(", ", check.shownOnPage()));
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

    /** Tells whether not one value was compared. */
    private static boolean isBlind(PageCheckReport report) {
        return report.values(PageCheck.Status.NOT_COMPARED).size() == report.values().size()
                && report.reason().isPresent();
    }

    /** Returns one finding as an indented line, in the form of every finding of a report. */
    private static String finding(PageFinding finding) {
        return "    " + finding.code() + " [" + finding.severity().token() + "] "
                + finding.message();
    }

    /**
     * Returns what became of one value: the pages it is on, or that it is on none. A due date
     * the pages name as a payment period says so, with the days counted from the invoice
     * date of the XML: nothing of the text of the page is printed. So does a time of supply
     * the pages name by its month or by a range of dates.
     */
    private static String result(PageCheck check, PageCheckReport report) {
        return switch (check.status()) {
            case FOUND -> pages(check) + check.reason().map(how -> switch (how) {
                case PAYMENT_PERIOD -> days(check, report);
                case MONTH -> ", as its month";
                case IN_A_RANGE -> ", in a range of dates";
                default -> "";
            }).orElse("");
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

    /** Returns how many days from the invoice date the page names for a due date. */
    private static String days(PageCheck due, PageCheckReport report) {
        try {
            LocalDate until = LocalDate.parse(due.value());
            return report.values().stream()
                    .filter(value -> value.kind() == PageCheck.Kind.INVOICE_DATE)
                    .findFirst()
                    .map(issued -> ", as " + ChronoUnit.DAYS.between(
                            LocalDate.parse(issued.value()), until)
                            + " days from the invoice date")
                    .orElse("");
        } catch (DateTimeException e) {
            return "";
        }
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
     * not on them, and why an account or an amount to pay was not compared, which nobody
     * takes for a match.
     *
     * @param report what the comparison came to
     * @return the text, empty for a match and for nothing else
     */
    static Optional<String> verdict(PageCheckReport report) {
        List<PageCheck> missing = report.values(PageCheck.Status.MISSING);
        String open = isBlind(report) ? "" : open(report);
        if (missing.isEmpty()) {
            return report.status() == PageCheckReport.Status.MATCH ? Optional.empty()
                    : Optional.of("NOT COMPARED (" + (open.isEmpty() ? reason(report) : open)
                            + ")");
        }
        return Optional.of("MISMATCH (not on the page: " + missing.stream()
                .map(check -> check.kind().label()).distinct()
                .collect(Collectors.joining(", "))
                + (open.isEmpty() ? "" : "; not compared: " + open) + ")");
    }

    /**
     * Returns what a payment depends on and was not compared, with the reason behind it, and
     * values with the same reason together.
     */
    private static String open(PageCheckReport report) {
        Map<PageCheck.Reason, Set<String>> names = new LinkedHashMap<>();
        for (PageCheck check : report.values(PageCheck.Status.NOT_COMPARED)) {
            if (check.kind().isPayment()) {
                names.computeIfAbsent(check.reason().orElseThrow(),
                        none -> new LinkedHashSet<>()).add(check.kind().label());
            }
        }
        return names.entrySet().stream()
                .map(entry -> String.join(", ", entry.getValue()) + ": " + (report.reason()
                        .equals(Optional.of(entry.getKey())) ? reason(report)
                                : entry.getKey().description()))
                .collect(Collectors.joining("; "));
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
            boxes(generator, occurrence.boxes());
            generator.writeEndObject();
        }
        generator.writeEndArray();
        generator.writeArrayFieldStart("otherIbans");
        for (String iban : check.otherIbans()) {
            generator.writeString(iban);
        }
        generator.writeEndArray();
        generator.writeArrayFieldStart("onPage");
        for (PageReading reading : check.onPage()) {
            generator.writeStartObject();
            generator.writeStringField("value", reading.value());
            generator.writeStringField("text", reading.text());
            generator.writeNumberField("page", reading.page());
            boxes(generator, reading.boxes());
            generator.writeEndObject();
        }
        generator.writeEndArray();
        days(generator, "days", check.days());
        days(generator, "pageDays", check.pageDays());
        generator.writeEndObject();
    }

    private static void days(JsonGenerator generator, String field, OptionalInt days)
            throws IOException {
        if (days.isPresent()) {
            generator.writeNumberField(field, days.getAsInt());
        } else {
            generator.writeNullField(field);
        }
    }

    private static void boxes(JsonGenerator generator, List<PageBox> boxes)
            throws IOException {
        generator.writeArrayFieldStart("boxes");
        for (PageBox box : boxes) {
            generator.writeStartObject();
            coordinate(generator, "left", box.left());
            coordinate(generator, "bottom", box.bottom());
            coordinate(generator, "right", box.right());
            coordinate(generator, "top", box.top());
            generator.writeEndObject();
        }
        generator.writeEndArray();
    }

    /** Writes a coordinate in points, to a hundredth of one: finer is no information. */
    private static void coordinate(JsonGenerator generator, String field, double value)
            throws IOException {
        generator.writeNumberField(field,
                BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP));
    }
}

package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.internal.HeapRoom;
import de.bsnsoft.esj.validate.Severity;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Compares the pages of a hybrid invoice with the invoice it carries.
 *
 * <p>A hybrid invoice is one invoice twice: an XML document a program books, and pages a
 * person approves. Nothing in the file keeps the two alike. This class asks whether the
 * account number, the invoice number, the dates, the totals and the VAT of the XML stand in
 * the text of the pages, and where.
 *
 * <p><strong>It takes no value from the page unless the page says what it is.</strong> The
 * values come out of the invoice, and the page is asked whether it shows them. There is no
 * optical character recognition here, no analysis of the layout and no guess at what a number
 * on a page means. What is reported from a page, it names itself, and only where a value of
 * the invoice is not on it:
 *
 * <ul>
 *   <li>another account number, because it is what somebody who pays by the page would pay
 *       to;</li>
 *   <li>the invoice number with more joined to it than a short word of letters, such as
 *       {@code 4711008/2}, which may be another invoice, and a number behind a word for the
 *       invoice number;</li>
 *   <li>a date behind a word for the invoice date, the delivery date, the due date or the
 *       invoicing period in the same line, such as {@code Leistungsdatum ist der 15.05.2026},
 *       or below such a word as the head of its column, and the last day of a period behind
 *       {@code bis} or a dash; a date that may mean two days is none;</li>
 *   <li>the days a page grants beside a cash discount the due date of the XML ends, and the
 *       day they end on, because somebody who books by the XML books the invoice as overdue
 *       too early.</li>
 * </ul>
 *
 * <p>A short word of letters joined to an invoice number of four digits or more leaves it the
 * same number, {@code 4711008/T} and {@code RE-4711008}, as it does for a person; an invoice
 * number of the XML with such a word is found without it where a word for the invoice number
 * stands right before it. A day of an invoicing period that is not made of whole months is
 * found by the month it lies in, as a delivery date is: {@code 03/2026 – 03/2027} for 1 March
 * 2026 to 20 March 2027. {@link PageCheck#onPage()} has what the pages name; where they
 * leave any doubt, it is empty.
 *
 * <p>The check finds mistakes: a page made from other data than the XML, an old account in a
 * letterhead, a total that was corrected in one of the two. It is no protection against
 * somebody who wants to deceive, because a page can hide text in more ways than this class
 * looks for.
 *
 * <p><strong>It never fails and never decides.</strong> The file is opened once more for the
 * check, with a budget of its own, so nothing the check does reaches the container the
 * invoice was read from. A page that cannot be read, a bound that is reached and an error of
 * the library all end in a report whose values are not compared, and so does a file whose
 * objects take more memory than the process has left. {@link PageCheckOptions} has the
 * bounds.
 */
@Preview
public final class PageChecks {

    /**
     * The values whose absence from the pages is information rather than a warning: a date
     * or a VAT rate changes neither whom nor how much is paid. The answer of esj-check weighs
     * them as remarks, and a test there keeps its table and this set alike.
     */
    private static final Set<PageCheck.Kind> REMARKS = Set.of(PageCheck.Kind.INVOICE_DATE,
            PageCheck.Kind.DELIVERY_DATE, PageCheck.Kind.PERIOD_START, PageCheck.Kind.PERIOD_END,
            PageCheck.Kind.DUE_DATE, PageCheck.Kind.VAT_RATE);

    private PageChecks() {
        throw new AssertionError("no instances");
    }

    /**
     * Compares the pages of a PDF with an invoice, within the default bounds.
     *
     * @param pdf     the bytes of the file
     * @param invoice the invoice the file carries
     * @return what came of it
     * @throws NullPointerException if an argument is {@code null}
     */
    public static PageCheckReport run(byte[] pdf, SemanticDocument invoice) {
        return run(pdf, invoice, PageCheckOptions.defaults());
    }

    /**
     * Compares the pages of a PDF with an invoice.
     *
     * @param pdf     the bytes of the file
     * @param invoice the invoice the file carries
     * @param options what the check may spend
     * @return what came of it
     * @throws NullPointerException if an argument is {@code null}
     */
    public static PageCheckReport run(byte[] pdf, SemanticDocument invoice,
                                      PageCheckOptions options) {
        return run(pdf, invoice, options, new HeapRoom("reading the pages"));
    }

    /** Compares the pages with an invoice, as far as there is room on the heap for it. */
    static PageCheckReport run(byte[] pdf, SemanticDocument invoice, PageCheckOptions options,
                               HeapRoom heap) {
        Objects.requireNonNull(pdf, "pdf");
        Objects.requireNonNull(invoice, "invoice");
        Objects.requireNonNull(options, "options");
        Run run = new Run(options, heap);
        run.compare(pdf, invoice);
        return run.report();
    }

    /** One check while it runs. */
    private static final class Run {

        /** How many pages a sentence names one by one. */
        private static final int MOST_NAMED = 5;

        private final PageCheckOptions options;
        private final PageBudget budget;
        private final HeapRoom heap;
        private PageValue.All values = new PageValue.All(List.of(), "", Set.of(), true, Set.of());
        private PageMatcher matcher;
        private PageCheck.Reason reason;
        private String detail;
        /** The pages the reason is about, where it is about some of them. */
        private final List<Integer> concerned = new ArrayList<>();
        private boolean text;
        private boolean drawn;
        private int pages;
        private int pagesRead;

        Run(PageCheckOptions options, HeapRoom heap) {
            this.options = options;
            this.heap = heap;
            this.budget = new PageBudget(options, heap);
        }

        /**
         * Notes why a value that is not found may be there all the same. The first reason
         * stays: it is what stopped the reading, and the others follow from it.
         */
        private void blind(PageCheck.Reason why, String what) {
            if (reason == null) {
                reason = why;
                detail = what;
            }
        }

        /** Notes the same of one page; pages with the same reason are named together. */
        private void blind(PageCheck.Reason why, int page) {
            if (reason == null) {
                reason = why;
            }
            if (reason == why && detail == null) {
                concerned.add(page);
            }
        }

        /**
         * Does the whole of the work, and ends in a report whatever happens. What a damaged
         * or a hostile file makes the library do is no statement about the invoice, and
         * nobody waits for it to be one.
         */
        void compare(byte[] pdf, SemanticDocument invoice) {
            try {
                values = PageValue.of(invoice);
                matcher = new PageMatcher(values, options.maxOccurrences(), budget);
                if (values.values().stream().anyMatch(PageValue::isComparable)) {
                    read(pdf);
                } else {
                    blind(PageCheck.Reason.NO_VALUES, null);
                }
            } catch (PageBudget.Reached | EsjLimitException e) {
                blind(PageCheck.Reason.BOUND, e.getMessage());
            } catch (IOException | RuntimeException | StackOverflowError e) {
                blind(PageCheck.Reason.FAILED, null);
            }
        }

        private void read(byte[] pdf) throws IOException {
            PdfLimits limits = options.limits();
            if (pdf.length > limits.maxPdfBytes()) {
                blind(PageCheck.Reason.BOUND, "the file is longer than "
                        + limits.maxPdfBytes() + " bytes");
                return;
            }
            DecodeBudget decode = new DecodeBudget(limits.maxDecodedBytes(),
                    limits.maxObjectStreamObjects(), heap);
            try (PDDocument document = BoundedPdfParser.load(new RandomAccessReadBuffer(pdf),
                    decode)) {
                read(document, decode);
            }
        }

        private void read(PDDocument document, DecodeBudget decode) {
            COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
            PageTree tree = PageTree.of(catalog, options.maxPages(),
                    options.limits().maxObjectStreamObjects(), budget);
            pages = tree.count();
            COSDictionary form = catalog.getCOSDictionary(COSName.ACRO_FORM);
            PageReader reader = new PageReader(new PageStreams(decode, budget),
                    PageLayers.of(catalog),
                    form != null && form.getBoolean(COSName.NEED_APPEARANCES, false), budget);
            PageGlyphs glyphs = new PageGlyphs(budget);
            // From both ends towards the middle: the number stands on the first page and
            // the totals on one of the last, whatever bound is reached between them.
            List<PageTree.Page> order = tree.pages();
            for (int front = 0, back = order.size() - 1; front <= back; front++, back--) {
                read(order.get(front), reader, glyphs);
                if (back > front) {
                    read(order.get(back), reader, glyphs);
                }
            }
            if (!tree.complete()) {
                blind(PageCheck.Reason.BOUND, "read " + pagesRead + " of " + pages
                        + " pages, from the front and from the back");
            }
            if (!text) {
                blind(PageCheck.Reason.NO_TEXT, "the pages carry no text");
            }
        }

        private void read(PageTree.Page page, PageReader reader, PageGlyphs glyphs) {
            int number = page.number();
            heap.require(0);
            try {
                PageReader.Outcome outcome = reader.read(page, glyphs);
                boolean complete = matcher.compare(glyphs, number) && outcome.complete();
                pagesRead++;
                text |= outcome.hasText();
                drawn |= outcome.drawn();
                if (!complete) {
                    blind(PageCheck.Reason.BOUND, number);
                } else if (!outcome.hasText() && outcome.drawn()) {
                    blind(PageCheck.Reason.NO_TEXT, number);
                } else if (outcome.picture()) {
                    blind(PageCheck.Reason.IN_A_PICTURE, number);
                } else if (outcome.fields()) {
                    blind(PageCheck.Reason.FORM_FIELDS, number);
                }
            } catch (PageBudget.Reached | EsjLimitException e) {
                blind(PageCheck.Reason.BOUND, e.getMessage());
                compareAll(glyphs, number);
                throw e;
            } catch (RuntimeException | StackOverflowError e) {
                blind(PageCheck.Reason.FAILED, number);
            }
        }

        /**
         * Compares what was read of a page before a bound was reached. It counts, as far as a
         * moment is enough for it.
         */
        private void compareAll(PageGlyphs glyphs, int number) {
            budget.lastMoment();
            try {
                matcher.compare(glyphs, number);
            } catch (PageBudget.Reached | EsjLimitException e) {
                // The moment is over, or there is no room for it either.
                return;
            }
        }

        /** Returns the reason in the words of this one file, {@code null} for none. */
        private String detail() {
            if (detail != null || concerned.isEmpty()) {
                return detail;
            }
            List<Integer> numbers = concerned.stream().sorted().toList();
            boolean one = numbers.size() == 1;
            StringBuilder what = new StringBuilder(one ? "page " : "pages ");
            for (int i = 0; i < Math.min(MOST_NAMED, numbers.size()); i++) {
                what.append(i == 0 ? "" : i + 1 == numbers.size() ? " and " : ", ")
                        .append(numbers.get(i));
            }
            if (numbers.size() > MOST_NAMED) {
                what.append(" and ").append(numbers.size() - MOST_NAMED).append(" more");
            }
            return what.append(switch (reason) {
                case NO_TEXT -> one ? " shows something and carries no text"
                        : " show something and carry no text";
                case IN_A_PICTURE -> one ? " is a picture, and what it shows is not read"
                        : " are pictures, and what they show is not read";
                case FORM_FIELDS -> (one ? " has" : " have")
                        + " form fields or notes that a viewer draws, not the file";
                case FAILED -> " could not be read";
                default -> (one ? " was" : " were") + " not read in full";
            }).toString();
        }

        // ---- the report ------------------------------------------------------------------

        PageCheckReport report() {
            if (!values.complete()) {
                blind(PageCheck.Reason.BOUND, "the invoice states more than "
                        + values.values().size() + " values to look for");
            }
            String detail = detail();
            List<PageCheck> checks = new ArrayList<>(values.values().size());
            PageCheck.Reason met = null;
            boolean found = false;
            boolean missing = false;
            PageCheck.Reason payment = null;
            for (PageValue value : values.values()) {
                PageCheck.Reason why = reason != null ? reason
                        : value.isComparable() && matcher.mayHide(value)
                                ? PageCheck.Reason.UNREADABLE_TEXT : null;
                PageCheck check = value.result(why, drawn);
                checks.add(check);
                found |= check.status() == PageCheck.Status.FOUND;
                missing |= check.status() == PageCheck.Status.MISSING;
                if (payment == null && check.kind().isPayment()
                        && check.status() == PageCheck.Status.NOT_COMPARED) {
                    payment = check.reason().orElseThrow();
                }
                // A due date that is not compared is information only: a page may state the
                // terms of payment in words no check reads, and that is no difference. So is
                // a time of supply on pages that name no other date: they say nothing of it.
                boolean weighs = !(check.kind() == PageCheck.Kind.DUE_DATE
                        && check.status() == PageCheck.Status.NOT_COMPARED
                        || check.reason().orElse(null) == PageCheck.Reason.NO_OTHER_DATE);
                if (met == null && why != null && weighs
                        && check.reason().orElse(null) == why) {
                    met = why;
                }
            }
            if (met == null && !found && !missing) {
                met = reason != null ? reason : checks.stream()
                        .flatMap(check -> check.reason().stream()).findFirst()
                        .orElse(PageCheck.Reason.NO_VALUES);
            }
            if (met == null && !missing) {
                // Nobody can say of an account or an amount to pay that was not compared that
                // the page names it, nor of a value past the bound that nobody looked for.
                met = payment != null ? payment
                        : values.complete() ? null : PageCheck.Reason.BOUND;
            }
            PageCheckReport.Status status = missing ? PageCheckReport.Status.MISMATCH
                    : met != null ? PageCheckReport.Status.NOT_COMPARED
                            : PageCheckReport.Status.MATCH;
            Optional<PageCheck.Reason> why = Optional.ofNullable(met);
            Optional<String> what = met == reason ? Optional.ofNullable(detail)
                    : Optional.empty();
            List<PageFinding> findings = found || missing
                    ? findings(checks, Optional.ofNullable(detail))
                    : List.of(new PageFinding(PageFinding.NOT_COMPARED, Severity.INFO,
                            Optional.empty(), "the values were not compared with the pages: "
                                    + what.orElse(met.description())));
            return new PageCheckReport(status, why, what, pages, pagesRead, checks, findings);
        }

        /** Returns a finding for every value that is missing, and then for the open ones. */
        private List<PageFinding> findings(List<PageCheck> checks, Optional<String> unread) {
            List<PageFinding> findings = new ArrayList<>();
            for (int i = 0; i < checks.size(); i++) {
                PageCheck check = checks.get(i);
                PageValue value = values.values().get(i);
                if (check.status() == PageCheck.Status.MISSING
                        && check.reason().orElse(null) == PageCheck.Reason.CASH_DISCOUNT) {
                    findings.add(discount(check, value));
                } else if (check.status() == PageCheck.Status.MISSING) {
                    findings.add(missing(check, value.siblings(), unread));
                }
            }
            for (PageCheck check : checks) {
                // A due date on the invoice date is the invoice date, which is compared as
                // such: there is nothing to tell anybody about it.
                if (check.status() == PageCheck.Status.NOT_COMPARED
                        && check.reason().orElse(null) != PageCheck.Reason.INVOICE_DAY) {
                    PageCheck.Reason why = check.reason().orElseThrow();
                    findings.add(new PageFinding(PageFinding.NOT_COMPARED, Severity.INFO,
                            Optional.of(check.path()), "the " + named(check)
                                    + " was not compared with the pages: "
                                    + (why == reason ? unread : Optional.<String>empty())
                                            .orElse(why.description())
                                    + (check.otherIbans().isEmpty() ? "" : "; the pages name "
                                            + blocks(check.otherIbans()))
                                    + onPage(check.shownOnPage())));
                }
            }
            return findings;
        }

        /** Returns a value with its name, as a sentence goes on behind it. */
        private static String named(PageCheck check) {
            return check.kind().label() + (check.kind() == PageCheck.Kind.IBAN
                    ? " of the invoice, " + check.shownValue() + "," : " " + check.shownValue());
        }

        /**
         * Returns the finding for a value that is not on the pages.
         *
         * @param siblings the other accounts of the invoice the pages name
         * @param unread   what of the pages was not read, for the one value that is missing
         *                 although something was not: an account number beside another one
         */
        private static PageFinding missing(PageCheck check, List<String> siblings,
                                           Optional<String> unread) {
            StringBuilder message = new StringBuilder("the ").append(named(check))
                    .append(" is not in the text of the pages");
            if (!check.otherIbans().isEmpty()) {
                message.append("; the pages name ").append(check.otherIbans().size() == 1
                        ? "another account, " : "other accounts, ")
                        .append(blocks(check.otherIbans()));
                unread.ifPresent(what -> message.append("; ").append(what));
            } else {
                check.reason().ifPresent(why -> message.append(": ").append(why.description()));
            }
            if (!siblings.isEmpty()) {
                message.append("; ").append(check.otherIbans().isEmpty() ? "the pages name "
                        : "of the invoice they name ").append(blocks(siblings))
                        .append(check.otherIbans().isEmpty() ? " of the invoice" : "");
            }
            message.append(onPage(check.shownOnPage()));
            String code = check.kind() != PageCheck.Kind.IBAN ? PageFinding.VALUE_MISSING
                    : check.otherIbans().isEmpty() ? PageFinding.IBAN_MISSING
                            : PageFinding.IBAN_OTHER;
            return new PageFinding(code, REMARKS.contains(check.kind()) ? Severity.INFO
                    : Severity.WARNING, Optional.of(check.path()), message.toString());
        }

        /**
         * Returns the finding for a due date that ends a cash discount, where the same
         * statement of the pages grants a longer period without it. A bookkeeper who pays by
         * the XML pays early and loses nothing; one who books it as overdue after the
         * discount is wrong, and a reminder sent on it is.
         */
        private static PageFinding discount(PageCheck check, PageValue value) {
            return new PageFinding(PageFinding.DUE_DATE_DISCOUNT, Severity.INFO,
                    Optional.of(check.path()), "the due date " + check.shownValue()
                            + " is the last day of the cash discount: the XML is due after "
                            + days(value.days()) + ", the pages grant " + days(value.granted())
                            + " without discount" + check.shownOnPage().stream().findFirst()
                                    .map(until -> ", until " + until).orElse(""));
        }

        /** Returns what the pages name in place of a value, as the end of a sentence. */
        private static String onPage(List<String> onPage) {
            return onPage.isEmpty() ? "" : "; the pages name " + String.join(", ", onPage);
        }

        private static String days(int days) {
            return days + (days == 1 ? " day" : " days");
        }

        private static String blocks(List<String> ibans) {
            return ibans.stream().map(Ibans::blocks).collect(Collectors.joining(", "));
        }
    }
}

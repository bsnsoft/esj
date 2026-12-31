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
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Compares the pages of a hybrid invoice with the invoice it carries.
 *
 * <p>A hybrid invoice is one invoice twice: an XML document a program books, and pages a
 * person approves. Nothing in the file keeps the two alike. This class asks whether the
 * account number, the invoice number, the date, the totals and the VAT of the XML stand in
 * the text of the pages, and where.
 *
 * <p><strong>It takes no value from the page.</strong> The values come out of the invoice,
 * and the page is asked whether it shows them. There is no optical character recognition
 * here, no analysis of the layout and no guess at what a number on a page means. The one
 * thing that is reported from a page is another account number, because it is what somebody
 * who pays by the page would pay to.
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
        private PageValue.All values = new PageValue.All(List.of(), "", Set.of(), true);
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
            this.budget = new PageBudget(options);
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
            PageGlyphs glyphs = new PageGlyphs();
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
            } catch (PageBudget.Reached e) {
                // What was read of the page counts, as far as the budget lets it be compared.
                blind(PageCheck.Reason.BOUND, e.getMessage());
                matcher.compare(glyphs, number);
                throw e;
            } catch (EsjLimitException e) {
                throw e;
            } catch (RuntimeException | StackOverflowError e) {
                blind(PageCheck.Reason.FAILED, number);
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
            for (PageValue value : values.values()) {
                PageCheck.Reason why = reason != null ? reason
                        : value.isComparable() && matcher.mayHide(value)
                                ? PageCheck.Reason.UNREADABLE_TEXT : null;
                PageCheck check = value.result(why, drawn);
                checks.add(check);
                found |= check.status() == PageCheck.Status.FOUND;
                missing |= check.status() == PageCheck.Status.MISSING;
                if (met == null && why != null && check.reason().orElse(null) == why) {
                    met = why;
                }
            }
            if (met == null && !found && !missing) {
                met = reason != null ? reason : checks.stream()
                        .flatMap(check -> check.reason().stream()).findFirst()
                        .orElse(PageCheck.Reason.NO_VALUES);
            }
            PageCheckReport.Status status = missing ? PageCheckReport.Status.MISMATCH
                    : met != null ? PageCheckReport.Status.NOT_COMPARED
                            : PageCheckReport.Status.MATCH;
            Optional<PageCheck.Reason> why = Optional.ofNullable(met);
            Optional<String> what = met == reason ? Optional.ofNullable(detail)
                    : Optional.empty();
            return new PageCheckReport(status, why, what, pages, pagesRead, checks,
                    findings(checks, why, what, Optional.ofNullable(detail)));
        }

        private static List<PageFinding> findings(List<PageCheck> checks,
                                                  Optional<PageCheck.Reason> reason,
                                                  Optional<String> detail,
                                                  Optional<String> unread) {
            List<PageFinding> findings = new ArrayList<>();
            for (PageCheck check : checks) {
                if (check.status() == PageCheck.Status.MISSING) {
                    findings.add(missing(check, unread));
                }
            }
            reason.ifPresent(why -> findings.add(new PageFinding(PageFinding.NOT_COMPARED,
                    Severity.INFO, Optional.empty(),
                    (checks.stream().anyMatch(check -> check.status()
                            != PageCheck.Status.NOT_COMPARED)
                            ? "some values were not compared with the pages: "
                            : "the values were not compared with the pages: ")
                            + detail.orElse(why.description()))));
            return findings;
        }

        /**
         * Returns the finding for a value that is not on the pages.
         *
         * @param unread what of the pages was not read, for the one value that is missing
         *               although something was not: an account number beside another one
         */
        private static PageFinding missing(PageCheck check, Optional<String> unread) {
            boolean iban = check.kind() == PageCheck.Kind.IBAN;
            StringBuilder message = new StringBuilder("the ").append(check.kind().label())
                    .append(iban ? " of the invoice, " : " ").append(check.shownValue())
                    .append(iban ? "," : "").append(" is not in the text of the pages");
            if (!check.otherIbans().isEmpty()) {
                message.append("; the pages name ").append(check.otherIbans().size() == 1
                        ? "another account, " : "other accounts, ");
                for (int i = 0; i < check.otherIbans().size(); i++) {
                    message.append(i == 0 ? "" : ", ")
                            .append(Ibans.blocks(check.otherIbans().get(i)));
                }
                unread.ifPresent(what -> message.append("; ").append(what));
            } else if (check.reason().isPresent()) {
                message.append(": ").append(check.reason().get().description());
            }
            String code = !iban ? PageFinding.VALUE_MISSING
                    : check.otherIbans().isEmpty() ? PageFinding.IBAN_MISSING
                            : PageFinding.IBAN_OTHER;
            return new PageFinding(code, Severity.WARNING, Optional.of(check.path()),
                    message.toString());
        }
    }
}

package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.EsjLimitException;
import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.validate.Severity;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.apache.pdfbox.cos.COSDictionary;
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
 * thing that is reported from a page is another account number, where the one of the invoice
 * is not there.
 *
 * <p>The check finds mistakes: a page made from other data than the XML, an old account in a
 * letterhead, a total that was corrected in one of the two. It is no protection against
 * somebody who wants to deceive, because a page can hide text in more ways than this class
 * looks for.
 *
 * <p><strong>It never fails and never decides.</strong> The file is opened once more for the
 * check, with a budget of its own, so nothing the check does reaches the container the
 * invoice was read from. A page that cannot be read, a bound that is reached and an error of
 * the library all end in a report whose values are not compared. {@link PageCheckOptions}
 * has the bounds.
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
        Objects.requireNonNull(pdf, "pdf");
        Objects.requireNonNull(invoice, "invoice");
        Objects.requireNonNull(options, "options");
        PageValue.All values = PageValue.of(invoice);
        Run run = new Run(values, options);
        if (values.values().stream().anyMatch(PageChecks::isComparable)) {
            run.read(pdf);
        } else {
            run.blind(PageCheck.Reason.NO_VALUES, null);
        }
        return run.report();
    }

    private static boolean isComparable(PageValue value) {
        return value.kind() != PageCheck.Kind.IBAN || value.iban() != null;
    }

    /** One check while it runs. */
    private static final class Run {

        private final PageValue.All values;
        private final PageCheckOptions options;
        private final PageBudget budget;
        private final PageMatcher matcher;
        private PageCheck.Reason reason;
        private String detail;
        private boolean text;
        private int pages;
        private int pagesRead;

        Run(PageValue.All values, PageCheckOptions options) {
            this.values = values;
            this.options = options;
            this.budget = new PageBudget(options);
            this.matcher = new PageMatcher(values, options.maxOccurrences(), budget);
        }

        /**
         * Notes why a value that is not found may be there all the same. The first reason
         * stays: it is what stopped the reading, and the others follow from it.
         */
        void blind(PageCheck.Reason why, String what) {
            if (reason == null) {
                reason = why;
                detail = what;
            }
        }

        void read(byte[] pdf) {
            PdfLimits limits = options.limits();
            if (pdf.length > limits.maxPdfBytes()) {
                blind(PageCheck.Reason.BOUND, "the file is longer than "
                        + limits.maxPdfBytes() + " bytes");
                return;
            }
            DecodeBudget decode = new DecodeBudget(limits.maxDecodedBytes(),
                    limits.maxObjectStreamObjects());
            try (PDDocument document = BoundedPdfParser.load(new RandomAccessReadBuffer(pdf),
                    decode)) {
                read(document, decode);
            } catch (PageBudget.Reached | EsjLimitException e) {
                blind(PageCheck.Reason.BOUND, e.getMessage());
            } catch (IOException | RuntimeException | StackOverflowError e) {
                // Whatever a damaged or a hostile file makes the library do, it is no
                // statement about the invoice, and nobody waits for it to be one.
                blind(PageCheck.Reason.FAILED, null);
            }
        }

        private void read(PDDocument document, DecodeBudget decode) {
            COSDictionary catalog = document.getDocumentCatalog().getCOSObject();
            PageTree tree = PageTree.of(catalog, options.maxPages(),
                    options.limits().maxObjectStreamObjects(), budget);
            pages = tree.count();
            PageReader reader = new PageReader(new PageStreams(decode, budget),
                    PageLayers.of(catalog), budget);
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
            try {
                PageReader.Outcome outcome = reader.read(page, glyphs);
                matcher.compare(glyphs, page.number());
                pagesRead++;
                text |= outcome.hasText();
                if (!outcome.complete()) {
                    blind(PageCheck.Reason.BOUND, "page " + page.number()
                            + " was not read in full");
                } else if (!outcome.hasText() && outcome.drawn()) {
                    blind(PageCheck.Reason.NO_TEXT, "page " + page.number()
                            + " shows something and carries no text");
                }
            } catch (PageBudget.Reached e) {
                // What was read of the page counts, as far as the budget lets it be compared.
                blind(PageCheck.Reason.BOUND, e.getMessage());
                matcher.compare(glyphs, page.number());
                throw e;
            } catch (EsjLimitException e) {
                throw e;
            } catch (RuntimeException | StackOverflowError e) {
                blind(PageCheck.Reason.FAILED, "page " + page.number()
                        + " could not be read");
            }
        }

        // ---- the report ------------------------------------------------------------------

        PageCheckReport report() {
            if (!values.complete()) {
                blind(PageCheck.Reason.BOUND, "the invoice states more than "
                        + values.values().size() + " values to look for");
            }
            List<PageCheck> checks = new ArrayList<>(values.values().size());
            PageCheck.Reason met = null;
            boolean found = false;
            boolean missing = false;
            for (PageValue value : values.values()) {
                PageCheck.Reason why = reason != null ? reason
                        : isComparable(value) && matcher.mayHide(value)
                                ? PageCheck.Reason.UNREADABLE_TEXT : null;
                PageCheck check = value.result(why);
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
                    findings(checks, why, what));
        }

        private static List<PageFinding> findings(List<PageCheck> checks,
                                                  Optional<PageCheck.Reason> reason,
                                                  Optional<String> detail) {
            List<PageFinding> findings = new ArrayList<>();
            for (PageCheck check : checks) {
                if (check.status() == PageCheck.Status.MISSING) {
                    findings.add(missing(check));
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

        private static PageFinding missing(PageCheck check) {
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

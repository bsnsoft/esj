package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.Preview;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What a page check came to.
 *
 * <p>It is no verdict. The invoice is the XML and stays what it is, whatever the pages show;
 * the report says whether the person who reads the page and the program that reads the XML
 * are looking at the same figures.
 *
 * @param status    the answer for the whole file
 * @param reason    why the values were not compared, or not all of them; empty where the
 *                  pages were read in full and every account of the invoice was compared
 * @param detail    the reason in the words of this one file, such as the bound that was
 *                  reached; empty where there is no more to say than the reason
 * @param pages     how many pages the file has, as far as they were counted
 * @param pagesRead how many of them were read
 * @param values    the values that were looked for, in the order a report shows them
 * @param findings  what to tell a person, the most important first
 */
@Preview
public record PageCheckReport(Status status,
                              Optional<PageCheck.Reason> reason,
                              Optional<String> detail,
                              int pages,
                              int pagesRead,
                              List<PageCheck> values,
                              List<PageFinding> findings) {

    /** The number at which counting the places of one value stops. */
    public static final int MAX_COUNT = 1000;

    /**
     * Checks that no member is {@code null} and copies the lists.
     *
     * @param status    the answer for the whole file
     * @param reason    why the values were not compared, or not all of them
     * @param detail    the reason in the words of this one file
     * @param pages     how many pages the file has
     * @param pagesRead how many of them were read
     * @param values    the values that were looked for
     * @param findings  what to tell a person
     * @throws NullPointerException if a member is {@code null}
     */
    public PageCheckReport {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(detail, "detail");
        values = List.copyOf(Objects.requireNonNull(values, "values"));
        findings = List.copyOf(Objects.requireNonNull(findings, "findings"));
    }

    /**
     * Returns the values with one status.
     *
     * @param wanted the status
     * @return the values, in the order of the report
     */
    public List<PageCheck> values(PageCheck.Status wanted) {
        return values.stream().filter(value -> value.status() == wanted).toList();
    }

    /** The answer for a whole file. */
    public enum Status {

        /**
         * Every value that was compared is on a page, and what a payment depends on was
         * compared: each account, the total with VAT and the amount due.
         */
        MATCH("match"),
        /** At least one value of the invoice is not on any page. */
        MISMATCH("mismatch"),
        /**
         * The pages do not let it be said whether all values stand on them, or an account, the
         * total with VAT or the amount due was not compared, whatever the reason.
         */
        NOT_COMPARED("not-compared");

        private final String id;

        Status(String id) {
            this.id = id;
        }

        /**
         * Returns the token a report writes for this status.
         *
         * @return the token, such as {@code not-compared}
         */
        public String id() {
            return id;
        }
    }
}

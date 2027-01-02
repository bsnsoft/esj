package de.bsnsoft.esj.internal;

import de.bsnsoft.esj.EsjFormatException;
import de.bsnsoft.esj.imports.ImportNote;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The payment due date (BT-9) and the payment terms (BT-20) of a document that states more
 * than one payment term, for the two importers, which have to read the same value out of it
 * and say the same of it.
 *
 * <p>EN 16931 holds one payment due date and one text of payment terms. CII writes both into
 * an element that may repeat ({@code ram:SpecifiedTradePaymentTerms}), and the profile
 * EXTENDED of ZUGFeRD / Factur-X uses that: one term per cash discount, each with a due date
 * of its own, and one term without a discount, whose date is the date the invoice is due. A
 * UBL credit note writes its due date into the payment means (BG-16), which repeat as well.
 * The rule of both importers:
 *
 * <ol>
 *   <li>Where every date is the deadline of a cash discount, and a further term without a
 *       cash discount states a text but no date ("30 days net"), BT-9 is left out, and a
 *       note of the level {@link ImportNote.Level#WARNING} names the dates. This holds for
 *       one such date, and for several that are the same. A term with neither text nor date
 *       does not count.</li>
 *   <li>Otherwise, where every element that states a due date states the same date, that
 *       date is BT-9.</li>
 *   <li>Otherwise, where exactly one of them carries no cash discount, and none of them is a
 *       partial payment, its date is BT-9, and a note of the level
 *       {@link ImportNote.Level#INFORMATION} names the others.</li>
 *   <li>Otherwise BT-9 is left out, and a note of the level {@link ImportNote.Level#WARNING}
 *       names the dates.</li>
 * </ol>
 *
 * <p>A document with one payment term is read as before: its date is BT-9, whatever else the
 * term states. A date that is no date stays {@link ImportNote.Kind#MALFORMED}. A note names
 * at most ten dates and says how many more there are.
 *
 * <p>The texts of payment terms are joined into one value of BT-20, in the order of the
 * document and one per line, so that no text is lost and none is changed: the structured
 * cash discount of XRechnung ({@code #SKONTO#…}) is written as lines of its own and stays
 * intact.
 */
public final class PaymentTerms {

    /** The payment due date. */
    public static final String DUE_DATE = "BT-9";

    /** The payment terms. */
    public static final String TEXT = "BT-20";

    /**
     * The mandate reference (BT-89), which CII writes into each payment term. A document
     * with several terms may repeat it in each of them; the same identifier said twice is
     * one value and no loss, so an importer writes it once and says nothing of the others.
     * Different identifiers stay what they were: the first is kept, the others are
     * {@link ImportNote.Kind#DUPLICATE_PATH}.
     */
    public static final String MANDATE = "BT-89";

    /** The dates a note names at most; a document of many terms gets no longer note. */
    private static final int LISTED = 10;

    /** The eight-digit calendar date CII writes where the format qualifier is 102. */
    private static final Pattern DATE_102 = Pattern.compile("\\d{8}");

    private static final String CII_RAM =
            "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100";
    private static final String CII_RSM =
            "urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100";
    private static final String UBL_CAC =
            "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";

    private PaymentTerms() {
        throw new AssertionError("no instances");
    }

    /**
     * Where a syntax writes the elements that each state at most one due date, and what
     * inside them says that the date is one of a cash discount or of a partial payment.
     */
    public enum Layout {

        /** {@code ram:SpecifiedTradePaymentTerms} of the header settlement. */
        CII(List.of(new Step(CII_RSM, "CrossIndustryInvoice"),
                        new Step(CII_RSM, "SupplyChainTradeTransaction"),
                        new Step(CII_RAM, "ApplicableHeaderTradeSettlement"),
                        new Step(CII_RAM, "SpecifiedTradePaymentTerms")),
                CII_RAM, Set.of("ApplicableTradePaymentDiscountTerms"),
                Set.of("PartialPaymentAmount"), "payment terms", true),

        /** {@code cac:PaymentMeans} of a credit note, which carries its due date. */
        UBL_CREDIT_NOTE(List.of(
                        new Step(InvoiceSyntax.UBL_CREDIT_NOTE.namespace(), "CreditNote"),
                        new Step(UBL_CAC, "PaymentMeans")),
                UBL_CAC, Set.of(), Set.of(), "payment means", false),

        /** A UBL invoice binds its due date to one element of the document itself. */
        NONE(List.of(), "", Set.of(), Set.of(), "", false);

        private final List<Step> container;
        private final String markerNamespace;
        private final Set<String> discounts;
        private final Set<String> partials;
        private final String noun;
        private final boolean format102;

        Layout(List<Step> container, String markerNamespace, Set<String> discounts,
               Set<String> partials, String noun, boolean format102) {
            this.container = container;
            this.markerNamespace = markerNamespace;
            this.discounts = discounts;
            this.partials = partials;
            this.noun = noun;
            this.format102 = format102;
        }

        /**
         * Returns the layout of a syntax.
         *
         * @param syntax the syntax of the document
         * @return its layout
         */
        public static Layout of(InvoiceSyntax syntax) {
            return switch (syntax) {
                case CII -> CII;
                case UBL_CREDIT_NOTE -> UBL_CREDIT_NOTE;
                case UBL_INVOICE -> NONE;
            };
        }

        /**
         * Returns the chain of elements from the root down to the element that states one
         * due date, empty where the syntax states the due date once.
         *
         * @return the steps, the root element first
         */
        public List<Step> container() {
            return container;
        }

        /**
         * Tells whether a child of the container says that its date is that of a cash
         * discount.
         *
         * @param namespace the namespace of the child
         * @param localName its local name
         * @return whether it does
         */
        public boolean isDiscount(String namespace, String localName) {
            return markerNamespace.equals(namespace) && discounts.contains(localName);
        }

        /**
         * Tells whether a child of the container says that its date is that of a partial
         * payment.
         *
         * @param namespace the namespace of the child
         * @param localName its local name
         * @return whether it does
         */
        public boolean isPartial(String namespace, String localName) {
            return markerNamespace.equals(namespace) && partials.contains(localName);
        }

        /**
         * Tells whether the dates of this syntax are written in the eight digits of the
         * format qualifier 102.
         *
         * @return whether they are
         */
        public boolean isFormat102() {
            return format102;
        }
    }

    /**
     * One element on the way to the container.
     *
     * @param namespace the namespace of the element
     * @param localName its local name
     */
    public record Step(String namespace, String localName) {

        /**
         * Checks the members.
         *
         * @param namespace the namespace of the element
         * @param localName its local name
         * @throws NullPointerException if a member is {@code null}
         */
        public Step {
            Objects.requireNonNull(namespace, "namespace");
            Objects.requireNonNull(localName, "localName");
        }
    }

    /**
     * Reads a calendar date, in the eight-digit form CII writes where the format qualifier
     * is 102 and in the complete calendar date representation everywhere else.
     *
     * @param value     the content, with the whitespace around it removed
     * @param format102 whether it is written in the form of the qualifier 102
     * @return the date
     * @throws EsjFormatException if the content names no day of the calendar
     */
    public static LocalDate date(String value, boolean format102) {
        if (format102) {
            if (!DATE_102.matcher(value).matches()) {
                throw new EsjFormatException("a date whose format qualifier is 102 is written"
                        + " as eight digits");
            }
            try {
                return LocalDate.of(Integer.parseInt(value.substring(0, 4)),
                        Integer.parseInt(value.substring(4, 6)),
                        Integer.parseInt(value.substring(6, 8)));
            } catch (DateTimeException e) {
                throw new EsjFormatException("the eight digits name no day of the calendar", e);
            }
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new EsjFormatException("a date is written as YYYY-MM-DD", e);
        }
    }

    /**
     * Returns the note a reader records of a due date that is no date, in the words of the
     * streaming reader.
     *
     * @param raw       the content of the element
     * @param format102 whether it is written in the form of the qualifier 102
     * @return the note
     */
    public static ImportNote malformed(String raw, boolean format102) {
        String reason;
        try {
            date(raw.strip(), format102);
            reason = "it names a day of the calendar";
        } catch (EsjFormatException e) {
            reason = e.getMessage();
        }
        return new ImportNote(ImportNote.Kind.MALFORMED, "/" + DUE_DATE, "the content of "
                + DUE_DATE + " is no value of the registry datatype Date: " + reason);
    }

    /**
     * What the due dates and the texts of payment terms of one document are, collected in
     * the order of the document and settled once it has been read.
     */
    public static final class Reading {

        private final Layout layout;
        private final List<Container> containers = new ArrayList<>();
        private final List<Integer> loose = new ArrayList<>();
        private final List<String> dueDates = new ArrayList<>();
        private final List<String> texts = new ArrayList<>();
        private Container current;

        /**
         * Starts a reading.
         *
         * @param layout the layout of the syntax
         */
        public Reading(Layout layout) {
            this.layout = Objects.requireNonNull(layout, "layout");
        }

        /**
         * Returns the layout this reading was started with.
         *
         * @return the layout
         */
        public Layout layout() {
            return layout;
        }

        /** Enters one element that states at most one due date. */
        public void open() {
            current = new Container();
            containers.add(current);
        }

        /** Leaves the element {@link #open()} entered. */
        public void close() {
            current = null;
        }

        /**
         * Takes one child of the open element, which may say that its date is that of a
         * cash discount or of a partial payment.
         *
         * @param namespace the namespace of the child
         * @param localName its local name
         */
        public void child(String namespace, String localName) {
            if (current == null) {
                return;
            }
            if (layout.isDiscount(namespace, localName)) {
                current.discount = true;
            }
            if (layout.isPartial(namespace, localName)) {
                current.partial = true;
            }
        }

        /**
         * Takes the content of one element bound to the due date.
         *
         * @param raw the content
         */
        public void dueDate(String raw) {
            int ordinal = dueDates.size();
            dueDates.add(raw);
            if (current == null) {
                loose.add(ordinal);
            } else {
                current.dates.add(ordinal);
            }
        }

        /**
         * Takes the content of one element bound to the text of the payment terms.
         *
         * @param raw the content
         */
        public void text(String raw) {
            texts.add(raw);
            if (current != null && !raw.isBlank()) {
                current.text = true;
            }
        }

        /**
         * Returns how many texts of payment terms were taken.
         *
         * @return the number of calls of {@link #text(String)}
         */
        public int textCount() {
            return texts.size();
        }

        /**
         * Settles what was collected.
         *
         * @return what the reader writes and what it reports
         */
        public Settled settle() {
            List<ImportNote> notes = new ArrayList<>();
            List<Integer> dates = new ArrayList<>();
            List<Integer> malformed = new ArrayList<>();
            settleDates(notes, dates, malformed);
            String text = settleText(notes);
            return new Settled(dueDates, dates, malformed, text, texts.size() > 1, notes);
        }

        private void settleDates(List<ImportNote> notes, List<Integer> dates,
                                 List<Integer> malformed) {
            List<Container> dated = new ArrayList<>();
            for (Container container : containers) {
                if (!container.dates.isEmpty()) {
                    dated.add(container);
                }
            }
            if (isDiscountOnly(dated)) {
                List<Container> stated = classify(dated, notes, malformed);
                if (stated.isEmpty()) {
                    return;
                }
                List<String> all = new ArrayList<>();
                for (Container container : stated) {
                    all.add(describe(container));
                }
                notes.add(new ImportNote(ImportNote.Kind.SEVERAL_VALUES, "/" + DUE_DATE,
                        "every due date the " + layout.noun + " of the document state is the"
                                + " deadline of a cash discount (" + listed(all) + "), and a"
                                + " term without a cash discount states a text but no date,"
                                + " so no date was written for " + DUE_DATE));
                return;
            }
            if (dated.size() <= 1) {
                // One element states a due date, or the syntax binds it once: the reader
                // writes what it always wrote.
                for (Container container : dated) {
                    dates.addAll(container.dates);
                }
                dates.addAll(loose);
                return;
            }
            List<Container> stated = classify(dated, notes, malformed);
            if (stated.size() <= 1) {
                for (Container container : stated) {
                    if (container.date != null) {
                        dates.add(container.dates.get(0));
                    }
                }
                return;
            }
            LocalDate first = stated.get(0).date;
            boolean same = first != null;
            boolean partial = false;
            for (Container container : stated) {
                same &= first != null && first.equals(container.date);
                partial |= container.partial;
            }
            if (same) {
                dates.add(stated.get(0).dates.get(0));
                return;
            }
            Container chosen = null;
            int without = 0;
            for (Container container : stated) {
                if (!container.discount) {
                    without++;
                    chosen = container;
                }
            }
            if (!partial && without == 1 && chosen.date != null) {
                dates.add(chosen.dates.get(0));
                List<String> others = new ArrayList<>();
                for (Container container : stated) {
                    if (container != chosen) {
                        others.add(describe(container));
                    }
                }
                notes.add(new ImportNote(ImportNote.Kind.SEVERAL_VALUES,
                        ImportNote.Level.INFORMATION, "/" + DUE_DATE, stated.size()
                        + " " + layout.noun + " of the document state different due dates;"
                        + " " + DUE_DATE + " is " + chosen.date + ", the date of the only one"
                        + " without a cash discount, and the others state "
                        + listed(others)));
                return;
            }
            List<String> all = new ArrayList<>();
            for (Container container : stated) {
                all.add(describe(container));
            }
            String reason = partial
                    ? "some of them are dates of a partial payment"
                    : layout.discounts.isEmpty()
                            ? "the semantic model holds one due date"
                            : without == 0
                                    ? "each of them carries a cash discount"
                                    : without == 1
                                            ? "the date of the only one without a cash"
                                                    + " discount is no date"
                                            : "more than one of them carries no cash"
                                                    + " discount";
            notes.add(new ImportNote(ImportNote.Kind.SEVERAL_VALUES, "/" + DUE_DATE,
                    stated.size() + " " + layout.noun + " of the document state"
                            + " different due dates (" + listed(all) + "), and "
                            + reason + ", so no date was written for " + DUE_DATE));
        }

        /**
         * Tells whether a date is stated only by terms with a cash discount while another
         * term, without a cash discount, states a text but no date: the net term of
         * "30 days net" beside the deadline of a discount. A term with neither text nor date
         * says nothing about when the invoice is due and does not count.
         */
        private boolean isDiscountOnly(List<Container> dated) {
            if (dated.isEmpty()) {
                return false;
            }
            for (Container container : dated) {
                if (!container.discount) {
                    return false;
                }
            }
            for (Container container : containers) {
                if (container.dates.isEmpty() && !container.discount && container.text) {
                    return true;
                }
            }
            return false;
        }

        /** Joins at most ten descriptions, and says how many more there are. */
        private static String listed(List<String> items) {
            if (items.size() <= LISTED) {
                return String.join(", ", items);
            }
            return String.join(", ", items.subList(0, LISTED)) + " and "
                    + (items.size() - LISTED) + " more";
        }

        /**
         * Reads the first date of each element that states one, reports the further ones
         * and those outside any element, and returns the elements whose date is not empty.
         */
        private List<Container> classify(List<Container> dated, List<ImportNote> notes,
                                         List<Integer> malformed) {
            List<Container> stated = new ArrayList<>();
            for (Container container : dated) {
                for (int i = 1; i < container.dates.size(); i++) {
                    notes.add(new ImportNote(ImportNote.Kind.DUPLICATE_PATH, "/" + DUE_DATE,
                            "a second element carrying " + DUE_DATE + " resolved to a path"
                                    + " that is already taken, so it was skipped"));
                }
                String raw = dueDates.get(container.dates.get(0)).strip();
                if (raw.isEmpty()) {
                    notes.add(new ImportNote(ImportNote.Kind.EMPTY, "/" + DUE_DATE,
                            "the element of " + DUE_DATE + " carries no content, so no value"
                                    + " was written"));
                    continue;
                }
                try {
                    container.date = date(raw, layout.isFormat102());
                } catch (EsjFormatException e) {
                    malformed.add(container.dates.get(0));
                }
                stated.add(container);
            }
            for (int i = 0; i < loose.size(); i++) {
                notes.add(new ImportNote(ImportNote.Kind.DUPLICATE_PATH, "/" + DUE_DATE,
                        "a second element carrying " + DUE_DATE + " resolved to a path"
                                + " that is already taken, so it was skipped"));
            }
            return stated;
        }

        private static String describe(Container container) {
            String date = container.date == null ? "a date that is no date"
                    : container.date.toString();
            if (container.discount) {
                date += " with a cash discount";
            }
            if (container.partial) {
                date += " with a partial payment";
            }
            return date;
        }

        private String settleText(List<ImportNote> notes) {
            if (texts.size() <= 1) {
                return texts.isEmpty() ? null : texts.get(0);
            }
            StringBuilder joined = new StringBuilder();
            for (String raw : texts) {
                if (raw.isEmpty()) {
                    notes.add(new ImportNote(ImportNote.Kind.EMPTY, "/" + TEXT,
                            "the element of " + TEXT + " carries no content, so no value was"
                                    + " written"));
                    continue;
                }
                if (!joined.isEmpty() && joined.charAt(joined.length() - 1) != '\n') {
                    joined.append('\n');
                }
                joined.append(raw);
            }
            return joined.isEmpty() ? null : joined.toString();
        }
    }

    /**
     * What a reader writes of the due date and the payment terms, and what it reports.
     *
     * <p>The due dates are numbered in the order the reader handed them to
     * {@link Reading#dueDate(String)}, starting at 0, so that a reader that edits its
     * source can find the elements again.
     *
     * @param contents  the content of every due date, by number
     * @param kept      the numbers of the due dates the reader hands to its usual path for
     *                  BT-9, in order: none, one, or — where the document states its due
     *                  date in one element only — every element it states it in, as before
     * @param malformed the numbers of due dates that are no dates, which the reader reports
     *                  as it reports any such value ({@link #malformed(String, boolean)})
     * @param text      the text of BT-20, or {@code null} where the document states none
     * @param joined    whether the text was joined from several elements
     * @param notes     the further notes, in order
     */
    public record Settled(List<String> contents,
                          List<Integer> kept,
                          List<Integer> malformed,
                          String text,
                          boolean joined,
                          List<ImportNote> notes) {

        /**
         * Copies the lists.
         *
         * @param contents  the content of every due date
         * @param kept      the numbers of the due dates for BT-9
         * @param malformed the numbers of the due dates that are no dates
         * @param text      the text of BT-20
         * @param joined    whether the text was joined
         * @param notes     the further notes
         */
        public Settled {
            contents = List.copyOf(contents);
            kept = List.copyOf(kept);
            malformed = List.copyOf(malformed);
            notes = List.copyOf(notes);
        }

        /**
         * Returns the contents the reader hands to its usual path for BT-9.
         *
         * @return the contents, in order
         */
        public List<String> dueDates() {
            return kept.stream().map(contents::get).toList();
        }

        /**
         * Returns the contents of the due dates that are no dates.
         *
         * @return the contents, in order
         */
        public List<String> malformedDueDates() {
            return malformed.stream().map(contents::get).toList();
        }

        /**
         * Tells whether the reader writes every due date it was handed, as it did before
         * it knew of payment terms.
         *
         * @return whether nothing was settled away
         */
        public boolean keepsEveryDueDate() {
            return kept.size() == contents.size();
        }
    }

    /** One element that states at most one due date. */
    private static final class Container {
        private final List<Integer> dates = new ArrayList<>();
        private boolean discount;
        private boolean partial;
        private boolean text;
        private LocalDate date;
    }
}

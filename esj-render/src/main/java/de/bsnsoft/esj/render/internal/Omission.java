package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.PathSegment;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.render.NotPrinted;
import java.util.Optional;
import java.util.Set;

/**
 * The closed list of what the letter layout leaves out where it prints no further details.
 *
 * <p>It is the only place that list is written down in code; {@code docs/letter-layout.md}
 * prints it for a reader. A term that is neither on it nor in a place of its own is printed
 * under <i>Further details</i>, so nothing is lost by a term nobody thought of.
 *
 * <p>No particular an invoice must state under § 14 (4) or § 14a UStG goes missing by it: a
 * value on it that is one stands on the page in another place.
 */
enum Omission {

    /**
     * The code a name on the page stands for: BT-3, BT-8, BT-81, the units, the VAT
     * categories and the countries. The reader of a letter reads <i>Stück</i> and has no use
     * for a line that says <i>H87 = Stück</i>.
     *
     * <p>It names no terms. Which codes the page named is what the layout found out while it
     * drew, and a code whose name did not reach the page is not left out.
     */
    NAMED_CODE(null),

    /**
     * A value the page already shows: the currency BT-5 where an amount is written with it,
     * the VAT accounting currency BT-6 where the VAT total BT-111 is written with it, the
     * price base quantity BT-149 with its unit BT-150 where it is one of the unit the line is
     * invoiced in, which is what a unit price without a quantity says, and two figures of an
     * invoice with one VAT breakdown: its taxable amount BT-116 where that is the number of
     * the total without VAT BT-109, and the VAT total BT-110 where that is the number of its
     * tax amount BT-117.
     *
     * <p>The layout checks the condition; a value the page does not show in another place is
     * not left out.
     */
    REPEATED(null, "/BT-5", "/BT-6", "/BG-25/BG-29/BT-149", "/BG-25/BG-29/BT-150",
            "/BG-23/BT-116", "/BG-22/BT-110"),

    /**
     * A sum that is zero: of the allowances BT-107, of the charges BT-108, the paid amount
     * BT-113 and the rounding amount BT-114. Invoicing software writes all four into every
     * file, and a row of zero in the totals says that there is nothing to say. Any other
     * number is a row of the block, and so is a zero in any other total.
     */
    ZERO_SUM(NotPrinted.Reason.ZERO, "/BG-22/BT-107", "/BG-22/BT-108", "/BG-22/BT-113",
            "/BG-22/BT-114"),

    /**
     * What the programs read that send and check the invoice: the business process BT-23,
     * the specification the document follows BT-24, and the buyer's electronic address
     * BT-49. They say how the file travels and nothing about the sale.
     *
     * <p>A code is one of them where the document says in words, beside it, what it stands
     * for: the code of a VAT exemption reason BT-121 beside BT-120, of the reason of an
     * allowance or a charge BT-98, BT-105, BT-140 and BT-145 beside its text, and the subject
     * code of a note BT-21 beside the note. The layout checks that, and a code that stands
     * alone is printed.
     */
    TECHNICAL(NotPrinted.Reason.TECHNICAL, "/BG-2/BT-23", "/BG-2/BT-24", "/BG-7/BT-49",
            "/BG-23/BT-121", "/BG-20/BT-98", "/BG-21/BT-105", "/BG-25/BG-27/BT-140",
            "/BG-25/BG-28/BT-145", "/BG-1/BT-21"),

    /**
     * What the document says about the buyer's own organization beyond its name, its address
     * and its VAT identifier: the legal registration identifier BT-47 and the contact BG-9
     * with BT-56, BT-57 and BT-58. The letter is addressed to the party these are about.
     */
    BUYER_ORGANIZATION(NotPrinted.Reason.BUYER_ORGANIZATION, "/BG-7/BT-47",
            "/BG-7/BG-9/BT-56", "/BG-7/BG-9/BT-57", "/BG-7/BG-9/BT-58"),

    /**
     * The details of the seller a template leaves to its letterhead
     * ({@link LetterOptions.SellerDetails#NONE}): the trade name, the identifiers, the legal
     * information, the electronic address, the subdivision and the country of the address,
     * and the contact. In any other letter each of them has its place.
     *
     * <p>The name and the address are not here. They are particulars of the invoice, and the
     * letter prints them whatever the paper says. The country is left out where it is the
     * buyer's too.
     */
    LETTERHEAD(NotPrinted.Reason.LETTERHEAD, "/BG-4/BT-28", "/BG-4/BT-29", "/BG-4/BT-30",
            "/BG-4/BT-33", "/BG-4/BT-34", "/BG-4/BG-5/BT-39", "/BG-4/BG-5/BT-40",
            "/BG-4/BG-6/BT-41", "/BG-4/BG-6/BT-42", "/BG-4/BG-6/BT-43"),

    /**
     * The net unit price BT-146 of a line, with its base quantity BT-149 and the unit of that
     * BT-150, where a template gives its column to a figure that was displayed
     * ({@link Placement#replaces()}).
     *
     * <p>It names no terms: without such a template the three are on the page, and the layout
     * knows which lines have one.
     */
    REPLACED(NotPrinted.Reason.REPLACED);

    private final NotPrinted.Reason reason;
    private final Set<String> paths;

    Omission(NotPrinted.Reason reason, String... paths) {
        this.reason = reason;
        this.paths = Set.of(paths);
    }

    /**
     * Returns why a caller is told a value of this group is not printed, or empty where the
     * page says it in another way and there is nothing to tell.
     */
    Optional<NotPrinted.Reason> reason() {
        return Optional.ofNullable(reason);
    }

    /**
     * Returns the group a value is left out under. The list names places of the core model
     * rather than terms: a term of that name somewhere else is a value nobody expected, and
     * it is printed.
     *
     * @param path the semantic path of the value
     * @return the group, or empty for a value that is not on the list
     */
    static Optional<Omission> of(SemanticPath path) {
        StringBuilder place = new StringBuilder();
        for (PathSegment segment : path.segments()) {
            if (segment instanceof PathSegment.Term term) {
                place.append('/').append(term.id());
            }
        }
        for (Omission omission : values()) {
            if (omission.paths.contains(place.toString())) {
                return Optional.of(omission);
            }
        }
        return Optional.empty();
    }
}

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
 * <p>No particular an invoice must state under § 14 (4) or § 14a UStG is on it.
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
     * the VAT accounting currency BT-6 where the VAT total BT-111 is written with it, and
     * the price base quantity BT-149 with its unit BT-150 where it is one of the unit the
     * line is invoiced in, which is what a unit price without a quantity says.
     *
     * <p>The layout checks the condition; a value the page does not show in another place is
     * not left out.
     */
    REPEATED(null, "/BT-5", "/BT-6", "/BG-25/BG-29/BT-149", "/BG-25/BG-29/BT-150"),

    /**
     * What the programs read that send and check the invoice: the business process BT-23,
     * the specification the document follows BT-24, and the buyer's electronic address
     * BT-49. They say how the file travels and nothing about the sale.
     */
    TECHNICAL(NotPrinted.Reason.TECHNICAL, "/BG-2/BT-23", "/BG-2/BT-24", "/BG-7/BT-49"),

    /**
     * What the document says about the buyer's own organization beyond its name, its address
     * and its VAT identifier: the legal registration identifier BT-47 and the contact BG-9
     * with BT-56, BT-57 and BT-58. The letter is addressed to the party these are about.
     */
    BUYER_ORGANIZATION(NotPrinted.Reason.BUYER_ORGANIZATION, "/BG-7/BT-47",
            "/BG-7/BG-9/BT-56", "/BG-7/BG-9/BT-57", "/BG-7/BG-9/BT-58");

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

package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The domains an invoice gives for its seller: that of the electronic address (BT-34) where it
 * is an e-mail address, which the scheme {@code EM} says, and that of the contact's e-mail
 * address (BT-43).
 *
 * <p>They are what the invoice says and no proof of anything: a forger writes the address he
 * wants answers to.
 */
@Preview
public final class SellerDomains {

    private static final SemanticPath ELECTRONIC_ADDRESS = SemanticPath.of("/BG-4/BT-34");

    private static final SemanticPath CONTACT_ADDRESS = SemanticPath.of("/BG-4/BG-6/BT-43");

    private static final String EMAIL = "EM";

    private SellerDomains() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the domains of the seller's e-mail addresses, each once, in lower case ASCII. A
     * domain with other letters comes in its {@code xn--} form, and an address without a domain
     * gives none.
     *
     * @param invoice the invoice
     * @return the domains, that of BT-34 first
     */
    public static List<String> of(SemanticDocument invoice) {
        Set<String> domains = new LinkedHashSet<>();
        invoice.value(ELECTRONIC_ADDRESS)
                .filter(address -> EMAIL.equals(address.scheme()))
                .flatMap(SellerDomains::domain).ifPresent(domains::add);
        invoice.value(CONTACT_ADDRESS)
                .flatMap(SellerDomains::domain).ifPresent(domains::add);
        return List.copyOf(domains);
    }

    private static Optional<String> domain(SemanticValue address) {
        return DomainNames.ofAddress(address.content());
    }
}

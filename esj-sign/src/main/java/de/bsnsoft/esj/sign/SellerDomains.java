package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The domains an invoice gives for its seller: that of the electronic address (BT-34) where it
 * is an e-mail address, which the scheme {@code EM} or an at sign in it says, and that of the
 * contact's e-mail address (BT-43).
 *
 * <p>They are what the invoice says and no proof of anything: a forger writes the address he
 * wants answers to. An address that stands there and cannot be read is told apart from one that
 * is not there. A reader of the invoice sees it and takes it for the supplier's, while nobody
 * asked the supplier's domain.
 *
 * @param domains    the domains, each once, that of BT-34 first, in lower case ASCII; a domain
 *                   with other letters stands in its {@code xn--} form
 * @param unreadable the terms whose content is no bare e-mail address, for example
 *                   {@code BT-43}
 */
@Preview
public record SellerDomains(List<String> domains, List<String> unreadable) {

    private static final SemanticPath ELECTRONIC_ADDRESS = SemanticPath.of("/BG-4/BT-34");

    private static final SemanticPath CONTACT_ADDRESS = SemanticPath.of("/BG-4/BG-6/BT-43");

    private static final String EMAIL = "EM";

    private static final SellerDomains NONE = new SellerDomains(List.of(), List.of());

    /**
     * Copies the lists.
     *
     * @param domains    the domains
     * @param unreadable the terms whose content is no bare e-mail address
     * @throws IllegalArgumentException if a domain is not written as a domain is
     */
    public SellerDomains {
        domains = List.copyOf(domains);
        unreadable = List.copyOf(unreadable);
        for (String domain : domains) {
            if (!DomainNames.isDomain(domain)) {
                throw new IllegalArgumentException("a seller domain is written like example.de");
            }
        }
    }

    /**
     * Returns what an invoice gives that names no address of its seller, or that could not be
     * read.
     *
     * @return no domain and no address
     */
    public static SellerDomains none() {
        return NONE;
    }

    /**
     * Reads the seller's e-mail addresses of an invoice.
     *
     * @param invoice the invoice
     * @return their domains, and the addresses that gave none
     */
    public static SellerDomains of(SemanticDocument invoice) {
        Set<String> domains = new LinkedHashSet<>();
        List<String> unreadable = new ArrayList<>();
        invoice.value(ELECTRONIC_ADDRESS)
                .filter(address -> EMAIL.equals(address.scheme()) || holdsAt(address.content()))
                .ifPresent(address -> read(address, "BT-34", domains, unreadable));
        invoice.value(CONTACT_ADDRESS)
                .ifPresent(address -> read(address, "BT-43", domains, unreadable));
        return new SellerDomains(List.copyOf(domains), unreadable);
    }

    private static void read(SemanticValue address, String term, Set<String> domains,
                             List<String> unreadable) {
        if (DomainNames.trimmed(address.content()).isEmpty()) {
            return;
        }
        Optional<String> domain = DomainNames.ofAddress(address.content());
        domain.ifPresentOrElse(domains::add, () -> unreadable.add(term));
    }

    /** Tells whether a text holds an at sign, or one of the two characters that look like it. */
    private static boolean holdsAt(String text) {
        return text.chars().anyMatch(c -> c == '@' || c == '\uFF20' || c == '\uFE6B');
    }

    /** Returns these without the domains a signature of another domain or its parent covers. */
    SellerDomains notCoveredBy(String signer) {
        return new SellerDomains(domains.stream()
                .filter(seller -> !DomainNames.isWithin(seller, signer)).toList(), unreadable);
    }

    /** Tells whether the invoice names no address at all. */
    boolean isEmpty() {
        return domains.isEmpty() && unreadable.isEmpty();
    }
}

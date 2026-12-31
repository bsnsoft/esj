package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What {@link SignatureCheck} found out about one file.
 *
 * <p>The domain, the selector and the time are what the signature says of itself. They are
 * proven only where the status is {@link SignatureStatus#INTACT}, or where another domain than
 * the seller's signed the file ({@link SignatureReason#SIGNED_BY_ANOTHER}). And even then the
 * signature shows which domain signed the file and not that this domain is the supplier: a
 * forger can sign with a domain of his own. The reader compares the domain with the one he
 * knows, so a program that shows a result shows the domain.
 *
 * @param reason        why the check came to its status
 * @param arguments     what a sentence about the reason needs, in its order
 * @param domain        the domain the signature names, empty where there is no signature that
 *                      can be read
 * @param selector      the selector it names
 * @param time          when it says the file was signed
 * @param sellerDomains the domains of the seller's e-mail addresses in the invoice
 */
@Preview
public record SignatureResult(SignatureReason reason,
                              List<String> arguments,
                              Optional<String> domain,
                              Optional<String> selector,
                              Optional<Instant> time,
                              List<String> sellerDomains) {

    /**
     * Copies the lists, and refuses a missing member and a wrong number of arguments.
     *
     * @param reason        why the check came to its status
     * @param arguments     what a sentence about the reason needs, in its order
     * @param domain        the domain the signature names
     * @param selector      the selector it names
     * @param time          when it says the file was signed
     * @param sellerDomains the domains of the seller's e-mail addresses in the invoice
     */
    public SignatureResult {
        Objects.requireNonNull(reason, "reason");
        arguments = List.copyOf(arguments);
        Objects.requireNonNull(domain, "domain");
        Objects.requireNonNull(selector, "selector");
        Objects.requireNonNull(time, "time");
        sellerDomains = List.copyOf(sellerDomains);
        reason.message(arguments);
    }

    /**
     * Returns the status, which follows from the reason.
     *
     * @return the status
     */
    public SignatureStatus status() {
        return reason.status();
    }

    /**
     * Returns the reason as one English sentence without a full stop.
     *
     * @return the sentence
     */
    public String message() {
        return reason.message(arguments);
    }

    /**
     * Returns the domains of the seller's e-mail addresses the signature does not speak for:
     * those that are neither the signing domain nor below it. Without a signature, all of them.
     *
     * @return the domains a reader should be shown beside the one that signed
     */
    public List<String> otherSellerDomains() {
        return sellerDomains.stream().filter(seller -> domain
                .filter(signer -> DomainNames.isWithin(seller, signer)).isEmpty()).toList();
    }
}

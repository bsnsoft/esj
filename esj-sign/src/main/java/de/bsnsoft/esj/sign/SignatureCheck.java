package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.xml.XmlEncodingReport;
import java.security.InvalidKeyException;
import java.security.PublicKey;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Checks the domain signature of an invoice: which domain signed the file, whether it is still
 * the file that was signed, and where it is not signed, whether it should be.
 *
 * <p>What the check needs beside the file is what the domains publish, which it asks a
 * {@link DomainRecords} for, and the domains of the seller's e-mail addresses. It asks for the
 * key of a signed file, and for at most {@value #MAX_POLICY_NAMES} names for each domain of the
 * seller that did not sign it.
 *
 * <p>A signature proves that whoever controls the DNS of a domain signed the file. It does not
 * prove that this domain is the supplier: a forger has a domain as well. A program shows
 * {@link SignatureResult#domain()} and leaves the comparison to a reader who knows the
 * supplier's domain.
 *
 * <p>Instances are immutable, and as safe to share between threads as the records they ask.
 */
@Preview
public final class SignatureCheck {

    /** How many names are asked for what one domain of the seller says about every invoice. */
    static final int MAX_POLICY_NAMES = 5;

    private static final SemanticPath INVOICE_DATE = SemanticPath.of("/BT-2");

    private final DomainRecords records;

    private SignatureCheck(DomainRecords records) {
        this.records = records;
    }

    /**
     * Returns a check that looks up what the domains publish in the given place.
     *
     * @param records what the domains publish, for example {@link DnsRecords#system()}
     * @return the check
     */
    public static SignatureCheck of(DomainRecords records) {
        return new SignatureCheck(Objects.requireNonNull(records, "records"));
    }

    /**
     * Checks a file whose invoice has been read.
     *
     * @param xml      the bytes of the XML as they arrived, or as they stand in the PDF
     * @param invoice  the invoice read from them, for the domains of the seller and the invoice
     *                 date
     * @param received the day the invoice arrived, which decides whether it should be signed;
     *                 the invoice date does not, because a forger can write any date
     * @return what the check found
     */
    public SignatureResult check(byte[] xml, SemanticDocument invoice, LocalDate received) {
        Objects.requireNonNull(invoice, "invoice");
        return check(xml, SellerDomains.of(invoice), date(invoice), received);
    }

    /**
     * Checks a file.
     *
     * @param xml           the bytes of the XML as they arrived, or as they stand in the PDF
     * @param seller        the domains of the seller's e-mail addresses;
     *                      {@link SellerDomains#none()} where the invoice cannot be read
     * @param invoiceDate   the invoice date, which is only named in a sentence
     * @param received      the day the invoice arrived
     * @return what the check found
     */
    public SignatureResult check(byte[] xml, SellerDomains seller,
                                 Optional<LocalDate> invoiceDate, LocalDate received) {
        Objects.requireNonNull(xml, "xml");
        Objects.requireNonNull(seller, "seller");
        Objects.requireNonNull(invoiceDate, "invoiceDate");
        Objects.requireNonNull(received, "received");
        Claim claim = new Claim(seller.domains());
        Prolog prolog = Prolog.of(xml);
        if (prolog.signatures().isEmpty()) {
            Answer policy = policy(seller, received);
            return switch (policy.reason()) {
                case ALL_SIGNED -> invoiceDate
                        .filter(date -> date.isBefore(LocalDate.parse(policy.arguments().get(1))))
                        .map(date -> claim.result(SignatureReason.ALL_SIGNED_DATED_EARLIER,
                                policy.with(date.toString())))
                        .orElseGet(() -> claim.result(policy));
                default -> claim.result(policy);
            };
        }
        if (prolog.signatures().size() > 1) {
            return claim.result(SignatureReason.SEVERAL_SIGNATURES);
        }
        if (!prolog.sound()) {
            return claim.result(SignatureReason.PROLOG);
        }
        Prolog.Comment comment = prolog.signatures().get(0);
        SignatureComment signature;
        try {
            signature = SignatureComment.parse(comment.content(xml));
        } catch (SignatureComment.Unreadable e) {
            return e.argument() == null ? claim.result(e.reason())
                    : claim.result(e.reason(), e.argument());
        }
        claim.signature = signature;
        XmlEncodingReport encoding = XmlEncodingReport.of(xml);
        String declared = encoding.declaration().orElse(encoding.documented());
        if (!"UTF-8".equals(declared)) {
            return claim.result(SignatureReason.NOT_UTF8, declared);
        }
        Answer key = key(signature, SignatureComment.signedBytes(signature.signed(), xml,
                comment.start(), comment.end()));
        return claim.result(switch (key.reason()) {
            case FITS -> besideAnother(key, SignatureReason.SIGNED_BY_ANOTHER, signature.domain(),
                    seller, received);
            case NO_ANSWER -> besideAnother(key, SignatureReason.NAMES_ANOTHER,
                    signature.domain(), seller, received);
            default -> key;
        });
    }

    /**
     * Returns the answer about a signature after the domains of the seller it does not speak
     * for were asked.
     *
     * <p>A forger who changes an invoice can sign it anew with a domain of his own, and that
     * signature is sound. Where a domain of the seller says that it signs every invoice, such a
     * file lacks a signature just as an unsigned one does. Every address counts for itself: one
     * of the forger's own beside the supplier's would otherwise keep the supplier's domain from
     * being asked. An invoice whose addresses all belong to the domain that signed it costs one
     * lookup.
     *
     * @param key     the answer about the signature alone
     * @param missing the reason where a domain that did not sign says that it always does
     */
    private Answer besideAnother(Answer key, SignatureReason missing, String signer,
                                 SellerDomains seller, LocalDate received) {
        SellerDomains others = seller.notCoveredBy(signer);
        if (others.isEmpty()) {
            return key;
        }
        Answer policy = policy(others, received);
        return switch (policy.reason().status()) {
            case MISSING -> new Answer(missing, policy.with(signer));
            case UNSIGNED -> key;
            default -> key.reason() == SignatureReason.FITS ? policy : key;
        };
    }

    /** Looks up the key of a signature and holds the signature against it. */
    private Answer key(SignatureComment signature, byte[] signedBytes) {
        String name = DomainNames.keyName(signature.domain(), signature.selector());
        DomainRecords.Answer answer = records.texts(name);
        if (answer.outcome() == DomainRecords.Outcome.FAILED) {
            return Answer.of(SignatureReason.NO_ANSWER, name, answer.reason());
        }
        List<String> published = PublishedRecord.among(answer.texts());
        if (published.isEmpty()) {
            return Answer.of(SignatureReason.NO_KEY, name);
        }
        if (published.size() > 1) {
            return Answer.of(SignatureReason.SEVERAL_KEYS, name);
        }
        Optional<LocalDate> from;
        Optional<LocalDate> to;
        PublicKey key;
        try {
            PublishedRecord record = PublishedRecord.read(published.get(0));
            if (!SignatureComment.ALGORITHM.equals(record.required("k"))) {
                throw new PublishedRecord.Unusable("k");
            }
            String text = record.required("p");
            if (text.isEmpty()) {
                return Answer.of(SignatureReason.KEY_WITHDRAWN, name);
            }
            from = record.day("from");
            to = record.day("to");
            byte[] raw = SignatureComment.canonicalBase64(text, SignatureKeys.KEY_BYTES);
            if (raw == null) {
                throw new PublishedRecord.Unusable("p");
            }
            key = SignatureKeys.publicKey(raw);
            if (!SignatureKeys.verifies(key, signedBytes, signature.signature())) {
                return Answer.of(SignatureReason.CHANGED);
            }
        } catch (PublishedRecord.Unusable e) {
            return Answer.of(SignatureReason.KEY_UNUSABLE, name, e.member());
        } catch (InvalidKeyException e) {
            return Answer.of(SignatureReason.KEY_UNUSABLE, name, "p");
        }
        LocalDate day = LocalDate.ofInstant(signature.time(), ZoneOffset.UTC);
        if (from.isPresent() && day.isBefore(from.get())) {
            return Answer.of(SignatureReason.KEY_NOT_YET_VALID, name, from.get().toString(),
                    day.toString());
        }
        if (to.isPresent() && day.isAfter(to.get())) {
            return Answer.of(SignatureReason.KEY_EXPIRED, name, to.get().toString(),
                    day.toString());
        }
        return Answer.of(SignatureReason.FITS, signature.domain());
    }

    /**
     * Asks the seller's domains whether they sign every invoice.
     *
     * <p>For each domain the nearest record counts, from the domain itself up to two labels.
     * Whoever writes the invoice chooses the domains, so one of them can stand there only to
     * use up names or time. Each has a number of names of its own, the domains take turns, and
     * one that says it signs every invoice counts whatever became of the others. Where none
     * does, a question that stayed open is the answer: a walk that had to stop has not found
     * out that nothing is published.
     */
    private Answer policy(SellerDomains seller, LocalDate received) {
        if (seller.isEmpty()) {
            return Answer.of(SignatureReason.NO_SELLER_DOMAIN);
        }
        Optional<Answer> open = seller.unreadable().isEmpty() ? Optional.empty()
                : Optional.of(Answer.of(SignatureReason.ADDRESS_UNREADABLE,
                        String.join(", ", seller.unreadable())));
        Optional<Answer> later = Optional.empty();
        Map<String, DomainRecords.Answer> asked = new HashMap<>();
        Deque<Walk> walks = new ArrayDeque<>();
        seller.domains().forEach(domain -> walks.add(new Walk(domain, 1)));
        while (!walks.isEmpty()) {
            Walk walk = walks.remove();
            if (walk.names() > MAX_POLICY_NAMES) {
                open = open.or(() -> Optional.of(Answer.of(SignatureReason.TOO_MANY_NAMES,
                        Integer.toString(MAX_POLICY_NAMES))));
                continue;
            }
            Optional<Answer> said = said(walk.at(),
                    asked.computeIfAbsent(DomainNames.policyName(walk.at()), records::texts),
                    received);
            if (said.isEmpty()) {
                DomainNames.parent(walk.at())
                        .ifPresent(parent -> walks.add(new Walk(parent, walk.names() + 1)));
                continue;
            }
            Answer answer = said.get();
            switch (answer.reason()) {
                case ALL_SIGNED -> {
                    return answer;
                }
                case NOTHING_PUBLISHED -> {
                    // A record that promises nothing ends the walk and says nothing.
                }
                case BEFORE_ALL -> later = later.or(() -> said);
                default -> open = open.or(() -> said);
            }
        }
        if (open.isPresent()) {
            return open.get();
        }
        return later.orElseGet(() -> Answer.of(SignatureReason.NOTHING_PUBLISHED,
                String.join(", ", seller.domains())));
    }

    /** Returns what one name says about every invoice, or nothing where it has no record. */
    private static Optional<Answer> said(String domain, DomainRecords.Answer answer,
                                         LocalDate received) {
        String name = DomainNames.policyName(domain);
        if (answer.outcome() == DomainRecords.Outcome.FAILED) {
            return Optional.of(Answer.of(SignatureReason.NO_ANSWER, name, answer.reason()));
        }
        List<String> published = PublishedRecord.among(answer.texts());
        if (published.isEmpty()) {
            return Optional.empty();
        }
        if (published.size() > 1) {
            return Optional.of(Answer.of(SignatureReason.SEVERAL_POLICIES, name));
        }
        try {
            return Optional.of(PublishedRecord.read(published.get(0)).day("all")
                    .map(all -> Answer.of(received.isBefore(all) ? SignatureReason.BEFORE_ALL
                            : SignatureReason.ALL_SIGNED, domain, all.toString(),
                            received.toString()))
                    .orElseGet(() -> Answer.of(SignatureReason.NOTHING_PUBLISHED, domain)));
        } catch (PublishedRecord.Unusable e) {
            return Optional.of(Answer.of(SignatureReason.POLICY_UNUSABLE, name, e.member()));
        }
    }

    /**
     * Where the walk from a domain of the seller to its parents stands.
     *
     * @param at    the domain to ask next
     * @param names how many names the walk has asked for with this one
     */
    private record Walk(String at, int names) {
    }

    private static Optional<LocalDate> date(SemanticDocument invoice) {
        return invoice.value(INVOICE_DATE).flatMap(value -> {
            try {
                return Optional.of(value.asDate());
            } catch (RuntimeException e) {
                // A date that is none is a finding of the validation and no matter here.
                return Optional.empty();
            }
        });
    }

    /**
     * A reason with its arguments.
     *
     * @param reason    the reason
     * @param arguments the arguments
     */
    private record Answer(SignatureReason reason, List<String> arguments) {

        static Answer of(SignatureReason reason, String... arguments) {
            return new Answer(reason, List.of(arguments));
        }

        /** Returns the arguments with one more behind them. */
        List<String> with(String argument) {
            List<String> all = new ArrayList<>(arguments);
            all.add(argument);
            return all;
        }
    }

    /** What the file says of itself, which every result carries. */
    private static final class Claim {

        private final List<String> sellerDomains;
        private SignatureComment signature;

        Claim(List<String> sellerDomains) {
            this.sellerDomains = sellerDomains;
        }

        SignatureResult result(SignatureReason reason, String... arguments) {
            return result(reason, List.of(arguments));
        }

        SignatureResult result(Answer answer) {
            return result(answer.reason(), answer.arguments());
        }

        SignatureResult result(SignatureReason reason, List<String> arguments) {
            Optional<SignatureComment> named = Optional.ofNullable(signature);
            Optional<Instant> time = named.map(SignatureComment::time);
            return new SignatureResult(reason, arguments, named.map(SignatureComment::domain),
                    named.map(SignatureComment::selector), time, sellerDomains);
        }
    }
}

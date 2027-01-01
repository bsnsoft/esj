package de.bsnsoft.esj.check.internal;

import de.bsnsoft.esj.sign.DomainRecords;
import de.bsnsoft.esj.sign.SellerDomains;
import de.bsnsoft.esj.sign.SignatureCheck;
import de.bsnsoft.esj.sign.SignatureReason;
import de.bsnsoft.esj.sign.SignatureResult;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The check of the domain signature of an input: which domain signed the XML, asked of the
 * DNS within half of what is left of the time of the run.
 *
 * <p>It answers another question than the verdict and weighs nothing for it.
 */
public final class SignatureStep {

    private final DomainRecords records;
    private final LocalDate received;

    /**
     * Prepares a check.
     *
     * @param records  where the published keys are asked for
     * @param received the day the invoice was received, against which a key is valid
     */
    public SignatureStep(DomainRecords records, LocalDate received) {
        this.records = Objects.requireNonNull(records, "records");
        this.received = Objects.requireNonNull(received, "received");
    }

    /**
     * Checks the XML of an input: the file itself, or for a PDF the bytes embedded in it.
     *
     * @param input    the input as it was handed over
     * @param loaded   the document, read from it
     * @param deadline what is left of the time the command was given
     * @return what the check found
     */
    public SignatureResult check(Input input, Loaded loaded, Deadline deadline) {
        byte[] xml = loaded.xml(input).bytes();
        return found(xml, loaded, records, deadline);
    }

    private SignatureResult found(byte[] xml, Loaded loaded, DomainRecords from,
                                  Deadline deadline) {
        String step = "asking the DNS about the signature";
        try {
            return deadline.half(step).within(step, () -> result(xml, loaded, from));
        } catch (CheckException e) {
            // What the file says of itself needs no DNS, so it is told even now. Every
            // lookup of this second run ends at once, and the reason is replaced by the time.
            SignatureResult said = result(xml, loaded, name -> DomainRecords.Answer.failed(""));
            return said.reason() != SignatureReason.NO_ANSWER ? said
                    : new SignatureResult(SignatureReason.OUT_OF_TIME, List.of(), said.domain(),
                            said.selector(), said.time(), said.sellerDomains());
        }
    }

    private SignatureResult result(byte[] xml, Loaded loaded, DomainRecords from) {
        SignatureCheck check = SignatureCheck.of(from);
        return loaded.document().map(invoice -> check.check(xml, invoice, received))
                .orElseGet(() -> check.check(xml, SellerDomains.none(), Optional.empty(),
                        received));
    }
}

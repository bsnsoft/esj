package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.sign.DnsRecords;
import de.bsnsoft.esj.sign.DomainRecords;
import de.bsnsoft.esj.sign.SellerDomains;
import de.bsnsoft.esj.sign.SignatureCheck;
import de.bsnsoft.esj.sign.SignatureReason;
import de.bsnsoft.esj.sign.SignatureResult;
import java.net.InetSocketAddress;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * The check {@code --check-signature} adds to a run of {@code esj validate} or
 * {@code esj view}: which domain signed the XML, whether it was changed since, and whether it
 * should be signed where it is not.
 *
 * <p>It is the one part of these commands that asks a network, and it asks only the DNS. It
 * runs after the validation and takes no part in the verdict. The time it gets is half of what is
 * left, so that servers that do not answer cost the answer about the signature and not the
 * verdict or the report.
 */
final class SignatureRun {

    private final DomainRecords records;
    private final LocalDate received;

    private SignatureRun(DomainRecords records, LocalDate received) {
        this.records = records;
        this.received = received;
    }

    /**
     * Reads the options of the check, before anything else is done.
     *
     * @param check    whether {@code --check-signature} was given
     * @param server   what {@code --dns-server} named, or {@code null} for the servers of the
     *                 machine
     * @param received what {@code --received} named, or {@code null} for today
     * @param console  the streams of this run
     * @return the check, empty where it was not asked for
     * @throws CliException if an option is not written as it has to be
     */
    static Optional<SignatureRun> of(boolean check, String server, String received,
                                     Console console) {
        if (!check) {
            if (server != null || received != null) {
                console.warning("--dns-server and --received belong to --check-signature;"
                        + " without it no signature is checked and nothing is asked");
            }
            return Optional.empty();
        }
        return Optional.of(new SignatureRun(records(server),
                received == null ? LocalDate.now() : day(received)));
    }

    private static DomainRecords records(String server) {
        if (server != null) {
            InetSocketAddress address = DnsRecords.server(server).orElseThrow(() ->
                    CliException.input("--dns-server takes an IP address, with a port where it"
                            + " is not 53, such as 192.0.2.53, 192.0.2.53:5353 or"
                            + " [2001:db8::53]:5353, not " + ValueText.quoted(server)));
            return DnsRecords.of(List.of(address));
        }
        DnsRecords system = DnsRecords.system();
        return system.servers().isEmpty()
                ? name -> DomainRecords.Answer.failed("no DNS server found in /etc/resolv.conf;"
                        + " --dns-server names one")
                : system;
    }

    private static LocalDate day(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeException e) {
            throw CliException.input("--received takes a day such as 2027-02-01, not "
                    + ValueText.quoted(text));
        }
    }

    /**
     * Refuses a document that cannot carry a signature, before it is validated.
     *
     * @param loaded the document, read
     */
    static void requireXml(Loaded loaded) {
        if (loaded.syntax() == InputSyntax.ESJ) {
            throw noXml(loaded.name());
        }
    }

    /**
     * Returns the refusal of an ESJ document.
     *
     * @param name what the message calls the input
     * @return the refusal
     */
    static CliException noXml(String name) {
        return CliException.input(name + " is an ESJ document, and only the XML of an invoice"
                + " carries a signature; --check-signature takes the UBL or CII file, or the"
                + " PDF, as it arrived");
    }

    /**
     * Checks the XML of an input: the file itself, or for a PDF the bytes embedded in it.
     *
     * @param input    the input as it was handed over
     * @param loaded   the document, read from it
     * @param deadline what is left of the time the command was given
     * @return what the check found
     */
    SignatureOutcome check(Input input, Loaded loaded, Deadline deadline) {
        byte[] xml = loaded.xml(input).bytes();
        return new SignatureOutcome(found(xml, loaded, records, deadline),
                loaded.container().isPresent());
    }

    private SignatureResult found(byte[] xml, Loaded loaded, DomainRecords from,
                                  Deadline deadline) {
        String step = "asking the DNS about the signature";
        try {
            return deadline.half(step).within(step, () -> result(xml, loaded, from));
        } catch (CliException e) {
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

    /**
     * Returns the code the command leaves with: the one of the verdict, or
     * {@link ExitCode#SIGNATURE} where that is {@link ExitCode#SUCCESS} and the check of the
     * signature raised a doubt.
     *
     * @param verdict   the code of the verdict
     * @param signature what the check found, empty where it was not asked for
     * @return the code
     */
    static int exitCode(int verdict, Optional<SignatureOutcome> signature) {
        boolean doubt = signature.map(outcome -> outcome.result().status().raisesDoubt())
                .orElse(false);
        return verdict == ExitCode.SUCCESS && doubt ? ExitCode.SIGNATURE : verdict;
    }
}

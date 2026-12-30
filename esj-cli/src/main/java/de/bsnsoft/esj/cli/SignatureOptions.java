package de.bsnsoft.esj.cli;

import java.util.Optional;
import picocli.CommandLine.Option;

/**
 * The options of a command that checks the domain signature of the invoice it reads, which
 * are the same for {@code esj validate} and {@code esj view}. Without
 * {@code --check-signature} neither of them asks a network anything.
 */
final class SignatureOptions {

    @Option(order = 150, names = "--check-signature",
            description = "Also check the domain signature of the XML: which domain signed it,"
                    + " whether it was changed since, and where it is not signed, whether the"
                    + " seller's domain says that every invoice is. This asks the DNS and is"
                    + " the one thing this command asks a network for. The verdict on the"
                    + " invoice stays as it is; a doubt about the signature turns exit code 0"
                    + " into 10. Preview; see docs/signature.md.")
    private boolean check;

    @Option(order = 160, names = "--dns-server", paramLabel = "<ip[:port]>",
            description = "With --check-signature, ask this DNS server instead of the ones in"
                    + " /etc/resolv.conf.")
    private String server;

    @Option(order = 170, names = "--received", paramLabel = "<day>",
            description = "With --check-signature, the day the invoice arrived, which decides"
                    + " whether it should be signed. Default: today.")
    private String received;

    /**
     * Returns the check these options ask for.
     *
     * @param console the streams of this run
     * @return the check, empty where it was not asked for
     * @throws CliException if an option is not written as it has to be
     */
    Optional<SignatureRun> run(Console console) {
        return SignatureRun.of(check, server, received, console);
    }
}

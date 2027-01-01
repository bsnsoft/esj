package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.InputDetector;
import de.bsnsoft.esj.check.internal.InputSyntax;
import de.bsnsoft.esj.check.internal.ValueText;
import de.bsnsoft.esj.sign.InvoiceSigner;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

/**
 * {@code esj sign}: sign the XML of an invoice in the name of a domain.
 *
 * <p>The signature is one XML comment in front of the root element, and no other byte of the
 * file changes. It is over the bytes, so it is the last step: a program that writes the XML
 * anew breaks it. A PDF cannot be signed afterwards, because the invoice inside it would have
 * to be taken out and put back; {@code esj embed} and {@code esj render --embed cii} sign the
 * XML before it goes in.
 */
@Command(name = "sign",
        description = "Sign the XML of an invoice with a key of your own, so that a recipient"
                + " can check which domain it came from and that nobody changed it. The public"
                + " key stands in the DNS of the domain; esj keys new makes the key and prints"
                + " the record. Preview; see docs/signature.md.",
        sortOptions = false)
final class SignCommand implements Callable<Integer>, ReadsADocument {

    @Mixin
    private final GlobalFlags flags;

    private final Console console;

    @Parameters(index = "0", paramLabel = "<file|->",
            description = "The UBL or CII invoice to sign, or - for the standard input.")
    private String file;

    @Option(order = 10, names = "--key", paramLabel = "<file>", required = true,
            description = "The private key: a file of esj keys new, or an unencrypted Ed25519"
                    + " key of openssl.")
    private String key;

    @Option(order = 20, names = "--domain", paramLabel = "<domain>", required = true,
            description = "The domain that signs, for example example.de. Take the domain of"
                    + " the e-mail address the invoice names for the seller, or a parent of"
                    + " it.")
    private String domain;

    @Option(order = 30, names = "--selector", paramLabel = "<name>", required = true,
            description = "The name the domain publishes the key under, for example 2027a.")
    private String selector;

    @Option(order = 40, names = "--time", paramLabel = "<moment>",
            description = "Write this time of signing instead of the present one, in UTC, for"
                    + " example 2027-01-04T09:12:33Z. The same file, key and time give the same"
                    + " bytes.")
    private String time;

    @Option(order = 50, names = "--out", paramLabel = "<file|->",
            description = "Where the signed file is written. Default: the standard output.")
    private String out;

    SignCommand(Console console) {
        this.console = console;
        this.flags = new GlobalFlags(console.options());
    }

    @Override
    public Integer call() {
        InvoiceSigner signer = SigningOptions.signer(key, domain, selector, out);
        if (time != null) {
            signer = signer.withClock(Clock.fixed(moment(time), ZoneOffset.UTC));
        }
        Input input = Inputs.read(file, console);
        if (input.isPdf()) {
            throw CliException.unsupported(input.name() + " is a PDF, and the invoice in it is"
                    + " signed before it goes in: esj embed and esj render --embed cii take"
                    + " --sign-key, --sign-domain and --sign-selector");
        }
        if (InputDetector.detect(input.bytes()).filter(InputSyntax.ESJ::equals).isPresent()) {
            throw CliException.input(input.name() + " is an ESJ document, which carries no"
                    + " signature; esj convert --to cii or --to ubl writes it as XML and signs"
                    + " that with --sign-key, --sign-domain and --sign-selector");
        }
        byte[] signed = SigningOptions.sign(signer, input.bytes(), input.name());
        Output.write(out == null ? Input.STDIN_ARGUMENT : out, signed, console);
        console.verbose("signed " + input.name() + " for " + domain + " with the key "
                + selector);
        return ExitCode.SUCCESS;
    }

    private static Instant moment(String text) {
        Instant moment;
        try {
            moment = Instant.parse(text);
        } catch (DateTimeException e) {
            moment = Instant.EPOCH;
        }
        // Read and written back, so that a time with a fraction or an offset is refused rather
        // than changed into another one.
        if (!moment.toString().equals(text) || text.length() != "2027-01-04T09:12:33Z".length()) {
            throw CliException.input("--time takes a moment in UTC to the second, such as"
                    + " 2027-01-04T09:12:33Z, not " + ValueText.quoted(text));
        }
        return moment;
    }
}

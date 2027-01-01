package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.check.internal.Input;
import de.bsnsoft.esj.check.internal.ValueText;
import de.bsnsoft.esj.sign.SignatureKeys;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPair;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/**
 * {@code esj keys}: the key an issuer signs invoices with, and the DNS records that publish it.
 *
 * <p>{@code new} makes a key and writes it to a file only its owner can read. {@code show}
 * prints the records of a key that is there. Both print the public half; the private one is in
 * the file and nowhere else, not in an output, a message or a stack trace.
 */
@Command(name = "keys",
        description = "Make a key to sign invoices with, or show the DNS records of one: esj"
                + " keys new, esj keys show. Preview; see docs/signature.md.",
        synopsisSubcommandLabel = "<command>",
        commandListHeading = "%nCommands:%n",
        sortOptions = false)
final class KeysCommand implements Callable<Integer> {

    @Mixin
    private final GlobalFlags flags;

    private final Console console;

    @Spec
    private CommandSpec spec;

    private KeysCommand(Console console) {
        this.console = console;
        this.flags = new GlobalFlags(console.options());
    }

    /**
     * Returns the command with its two subcommands, for the top level to add.
     *
     * @param console the streams of the process
     * @return the command line of {@code esj keys}
     */
    static CommandLine tree(Console console) {
        return new CommandLine(new KeysCommand(console))
                .addSubcommand(new NewKey(console))
                .addSubcommand(new ShowKey(console));
    }

    @Override
    public Integer call() {
        spec.commandLine().usage(console.errWriter());
        return ExitCode.INPUT;
    }

    /** What the records say beside the key. */
    static final class RecordOptions {

        @Option(order = 20, names = "--domain", paramLabel = "<domain>", required = true,
                description = "The domain that signs, for example example.de.")
        private String domain;

        @Option(order = 30, names = "--selector", paramLabel = "<name>", required = true,
                description = "The name the domain publishes the key under: lower case letters,"
                        + " digits and hyphens, for example 2027a. Every key has its own, so"
                        + " that a new one can stand beside the old one.")
        private String selector;

        @Option(order = 40, names = "--from", paramLabel = "<day>",
                description = "The first day a signature with this key counts, for example"
                        + " 2027-01-01.")
        private String from;

        @Option(order = 50, names = "--to", paramLabel = "<day>",
                description = "The last such day.")
        private String to;

        private Optional<LocalDate> firstDay;
        private Optional<LocalDate> lastDay;

        /** Reads the options, before a key is made or read. */
        void check() {
            try {
                SignatureKeys.recordName(domain, selector);
            } catch (IllegalArgumentException e) {
                throw CliException.input(e.getMessage(), e);
            }
            firstDay = day("--from", from);
            lastDay = day("--to", to);
            if (firstDay.isPresent() && lastDay.isPresent()
                    && lastDay.get().isBefore(firstDay.get())) {
                throw CliException.input("--to lies before --from, so the key would count on no"
                        + " day");
            }
        }

        private static Optional<LocalDate> day(String option, String text) {
            try {
                return Optional.ofNullable(text).map(LocalDate::parse);
            } catch (DateTimeException e) {
                throw CliException.input(option + " takes a day such as 2027-01-01, not "
                        + ValueText.quoted(text));
            }
        }

        /** Prints the two records in the form of a zone file. */
        void print(KeyPair key, Console console) {
            console.line("1. Publish the key, then sign with --domain " + domain + " --selector "
                    + selector + ":");
            console.line();
            console.line(SignatureKeys.recordName(domain, selector) + ". IN TXT \""
                    + SignatureKeys.record(key.getPublic(), firstDay, lastDay) + "\"");
            console.line();
            console.line("2. Only once every invoice of " + domain + " is signed, publish the day"
                    + " from which that holds,");
            console.line("   in place of YYYY-MM-DD. From that day on an unsigned one is reported"
                    + " as suspicious:");
            console.line();
            console.line(SignatureKeys.policyName(domain) + ". IN TXT \"v=ESJ1;"
                    + " all=YYYY-MM-DD\"");
        }
    }

    /** {@code esj keys new}. */
    @Command(name = "new",
            description = "Make a new key, write it to a file only you can read, and print the"
                    + " two DNS records of the domain. A file that is there is never"
                    + " overwritten.",
            sortOptions = false)
    static final class NewKey implements Callable<Integer> {

        @Mixin
        private final GlobalFlags flags;

        private final Console console;

        @Option(order = 10, names = "--out", paramLabel = "<file>", required = true,
                description = "Where the private key is written: PKCS#8 in PEM, not encrypted,"
                        + " as openssl genpkey -algorithm ed25519 writes it. Whoever has this"
                        + " file can sign in the name of the domain.")
        private String out;

        @Mixin
        private RecordOptions record = new RecordOptions();

        NewKey(Console console) {
            this.console = console;
            this.flags = new GlobalFlags(console.options());
        }

        @Override
        public Integer call() {
            record.check();
            if (Input.STDIN_ARGUMENT.equals(out)) {
                throw CliException.input("a private key is not written to the standard output;"
                        + " --out names a file");
            }
            KeyPair key = SignatureKeys.create();
            write(out, SignatureKeys.write(key.getPrivate()).getBytes(StandardCharsets.US_ASCII));
            console.line("The private key is in " + out + ". Keep it secret and keep a copy.");
            console.line();
            record.print(key, console);
            return ExitCode.SUCCESS;
        }

        /**
         * Writes the key to a file that is made by this call and that nobody but its owner can
         * read at any moment, where the file system knows owners.
         */
        private static void write(String file, byte[] pem) {
            FileAttribute<?>[] mine = FileSystems.getDefault().supportedFileAttributeViews()
                    .contains("posix")
                    ? new FileAttribute<?>[] {PosixFilePermissions.asFileAttribute(
                            PosixFilePermissions.fromString("rw-------"))}
                    : new FileAttribute<?>[0];
            try (SeekableByteChannel channel = Files.newByteChannel(Path.of(file),
                    Set.of(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE), mine)) {
                ByteBuffer bytes = ByteBuffer.wrap(pem);
                while (bytes.hasRemaining()) {
                    channel.write(bytes);
                }
            } catch (InvalidPathException e) {
                throw CliException.input("not a usable file name: " + file, e);
            } catch (FileAlreadyExistsException e) {
                throw CliException.input(file + " is there already, and a key is never"
                        + " overwritten; esj keys show prints the records of a key", e);
            } catch (NoSuchFileException e) {
                throw CliException.output("cannot write " + file + ": no such directory", e);
            } catch (IOException e) {
                throw CliException.output("cannot write the key to " + file, e);
            }
        }
    }

    /** {@code esj keys show}. */
    @Command(name = "show",
            description = "Print the two DNS records of a key that is there.",
            sortOptions = false)
    static final class ShowKey implements Callable<Integer> {

        @Mixin
        private final GlobalFlags flags;

        private final Console console;

        @Parameters(index = "0", paramLabel = "<file>",
                description = "The file of the private key.")
        private String file;

        @Mixin
        private RecordOptions record = new RecordOptions();

        ShowKey(Console console) {
            this.console = console;
            this.flags = new GlobalFlags(console.options());
        }

        @Override
        public Integer call() {
            record.check();
            record.print(SigningOptions.key(file), console);
            return ExitCode.SUCCESS;
        }
    }
}

package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.sign.InvoiceSigner;
import de.bsnsoft.esj.sign.SignatureKeyException;
import de.bsnsoft.esj.sign.SignatureKeys;
import de.bsnsoft.esj.sign.SigningRefusedException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.Optional;
import picocli.CommandLine.Option;

/**
 * The three options of a command that writes an invoice as XML and can sign it: the key, the
 * domain and the name the domain publishes the key under.
 *
 * <p>The three go together, and a command line with some of them is refused rather than run
 * without a signature: a sender who meant to sign finds out here, not from the recipient.
 */
final class SigningOptions {

    /** The largest key file this tool reads; the one it writes has 119 bytes. */
    private static final int MAX_KEY_BYTES = 1 << 16;

    @Option(order = 200, names = "--sign-key", paramLabel = "<file>",
            description = "Sign the written XML with this private key, as the last step, in the"
                    + " name of --sign-domain. esj keys new makes one. Goes with --sign-domain"
                    + " and --sign-selector. Preview; see docs/signature.md.")
    private String key;

    @Option(order = 201, names = "--sign-domain", paramLabel = "<domain>",
            description = "The domain that signs, which publishes the public key in its DNS.")
    private String domain;

    @Option(order = 202, names = "--sign-selector", paramLabel = "<name>",
            description = "The name the domain publishes the key under.")
    private String selector;

    /**
     * Returns the signer these options name.
     *
     * @param out where the command writes, which must not be the file of the key
     * @return the signer, empty where none of the options was given
     * @throws CliException if only some were given, or one of them cannot be used
     */
    Optional<InvoiceSigner> signer(String out) {
        if (key == null && domain == null && selector == null) {
            return Optional.empty();
        }
        if (key == null || domain == null || selector == null) {
            throw CliException.input("--sign-key, --sign-domain and --sign-selector go"
                    + " together; a signature needs the key, the domain that signs and the name"
                    + " the domain publishes the key under");
        }
        return Optional.of(signer(key, domain, selector, out));
    }

    /**
     * Returns a signer, with everything that is wrong about one worded for the command line.
     *
     * @param key      the file of the private key
     * @param domain   the domain
     * @param selector the selector
     * @param out      where the command writes, {@code null} for the standard output
     * @return the signer
     */
    static InvoiceSigner signer(String key, String domain, String selector, String out) {
        InvoiceSigner signer;
        try {
            signer = InvoiceSigner.of(key(key).getPrivate(), domain, selector);
        } catch (IllegalArgumentException e) {
            throw CliException.input(e.getMessage(), e);
        }
        if (out != null && isKeyFile(key, out)) {
            throw CliException.input("--out names the file of the private key, which the invoice"
                    + " would replace");
        }
        return signer;
    }

    private static boolean isKeyFile(String key, String out) {
        try {
            return Files.isSameFile(Path.of(key), Path.of(out));
        } catch (InvalidPathException | IOException e) {
            // A file that is not there yet is not the key.
            return false;
        }
    }

    /**
     * Signs the XML of an invoice.
     *
     * @param signer the signer
     * @param xml    the XML
     * @param name   what a message calls it
     * @return the signed XML
     */
    static byte[] sign(InvoiceSigner signer, byte[] xml, String name) {
        try {
            return signer.sign(xml);
        } catch (SigningRefusedException e) {
            throw CliException.input(name + " was not signed: " + e.getMessage(), e);
        }
    }

    /**
     * Reads a private key from a file. No message quotes what is in it, and none quotes a key
     * that was given in place of the name: messages end up in logs.
     *
     * @param file the name of the file
     * @return the key
     */
    static KeyPair key(String file) {
        if (file.contains("-----BEGIN") || file.indexOf('\n') >= 0 || file.indexOf('\r') >= 0) {
            throw CliException.input("the private key is given as the name of a file, not as its"
                    + " text");
        }
        byte[] bytes;
        try (InputStream in = Files.newInputStream(Path.of(file))) {
            bytes = in.readNBytes(MAX_KEY_BYTES + 1);
        } catch (InvalidPathException e) {
            throw CliException.input("not a usable file name: " + file, e);
        } catch (NoSuchFileException e) {
            throw CliException.input("no such file: " + file, e);
        } catch (IOException e) {
            throw CliException.input("cannot read the key file " + file, e);
        }
        if (bytes.length > MAX_KEY_BYTES) {
            throw CliException.input(file + " is too large to be a key file");
        }
        try {
            return SignatureKeys.read(new String(bytes, StandardCharsets.ISO_8859_1));
        } catch (SignatureKeyException e) {
            throw CliException.input(file + ": " + e.getMessage(), e);
        }
    }
}

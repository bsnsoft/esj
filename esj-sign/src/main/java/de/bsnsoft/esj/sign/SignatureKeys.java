package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.internal.Base64Text;
import java.security.GeneralSecurityException;
import java.security.InvalidKeyException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.SignatureException;
import java.security.interfaces.EdECPrivateKey;
import java.security.spec.NamedParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The key an issuer signs with: made, written to a file and read from one, and shown as the
 * records the issuer publishes in the DNS.
 *
 * <p>The file is PKCS#8 in PEM, as {@code openssl genpkey -algorithm ed25519} writes it, and
 * either tool reads what the other wrote. The key is not encrypted: who can read the file can
 * sign in the name of the domain, until the domain withdraws the key.
 */
@Preview
public final class SignatureKeys {

    /** How many bytes an Ed25519 key has, the private one and the public one alike. */
    static final int KEY_BYTES = 32;

    private static final String ALGORITHM = "Ed25519";

    /** The DER of a private key in front of its 32 bytes (RFC 8410, section 7). */
    private static final byte[] PKCS8 = {0x30, 0x2e, 0x02, 0x01, 0x00, 0x30, 0x05, 0x06, 0x03,
        0x2b, 0x65, 0x70, 0x04, 0x22, 0x04, 0x20};

    /** The DER of a public key in front of its 32 bytes (RFC 8410, section 4). */
    private static final byte[] SPKI = {0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70,
        0x03, 0x21, 0x00};

    private static final Pattern PEM = Pattern.compile(
            "-----BEGIN ([A-Z0-9 ]{1,40})-----([A-Za-z0-9+/=\\s]*)-----END \\1-----");

    private SignatureKeys() {
        throw new AssertionError("no instances");
    }

    /**
     * Makes a new key.
     *
     * @return the key pair
     */
    public static KeyPair create() {
        try {
            return KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw unavailable(e);
        }
    }

    /**
     * Reads a private key from its PEM text.
     *
     * @param pem the text of the file
     * @return the private key, with the public key that belongs to it
     * @throws SignatureKeyException if the text holds no such key, holds several, or holds one
     *                               that is encrypted or of another kind
     */
    public static KeyPair read(String pem) {
        Matcher block = PEM.matcher(Objects.requireNonNull(pem, "pem"));
        if (!block.find()) {
            throw new SignatureKeyException("this is no private key in PEM; esj keys new and"
                    + " openssl genpkey -algorithm ed25519 write one");
        }
        String kind = block.group(1);
        if ("ENCRYPTED PRIVATE KEY".equals(kind)) {
            throw new SignatureKeyException("this key is encrypted, and this version reads an"
                    + " unencrypted one; openssl pkey writes it");
        }
        if (!"PRIVATE KEY".equals(kind)) {
            throw new SignatureKeyException("this is a " + kind + " and not an Ed25519 PRIVATE"
                    + " KEY in PKCS#8");
        }
        String body = block.group(2).replaceAll("\\s", "");
        if (block.find()) {
            throw new SignatureKeyException("this file holds more than one key");
        }
        PrivateKey key;
        try {
            key = KeyFactory.getInstance("EdDSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64Text.decode(body)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // The cause is not carried on: what a parser says about a key can quote it.
            throw new SignatureKeyException("this private key cannot be read as an Ed25519 key");
        }
        return new KeyPair(publicKey(key), key);
    }

    /**
     * Writes a private key as the PEM text {@code openssl genpkey} writes.
     *
     * @param key the key
     * @return the text, with a line feed at its end
     * @throws SignatureKeyException if it is no Ed25519 key, or does not hand out its bytes
     */
    public static String write(PrivateKey key) {
        return "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getEncoder().encodeToString(joined(PKCS8, seed(key)))
                + "\n-----END PRIVATE KEY-----\n";
    }

    /**
     * Returns the public key that belongs to a private key.
     *
     * @param key the private key
     * @return the public key
     * @throws SignatureKeyException if it is no Ed25519 key, or does not hand out its bytes
     */
    public static PublicKey publicKey(PrivateKey key) {
        byte[] seed = seed(key);
        try {
            // The platform has no call for this. Its generator takes the private key from the
            // source of randomness it is given and computes the public one, so a source that
            // hands out the key answers the question; the signature below holds it to that.
            KeyPairGenerator generator = KeyPairGenerator.getInstance(ALGORITHM);
            generator.initialize(NamedParameterSpec.ED25519, new Given(seed));
            PublicKey derived = generator.generateKeyPair().getPublic();
            byte[] probe = PKCS8.clone();
            if (!verifies(derived, probe, signature(key, probe))) {
                throw new IllegalStateException("this Java runtime makes an Ed25519 key in"
                        + " another way, so the public key cannot be told from the private one");
            }
            return derived;
        } catch (GeneralSecurityException e) {
            throw unavailable(e);
        }
    }

    /**
     * Returns the name of the record that publishes a key.
     *
     * @param domain   the domain
     * @param selector the selector
     * @return the name, for example {@code 2027a._esj.example.de}
     * @throws IllegalArgumentException if the domain or the selector is not written as
     *                                  {@link InvoiceSigner#of} asks
     */
    public static String recordName(String domain, String selector) {
        InvoiceSigner.requireKeyName(domain, selector);
        return DomainNames.keyName(domain, selector);
    }

    /**
     * Returns the text of the record that publishes a key.
     *
     * @param key  the public key
     * @param from the first day on which a signature with it counts, or an empty optional
     * @param to   the last such day, or an empty optional
     * @return the text of the TXT record
     * @throws IllegalArgumentException if {@code to} lies before {@code from}
     */
    public static String record(PublicKey key, Optional<LocalDate> from,
                                Optional<LocalDate> to) {
        if (from.isPresent() && to.isPresent() && to.get().isBefore(from.get())) {
            throw new IllegalArgumentException("the key would count until " + to.get()
                    + " and only from " + from.get() + " on");
        }
        return "v=ESJ1; k=ed25519; p=" + Base64.getEncoder().encodeToString(raw(key))
                + from.map(day -> "; from=" + day).orElse("")
                + to.map(day -> "; to=" + day).orElse("");
    }

    /**
     * Returns the name of the record that says from when on a domain signs every invoice.
     *
     * @param domain the domain
     * @return the name, for example {@code _esj.example.de}
     * @throws IllegalArgumentException if the domain is not written as {@link InvoiceSigner#of}
     *                                  asks
     */
    public static String policyName(String domain) {
        InvoiceSigner.requireKeyName(domain, "a");
        return DomainNames.policyName(domain);
    }

    /**
     * Returns the text of the record that says from when on a domain signs every invoice.
     *
     * @param all the first day from which every invoice of the domain is signed
     * @return the text of the TXT record
     */
    public static String policy(LocalDate all) {
        return "v=ESJ1; all=" + Objects.requireNonNull(all, "all");
    }

    /**
     * Tells whether a private key is one this module signs with.
     *
     * @param key the key
     * @return {@code true} for an Ed25519 key
     */
    static boolean isEd25519(PrivateKey key) {
        return key instanceof EdECPrivateKey edwards
                && ALGORITHM.equals(edwards.getParams().getName());
    }

    /** Signs a message. */
    static byte[] signature(PrivateKey key, byte[] message) throws GeneralSecurityException {
        Signature signature = Signature.getInstance(ALGORITHM);
        signature.initSign(key);
        signature.update(message);
        return signature.sign();
    }

    /**
     * Tells whether a signature is one of a message with a key.
     *
     * @throws InvalidKeyException if the bytes of the public key are no point of the curve
     */
    static boolean verifies(PublicKey key, byte[] message, byte[] signature)
            throws InvalidKeyException {
        try {
            Signature verifier = Signature.getInstance(ALGORITHM);
            verifier.initVerify(key);
            verifier.update(message);
            return verifier.verify(signature);
        } catch (InvalidKeyException e) {
            throw e;
        } catch (SignatureException e) {
            // Bytes that are the encoding of no signature at all.
            return false;
        } catch (GeneralSecurityException e) {
            throw unavailable(e);
        }
    }

    /**
     * Returns the public key of 32 bytes.
     *
     * @throws InvalidKeyException if they are no point of the curve
     */
    static PublicKey publicKey(byte[] raw) throws InvalidKeyException {
        try {
            return KeyFactory.getInstance(ALGORITHM)
                    .generatePublic(new X509EncodedKeySpec(joined(SPKI, raw)));
        } catch (GeneralSecurityException e) {
            throw new InvalidKeyException("not a public key", e);
        }
    }

    private static byte[] raw(PublicKey key) {
        byte[] encoded = key.getEncoded();
        if (encoded == null || encoded.length != SPKI.length + KEY_BYTES
                || !Arrays.equals(encoded, 0, SPKI.length, SPKI, 0, SPKI.length)) {
            throw new SignatureKeyException("not an Ed25519 public key");
        }
        return Arrays.copyOfRange(encoded, SPKI.length, encoded.length);
    }

    private static byte[] seed(PrivateKey key) {
        Objects.requireNonNull(key, "key");
        if (!isEd25519(key)) {
            throw new SignatureKeyException("this is not an Ed25519 key, which is the one kind"
                    + " of key a signature of version 1 is made with");
        }
        return ((EdECPrivateKey) key).getBytes()
                .filter(bytes -> bytes.length == KEY_BYTES)
                .orElseThrow(() -> new SignatureKeyException("this key does not hand out its"
                        + " bytes, as a key in a hardware module does not"));
    }

    private static byte[] joined(byte[] first, byte[] second) {
        byte[] both = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, both, first.length, second.length);
        return both;
    }

    private static IllegalStateException unavailable(GeneralSecurityException e) {
        return new IllegalStateException("every Java runtime from version 15 on has Ed25519", e);
    }

    /** A source of randomness that hands out one given value. */
    private static final class Given extends SecureRandom {

        private static final long serialVersionUID = 1L;

        private final transient byte[] value;

        Given(byte[] value) {
            super(null, null);
            this.value = value;
        }

        @Override
        public void nextBytes(byte[] bytes) {
            if (bytes.length != value.length) {
                throw new IllegalStateException("asked for " + bytes.length + " bytes");
            }
            System.arraycopy(value, 0, bytes, 0, bytes.length);
        }

        @Override
        public String getAlgorithm() {
            return "given";
        }
    }
}

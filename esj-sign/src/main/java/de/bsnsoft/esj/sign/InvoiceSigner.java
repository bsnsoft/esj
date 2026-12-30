package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.xml.InvoiceSyntax;
import de.bsnsoft.esj.xml.XmlEncodingReport;
import java.io.ByteArrayInputStream;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Signs the XML of an invoice in the name of a domain.
 *
 * <p>The signature is one XML comment in front of the root element. Nothing else of the file
 * changes, no byte of it, and a program that knows nothing of the signature reads the same
 * invoice as before. What is signed are the bytes of the file, so the file has to reach the
 * recipient as it is: a program that reads the XML and writes it anew, even without changing a
 * value, breaks the signature. Sign last.
 *
 * <p>The recipient finds the public key in the DNS of the domain
 * ({@link SignatureKeys#recordName(String, String)}). Sign with the domain of the seller's
 * e-mail address in the invoice (BT-34 or BT-43), or a parent of it: that is the domain the
 * recipient can compare, and the one a check asks whether it signs every invoice.
 *
 * <p>Instances are immutable. Two calls sign with two times unless
 * {@link #withClock(Clock)} fixes it; everything else of a signature is a function of the file
 * and the key.
 */
@Preview
public final class InvoiceSigner {

    private final PrivateKey key;
    private final String domain;
    private final String selector;
    private final Clock clock;

    private InvoiceSigner(PrivateKey key, String domain, String selector, Clock clock) {
        this.key = key;
        this.domain = domain;
        this.selector = selector;
        this.clock = clock;
    }

    /**
     * Returns a signer that takes the time of signing from the system clock.
     *
     * @param key      the private key, an Ed25519 key such as {@link SignatureKeys#read} returns
     * @param domain   the domain that signs, in lower case ASCII without a trailing dot; a name
     *                 with other letters is written in its {@code xn--} form
     * @param selector the name the domain publishes the key under: lower case letters, digits
     *                 and inner hyphens
     * @return the signer
     * @throws SignatureKeyException    if the key is not an Ed25519 key
     * @throws IllegalArgumentException if the domain or the selector is not written that way
     * @throws NullPointerException     if an argument is {@code null}
     */
    public static InvoiceSigner of(PrivateKey key, String domain, String selector) {
        Objects.requireNonNull(key, "key");
        requireKeyName(domain, selector);
        if (!SignatureKeys.isEd25519(key)) {
            throw new SignatureKeyException("a signature of version 1 is made with an Ed25519"
                    + " key, and this is a key of another kind");
        }
        return new InvoiceSigner(key, domain, selector, Clock.systemUTC());
    }

    /**
     * Checks that a domain and a selector can name a key.
     *
     * @param domain   the domain
     * @param selector the selector
     * @throws IllegalArgumentException if one of them is not written as {@link #of} asks
     */
    static void requireKeyName(String domain, String selector) {
        Objects.requireNonNull(domain, "domain");
        Objects.requireNonNull(selector, "selector");
        if (!DomainNames.isDomain(domain)) {
            throw new IllegalArgumentException("a domain is written like example.de: lower case"
                    + " ASCII letters, digits and hyphens, two labels at least, no trailing dot,"
                    + " and a name with other letters in its xn-- form");
        }
        if (!DomainNames.isSelector(selector)) {
            throw new IllegalArgumentException("a selector is written like 2027a: lower case"
                    + " letters, digits and inner hyphens, at most 63 characters");
        }
        if (!SignatureComment.isKeyName(domain, selector)) {
            throw new IllegalArgumentException("the domain and the selector together are longer"
                    + " than a name of the DNS may be");
        }
    }

    /**
     * Returns this signer with another clock.
     *
     * @param value the clock the time of signing is taken from, to the second
     * @return the signer
     */
    public InvoiceSigner withClock(Clock value) {
        return new InvoiceSigner(key, domain, selector, Objects.requireNonNull(value, "value"));
    }

    /**
     * Returns the domain this signer signs for.
     *
     * @return the domain
     */
    public String domain() {
        return domain;
    }

    /**
     * Returns the name under which the domain publishes the key.
     *
     * @return the selector
     */
    public String selector() {
        return selector;
    }

    /**
     * Signs one file.
     *
     * @param xml the bytes of a UBL or CII invoice in UTF-8, which are not changed
     * @return the same bytes with the signature comment behind the XML declaration, or where
     *         there is none, in front of the first other thing
     * @throws SigningRefusedException if the file is signed already, is not written in UTF-8, is
     *                                 not well-formed XML, carries a document type declaration,
     *                                 or is no invoice of a syntax this project reads
     * @throws NullPointerException    if {@code xml} is {@code null}
     */
    public byte[] sign(byte[] xml) {
        Objects.requireNonNull(xml, "xml");
        requireUtf8(xml);
        requireInvoice(xml);
        Prolog prolog = Prolog.of(xml);
        if (!prolog.sound()) {
            throw new SigningRefusedException("this file cannot be signed: what stands in front"
                    + " of its root element cannot be read");
        }
        if (!prolog.signatures().isEmpty()) {
            throw new SigningRefusedException("this file is signed already, and a file carries"
                    + " one signature; sign the file without it");
        }
        String text = SignatureComment.signedText(domain, selector, clock.instant());
        int at = prolog.insertAt();
        byte[] signature;
        try {
            signature = SignatureKeys.signature(key,
                    SignatureComment.signedBytes(text, xml, at, at));
        } catch (GeneralSecurityException e) {
            throw new SignatureKeyException("this key does not sign");
        }
        byte[] comment = SignatureComment.comment(text, signature);
        byte[] signed = new byte[xml.length + comment.length];
        System.arraycopy(xml, 0, signed, 0, at);
        System.arraycopy(comment, 0, signed, at, comment.length);
        System.arraycopy(xml, at, signed, at + comment.length, xml.length - at);
        return signed;
    }

    private static void requireUtf8(byte[] xml) {
        XmlEncodingReport encoding = XmlEncodingReport.of(xml);
        if (!"UTF-8".equals(encoding.documented())
                || encoding.declaration().filter(name -> !"UTF-8".equals(name)).isPresent()) {
            throw new SigningRefusedException("a signed file is written in UTF-8, and this one"
                    + " says that it is " + encoding.declaration().orElse(encoding.documented())
                    + "; write it in UTF-8 first");
        }
        if (!encoding.consistent()) {
            throw new SigningRefusedException("this file says that it is written in UTF-8, and"
                    + " its bytes are not");
        }
    }

    /**
     * Reads the file to its end with a parser that resolves nothing: whoever signs vouches for
     * an invoice a recipient can read.
     */
    private static void requireInvoice(byte[] xml) {
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
        factory.setXMLResolver((publicId, systemId, baseUri, namespace) -> {
            throw new XMLStreamException("nothing is resolved");
        });
        try {
            XMLStreamReader reader = factory.createXMLStreamReader(new ByteArrayInputStream(xml));
            try {
                boolean root = true;
                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.DTD) {
                        throw new SigningRefusedException("this file carries a document type"
                                + " declaration, which no invoice has");
                    }
                    if (event == XMLStreamConstants.START_ELEMENT && root) {
                        root = false;
                        requireSyntax(reader);
                    }
                }
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            throw new SigningRefusedException("this file is not well-formed XML");
        }
    }

    private static void requireSyntax(XMLStreamReader reader) {
        String namespace = Optional.ofNullable(reader.getNamespaceURI()).orElse("");
        if (InvoiceSyntax.of(namespace, reader.getLocalName()).isEmpty()) {
            throw new SigningRefusedException("this file is no UBL invoice, no UBL credit note"
                    + " and no cross industry invoice");
        }
    }

    /**
     * Tells whether another object is a signer with the same key, domain, selector and clock.
     *
     * @param other the object to compare with
     * @return {@code true} if they are equal
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof InvoiceSigner that && key.equals(that.key)
                && domain.equals(that.domain) && selector.equals(that.selector)
                && clock.equals(that.clock);
    }

    /**
     * Returns a hash code consistent with {@link #equals(Object)}.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(domain, selector, clock);
    }

    /**
     * Returns the domain and the selector, and nothing of the key.
     *
     * @return a one-line description
     */
    @Override
    public String toString() {
        return "InvoiceSigner[domain=" + domain + ", selector=" + selector + "]";
    }
}

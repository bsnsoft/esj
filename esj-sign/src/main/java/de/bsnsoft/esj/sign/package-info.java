/**
 * A signature that says which domain an invoice came from and whether the file was changed on
 * the way, in the way mail servers sign mail: the issuer signs with a key of its own, the
 * public key stands in the DNS of the issuer's domain, and nobody in between is asked. A
 * preview.
 *
 * <p>The issuer makes a key once ({@link de.bsnsoft.esj.sign.SignatureKeys}), publishes the
 * record it gets, and signs the XML of every invoice as the last step
 * ({@link de.bsnsoft.esj.sign.InvoiceSigner}). The recipient checks the bytes as they arrived
 * ({@link de.bsnsoft.esj.sign.SignatureCheck}). The signature is one XML comment in front of
 * the root element:
 *
 * <pre>{@code
 * <!-- esj-signature: v=1; a=ed25519; d=example.de; s=2027a; t=2027-01-04T09:12:33Z; b=… -->
 * }</pre>
 *
 * <p>{@code docs/signature.md} describes the format, so that another implementation can be
 * written against it, and says what such a signature does not prove; the vectors of
 * {@code conformance/signature} hold every implementation to the same answers.
 */
@Preview
package de.bsnsoft.esj.sign;

import de.bsnsoft.esj.Preview;

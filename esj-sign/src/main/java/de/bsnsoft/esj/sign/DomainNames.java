package de.bsnsoft.esj.sign;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Names of the DNS as this format writes them: ASCII, lower case, without a trailing dot. */
final class DomainNames {

    /** The longest name of the DNS in this notation (RFC 1035, 2.3.4). */
    static final int MAX_NAME = 253;

    /** The longest label (RFC 1035, 2.3.4). */
    private static final int MAX_LABEL = 63;

    private static final Pattern LABEL = Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");

    private static final String ACE_PREFIX = "xn--";

    private DomainNames() {
        throw new AssertionError("no instances");
    }

    /**
     * Tells whether a text is the domain of an organization as a signature may name it: two
     * labels at least, each of letters, digits and inner hyphens, the last one not a number,
     * so that an IP address is none.
     */
    static boolean isDomain(String text) {
        if (text.length() > MAX_NAME) {
            return false;
        }
        String[] labels = text.split("\\.", -1);
        if (labels.length < 2) {
            return false;
        }
        for (String label : labels) {
            if (!LABEL.matcher(label).matches()) {
                return false;
            }
        }
        String last = labels[labels.length - 1];
        return !last.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    /** Tells whether a text may stand as the selector of a key. */
    static boolean isSelector(String text) {
        return LABEL.matcher(text).matches();
    }

    /** Returns the name of a key record, for a domain and a selector that were checked. */
    static String keyName(String domain, String selector) {
        return selector + "." + policyName(domain);
    }

    /** Returns the name of the record about every invoice of a domain that was checked. */
    static String policyName(String domain) {
        return "_esj." + domain;
    }

    /** Tells whether a domain is another one or lies below it. */
    static boolean isWithin(String domain, String parent) {
        return domain.equals(parent) || domain.endsWith("." + parent);
    }

    /** Returns the name one label shorter, or nothing where two labels are left. */
    static Optional<String> parent(String domain) {
        String parent = domain.substring(domain.indexOf('.') + 1);
        return parent.indexOf('.') < 0 ? Optional.empty() : Optional.of(parent);
    }

    /**
     * Returns the domain of an e-mail address, or nothing where the text has none.
     *
     * <p>What stands behind the last at sign counts, which is where a mail server looks as
     * well. A domain written in letters outside ASCII is brought into the form the DNS has
     * for it.
     */
    static Optional<String> ofAddress(String address) {
        String text = address.strip();
        int at = text.lastIndexOf('@');
        if (at < 1) {
            return Optional.empty();
        }
        String domain = text.substring(at + 1);
        if (domain.endsWith(".")) {
            domain = domain.substring(0, domain.length() - 1);
        }
        if (domain.length() > MAX_NAME) {
            return Optional.empty();
        }
        return ascii(domain.toLowerCase(Locale.ROOT)).filter(DomainNames::isDomain);
    }

    /**
     * Returns a domain with every label that is not ASCII in its {@code xn--} form.
     *
     * <p>{@code java.net.IDN} follows the first edition of the standard and turns the sharp s
     * into two letters, which since 2010 is another domain: the invoice of
     * {@code straße.example} would be held against what {@code strasse.example} publishes. So
     * the labels are encoded here as they are written, in lower case and composed form.
     */
    private static Optional<String> ascii(String domain) {
        if (domain.chars().allMatch(c -> c < 0x80)) {
            return Optional.of(domain);
        }
        StringBuilder name = new StringBuilder();
        for (String label : Normalizer.normalize(domain, Normalizer.Form.NFC).split("\\.", -1)) {
            if (name.length() > 0) {
                name.append('.');
            }
            if (label.chars().allMatch(c -> c < 0x80)) {
                name.append(label);
                continue;
            }
            int[] points = label.codePoints().toArray();
            for (int point : points) {
                if (point != '-' && !Character.isLetterOrDigit(point)
                        && Character.getType(point) != Character.NON_SPACING_MARK) {
                    return Optional.empty();
                }
            }
            String encoded = ACE_PREFIX + Punycode.encode(points);
            if (encoded.length() > MAX_LABEL) {
                return Optional.empty();
            }
            name.append(encoded);
        }
        return Optional.of(name.toString());
    }
}

package de.bsnsoft.esj.pdf;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * What an international bank account number is: the form each country gives it, and the check
 * of its digits (ISO 13616 and ISO 7064, mod 97-10).
 */
final class Ibans {

    /** The longest account number the standard allows. */
    static final int LONGEST = 34;

    private static final int SHORTEST = 15;

    /**
     * The countries of the registry of ISO 13616 and how the number of each goes on behind
     * its check digits: the parts of the account, each with how many characters it has and
     * whether they are digits (n), letters (a) or either (c).
     */
    private static final Map<String, Form> FORMS = forms("""
            AD4n4n12c AE3n16n AL8n16c AT5n11n AZ4a20c BA3n3n8n2n BE3n7n2n BG4a4n2n8c
            BH4a14c BI5n5n11n2n BR8n5n10n1a1c BY4c4n16c CH5n12c CR4n14n CY3n5n16c
            CZ4n6n10n DE8n10n DJ5n5n11n2n DK4n9n1n DO4c20n EE2n2n11n1n EG4n4n17n
            ES4n4n1n1n10n FI3n11n FK2a12n FO4n9n1n FR5n5n11c2n GB4a6n8n GE2a16n
            GI4a15c GL4n9n1n GR3n4n16c GT4c20c HN4a20n HR7n10n HU3n4n1n15n1n IE4a6n8n
            IL3n3n13n IQ4a3n12n IS4n2n6n10n IT1a5n5n12c JO4a4n18c KW4a22c KZ3n13c
            LB4n20c LC4a24c LI5n12c LT5n11n LU3n13c LV4a13c LY3n3n15n MC5n5n11c2n
            MD2c18c ME3n13n2n MK3n10c2n MN4n12n MR5n5n11n2n MT4a5n18c
            MU4a2n2n12n3n3a NI4a20n NL4a10n NO4n6n1n OM3n16c PK4a16c PL8n16n PS4a21c
            PT4n4n11n2n QA4a21c RO4a16c RS3n13n2n RU9n5n15c SA2n18c SC4a2n2n16n3a
            SD2n12n SE3n16n1n SI5n8n2n SK4n6n10n SM1a5n5n12c SO4n3n12n ST4n4n11n2n
            SV4a20n TL3n14n2n TN2n3n13n2n TR5n1n16c UA6n19c VA3n15n VG4a16n
            XK4n10n2n YE4a4n18c""");

    private Ibans() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the account number a text is, without its spaces and in capitals.
     *
     * @param text the text
     * @return the number, or {@code null} where the text is none
     */
    static String of(String text) {
        StringBuilder plain = new StringBuilder(LONGEST);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                continue;
            }
            if (plain.length() == LONGEST) {
                return null;
            }
            plain.append(c);
        }
        String number = plain.toString().toUpperCase(Locale.ROOT);
        if (number.length() < SHORTEST) {
            return null;
        }
        Form form = form(number.charAt(0), number.charAt(1));
        return (form == null || form.length() == number.length()) && valid(number) ? number
                : null;
    }

    /** Returns the form of the numbers of a country, {@code null} for one not listed. */
    static Form form(int first, int second) {
        if (first < 'A' || first > 'Z' || second < 'A' || second > 'Z') {
            return null;
        }
        return FORMS.get("" + (char) first + (char) second);
    }

    /**
     * How the numbers of one country are built.
     *
     * @param kinds what stands at each place: {@code n} a digit, {@code a} a letter,
     *              {@code c} either
     * @param parts the places at which a part of the number begins, as the bits of a number
     */
    record Form(String kinds, long parts) {

        /** Returns how many characters a number has. */
        int length() {
            return kinds.length();
        }

        /** Tells whether a character, a capital if it is a letter, may stand at a place. */
        boolean fits(int place, int c) {
            char kind = kinds.charAt(place);
            return c >= '0' && c <= '9' && kind != 'a' || c >= 'A' && c <= 'Z' && kind != 'n';
        }

        /** Tells whether a part of the account begins at a place, such as the bank code. */
        boolean part(int place) {
            return (parts & 1L << place) != 0;
        }
    }

    /** Tells whether a number has the form of an account number and its digits check. */
    static boolean valid(String number) {
        if (number.length() < 5 || !letter(number.charAt(0)) || !letter(number.charAt(1))
                || !digit(number.charAt(2)) || !digit(number.charAt(3))) {
            return false;
        }
        int rest = 0;
        for (int i = 0; i < number.length(); i++) {
            char c = number.charAt((i + 4) % number.length());
            if (digit(c)) {
                rest = (rest * 10 + (c - '0')) % 97;
            } else if (letter(c)) {
                rest = (rest * 100 + (c - 'A' + 10)) % 97;
            } else {
                return false;
            }
        }
        return rest == 1;
    }

    /** Returns a number in blocks of four, as a bank prints it. */
    static String blocks(String number) {
        StringBuilder blocks = new StringBuilder(number.length() + 8);
        for (int i = 0; i < number.length(); i++) {
            if (i > 0 && i % 4 == 0) {
                blocks.append(' ');
            }
            blocks.append(number.charAt(i));
        }
        return blocks.toString();
    }

    private static boolean letter(char c) {
        return c >= 'A' && c <= 'Z';
    }

    private static boolean digit(char c) {
        return c >= '0' && c <= '9';
    }

    private static Map<String, Form> forms(String registry) {
        Map<String, Form> forms = new HashMap<>();
        for (String entry : registry.split("\\s+")) {
            StringBuilder kinds = new StringBuilder("aann");
            long parts = 0;
            int count = 0;
            for (char c : entry.substring(2).toCharArray()) {
                if (digit(c)) {
                    count = count * 10 + (c - '0');
                } else {
                    parts |= 1L << kinds.length();
                    kinds.append(String.valueOf(c).repeat(count));
                    count = 0;
                }
            }
            forms.put(entry.substring(0, 2), new Form(kinds.toString(), parts));
        }
        return Map.copyOf(forms);
    }
}

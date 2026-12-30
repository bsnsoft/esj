package de.bsnsoft.esj.pdf;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * What an international bank account number is: its form, the length each country gives it,
 * and the check of its digits (ISO 13616 and ISO 7064, mod 97-10).
 */
final class Ibans {

    /** The longest account number the standard allows. */
    static final int LONGEST = 34;

    private static final int SHORTEST = 15;

    /**
     * The countries of the registry of ISO 13616 and the length of a number in each.
     */
    private static final Map<String, Integer> LENGTHS = lengths(
            "AD24 AE23 AL28 AT20 AZ28 BA20 BE16 BG22 BH22 BI27 BR29 BY28 CH21 CR22 CY28 CZ24"
                    + " DE22 DJ27 DK18 DO28 EE20 EG29 ES24 FI18 FK18 FO18 FR27 GB22 GE22 GI23"
                    + " GL18 GR27 GT28 HN28 HR21 HU28 IE22 IL23 IQ23 IS26 IT27 JO30 KW30 KZ20"
                    + " LB28 LC32 LI21 LT20 LU20 LV21 LY25 MC27 MD24 ME22 MK19 MN20 MR27 MT31"
                    + " MU30 NI28 NL18 NO15 OM23 PK24 PL28 PS29 PT25 QA29 RO24 RS22 RU33 SA24"
                    + " SC31 SD18 SE24 SI19 SK24 SM27 SO23 ST25 SV28 TL23 TN24 TR26 UA29 VA22"
                    + " VG24 XK20 YE30");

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
        int length = length(number.charAt(0), number.charAt(1));
        return (length == 0 || length == number.length()) && valid(number) ? number : null;
    }

    /** Returns how long a number of a country is, {@code 0} for a country not listed. */
    static int length(int first, int second) {
        if (first < 'A' || first > 'Z' || second < 'A' || second > 'Z') {
            return 0;
        }
        return LENGTHS.getOrDefault("" + (char) first + (char) second, 0);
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

    private static Map<String, Integer> lengths(String registry) {
        Map<String, Integer> lengths = new HashMap<>();
        for (String entry : registry.split(" ")) {
            lengths.put(entry.substring(0, 2), Integer.valueOf(entry.substring(2)));
        }
        return Map.copyOf(lengths);
    }
}

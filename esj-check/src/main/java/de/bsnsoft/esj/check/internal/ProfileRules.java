package de.bsnsoft.esj.check.internal;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The rules a profile puts in the place of a rule of EN 16931. The profile EXTENDED of
 * Factur-X and ZUGFeRD levels some core rules down and checks a wider rule of its own
 * instead, under the number of the core rule behind {@code BR-FXEXT-}: {@code BR-FXEXT-CO-10}
 * stands for {@code BR-CO-10}, {@code BR-FXEXT-27} for {@code BR-27}. The pack states no such
 * list, so it is read from the numbers. A rule of the profile about the syntax, such as
 * {@code BR-FXEXT-CII-DT-097}, has no partner, and neither has {@code BR-FXEXT-CO-32}: it
 * checks the net amount of a line against its price, which EN 16931-1:2017 has no rule for
 * (the rule of the 2026 edition under that number is about something else).
 */
final class ProfileRules {

    private static final String EXTENDED = "BR-FXEXT-";

    /** The rules of the profile whose number names no rule of EN 16931-1:2017. */
    static final java.util.Set<String> WITHOUT_PARTNER = java.util.Set.of(
            "BR-FXEXT-CII-DT-097", "BR-FXEXT-CO-32");

    /** What may follow the prefix: a number, a group and a number, and a variant. */
    private static final Pattern CORE = Pattern.compile(
            "(?:BR-)?((?:(?:CO|AE|E|G|IC|IG|IP|O|S|Z|DEC)-)?[0-9]{2})(?:-[0-9])?");

    private ProfileRules() {
    }

    /**
     * Returns the rule of EN 16931 a rule of a profile stands in the place of.
     *
     * @param code the number of the rule of the profile
     * @return the number of the core rule, or empty where it stands for none
     */
    static Optional<String> partner(String code) {
        if (!code.startsWith(EXTENDED) || WITHOUT_PARTNER.contains(code)) {
            return Optional.empty();
        }
        Matcher matcher = CORE.matcher(code.substring(EXTENDED.length()));
        return matcher.matches() ? Optional.of("BR-" + matcher.group(1)) : Optional.empty();
    }
}

package de.bsnsoft.esj.check.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.rules.en16931.En16931Pack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Every rule of its own the profile EXTENDED checks has the core rule it stands for, or is
 * named here as one without.
 */
class ProfileRulesTest {

    private static final Path SCHEMATRON = Path.of("..", "packs", "factur-x", "1.10",
            "2026-12-08", "extended", "schematron", "FACTUR-X_EXTENDED.xslt");


    @Test
    void everyRuleOfTheProfileFindsItsPartnerOrIsNamed() throws IOException {
        Matcher matcher = Pattern.compile("BR-FXEXT-[A-Z0-9-]*[0-9]")
                .matcher(Files.readString(SCHEMATRON));
        Set<String> codes = new TreeSet<>();
        while (matcher.find()) {
            codes.add(matcher.group());
        }
        assertTrue(codes.size() > 40, codes.toString());
        Set<String> core = Set.copyOf(En16931Pack.engine(Registry.en16931()).ruleIds());
        for (String code : codes) {
            Optional<String> partner = ProfileRules.partner(code);
            if (ProfileRules.WITHOUT_PARTNER.contains(code)) {
                assertFalse(partner.isPresent(), code + " is named as without a partner");
            } else {
                assertTrue(partner.isPresent(), code + " has no partner");
                assertTrue(core.contains(partner.orElseThrow()),
                        code + " stands for " + partner + ", which the core pack lacks");
            }
        }
    }

    @Test
    void theNumbersGiveThePartner() {
        assertEquals(Optional.of("BR-CO-10"), ProfileRules.partner("BR-FXEXT-CO-10"));
        assertEquals(Optional.of("BR-27"), ProfileRules.partner("BR-FXEXT-27"));
        assertEquals(Optional.of("BR-54"), ProfileRules.partner("BR-FXEXT-BR-54-1"));
        assertEquals(Optional.of("BR-IG-08"), ProfileRules.partner("BR-FXEXT-IG-08"));
        assertEquals(Optional.empty(), ProfileRules.partner("BR-CO-10"));
        assertEquals(Optional.empty(), ProfileRules.partner("BR-FXEXT-CO-32"));
    }
}

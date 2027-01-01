package de.bsnsoft.esj.bindings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.internal.TaxPointDateCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Holds the table of {@link TaxPointDateCode} to the codes the validation artefacts of the
 * bundled pack admit for BT-8 in each syntax (BR-CL-06).
 */
class TaxPointDateCodeTest {

    private static final String CEN =
            "/de/bsnsoft/esj/syntax/packs/xrechnung/3.0.2/2026-10-12/cen/1.3.17/";

    /** The test of BR-CL-06 in the compiled artefact: a list of codes between spaces. */
    private static final Pattern ADMITTED = Pattern.compile(
            "contains\\(' ([0-9 ]+) ', concat\\(' ', normalize-space\\(\\.\\), ' '\\)\\)\\)\\)\""
                    + "\\s*/>\\s*<xsl:otherwise>\\s*<svrl:failed-assert[^>]*>\\s*"
                    + "<xsl:attribute name=\"id\">BR-CL-06<");

    private static Set<String> admitted(String artefact) {
        String text;
        try (InputStream in = TaxPointDateCodeTest.class.getResourceAsStream(CEN + artefact)) {
            assertNotNull(in, artefact);
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Matcher matcher = ADMITTED.matcher(text);
        assertTrue(matcher.find(), "BR-CL-06 in " + artefact);
        return new TreeSet<>(Set.of(matcher.group(1).split(" ")));
    }

    @Test
    void theTableTranslatesExactlyTheCodesTheArtefactsAdmit() {
        Map<String, String> table = TaxPointDateCode.ofStandard();
        assertEquals(admitted("EN16931-UBL-validation.xslt"), new TreeSet<>(table.keySet()));
        assertEquals(admitted("EN16931-CII-validation.xslt"), new TreeSet<>(table.values()));
        table.forEach((standard, syntax) -> {
            assertEquals(syntax, TaxPointDateCode.toSyntax(standard));
            assertEquals(standard, TaxPointDateCode.toStandard(syntax));
        });
        assertEquals("99", TaxPointDateCode.toStandard("99"));
        assertEquals("99", TaxPointDateCode.toSyntax("99"));
    }
}

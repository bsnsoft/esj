package de.bsnsoft.esj.syntax;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.validate.ValidationStatus;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What a rule set that reads a document while it runs is given: a file its component lists,
 * and nothing else.
 *
 * <p>The rule set of the test pack asks for one document and reports a finding where the
 * document does not say what it should. A reference it may not follow must therefore end in
 * a finding as well: a rule set that did not get its code list has checked nothing.
 */
class PackDocumentsTest {

    private static final String PROFILE = ExamplePacks.PROFILE;

    @TempDir
    Path directory;

    @Test
    void readsTheFileBesideIt() throws IOException {
        assertEquals(List.of(), findings("codes.xml"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"unlisted.xml", "absent.xml", "../rules/../../pack.json",
        "http://127.0.0.1:1/codes.xml", "file:///etc/hosts", "jar:file:/x.jar!/codes.xml"})
    void isRefusedEveryOther(String reference) throws IOException {
        List<SyntaxFinding> findings = findings(reference);

        assertEquals(1, findings.size(), findings.toString());
        assertEquals("ARTEFACT-STOPPED", findings.get(0).code(), findings.toString());
        assertTrue(findings.get(0).message().contains("rules/rules.xslt"),
                findings.get(0).message());
    }

    /** Validates the first invoice of the corpus with a rule set asking for one document. */
    private List<SyntaxFinding> findings(String reference) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("rules/rules.xslt", """
                <xsl:stylesheet version="2.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                    xmlns:svrl="http://purl.oclc.org/dsdl/svrl">
                  <xsl:template match="/">
                    <svrl:schematron-output>
                      <xsl:if test="not(document('%s')/codes/code = 'A')">
                        <svrl:failed-assert id="TEST-1" flag="fatal" location="/">
                          <svrl:text>the list was not read</svrl:text>
                        </svrl:failed-assert>
                      </xsl:if>
                    </svrl:schematron-output>
                  </xsl:template>
                </xsl:stylesheet>
                """.formatted(reference));
        files.put("rules/codes.xml", "<codes><code>A</code></codes>");
        files.put("rules/unlisted.xml", "<codes><code>A</code></codes>");
        files.put("LICENSE", "A licence.");
        Path pack = directory.resolve("reading/1.0/2026-12-21");
        for (Map.Entry<String, String> file : files.entrySet()) {
            Path path = pack.resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, file.getValue(), StandardCharsets.UTF_8);
        }
        Files.writeString(pack.resolve("pack.json"), """
                {
                  "format": "esj-validation-pack", "formatVersion": "1",
                  "id": "reading", "version": "1.0", "release": "2026-12-21",
                  "title": "A rule set that reads a document", "retrieved": "2026-12-21",
                  "components": [
                    {
                      "name": "reading-schematron", "role": "schematron-xslt",
                      "appliesTo": { "syntax": ["ubl-invoice"], "profile": ["%s"] },
                      "entry": { "ubl-invoice": "rules/rules.xslt" },
                      "files": ["rules/rules.xslt", "rules/codes.xml"],
                      "license": "Apache-2.0", "licenseFile": "LICENSE",
                      "source": "https://example.test/", "obtainedFrom": "https://example.test/",
                      "unmodified": true
                    }
                  ],
                  "files": [%s]
                }
                """.formatted(PROFILE, files.entrySet().stream()
                        .map(file -> "{ \"path\": \"" + file.getKey() + "\", \"sha256\": \""
                                + PackFetcher.sha256(file.getValue()
                                        .getBytes(StandardCharsets.UTF_8)) + "\" }")
                        .collect(Collectors.joining(", "))), StandardCharsets.UTF_8);

        SyntaxReport report = SyntaxValidator.validate(ExamplePacks.invoice(PROFILE),
                SyntaxOptions.defaults()
                        .withPacks(PackCatalog.withDirectories(List.of(directory))));

        assertEquals("reading/1.0/2026-12-21", report.pack().orElseThrow().directory());
        assertEquals(report.findings().isEmpty() ? ValidationStatus.VALID
                : ValidationStatus.INVALID, report.verdict());
        return report.findings();
    }
}

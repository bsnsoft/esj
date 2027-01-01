package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * {@code esj validate} and {@code esj convert} on an invoice of the profile EXTENDED with a
 * payment term per cash discount: the official artefacts judge the source as before, the
 * native rules judge the document that was read, and the document is written back to CII
 * with the one due date that was settled.
 */
class PaymentTermsVerdictTest {

    private static final String EXTENDED = "conformance/factur-x/extended-sub-lines.xml";

    /** The one payment term of the instance, which the test replaces. */
    private static final String TERMS = "      <ram:SpecifiedTradePaymentTerms>\n"
            + "        <ram:DueDateDateTime>\n"
            + "          <udt:DateTimeString format=\"102\">20270214</udt:DateTimeString>\n"
            + "        </ram:DueDateDateTime>\n"
            + "      </ram:SpecifiedTradePaymentTerms>\n";

    /** Two terms with made-up values: a cash discount within 10 days, then 30 days net. */
    private static final String TWO_TERMS = "      <ram:SpecifiedTradePaymentTerms>\n"
            + "        <ram:Description>10 Tage 2 % Skonto</ram:Description>\n"
            + "        <ram:DueDateDateTime>\n"
            + "          <udt:DateTimeString format=\"102\">20270125</udt:DateTimeString>\n"
            + "        </ram:DueDateDateTime>\n"
            + "        <ram:ApplicableTradePaymentDiscountTerms>\n"
            + "          <ram:CalculationPercent>2.00</ram:CalculationPercent>\n"
            + "        </ram:ApplicableTradePaymentDiscountTerms>\n"
            + "      </ram:SpecifiedTradePaymentTerms>\n"
            + "      <ram:SpecifiedTradePaymentTerms>\n"
            + "        <ram:Description>30 Tage ohne Abzug</ram:Description>\n"
            + "        <ram:DueDateDateTime>\n"
            + "          <udt:DateTimeString format=\"102\">20270214</udt:DateTimeString>\n"
            + "        </ram:DueDateDateTime>\n"
            + "      </ram:SpecifiedTradePaymentTerms>\n";

    @TempDir
    private Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"streaming", "xslt"})
    void theInvoiceStaysValidAndStatesTheDueDateOfTheNetTerm(String importer)
            throws IOException {
        String file = twoTerms();

        Cli.Run run = Cli.run("validate", file, "--importer", importer);

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().endsWith("\nVALID\n"), run.text());
        assertTrue(run.text().contains("EXTENDED CII Schematron:   OK"), run.text());
        assertFalse(run.err().contains("BT-9"), "an information note is no warning: "
                + run.err());
        assertEquals("2027-02-14\n",
                Cli.run("get", file, "/BT-9", "--importer", importer).text());
        assertEquals("10 Tage 2 % Skonto\n30 Tage ohne Abzug\n",
                Cli.run("get", file, "/BT-20", "--importer", importer).text());
    }

    /** The document read from it is judged by the same artefacts once it is written. */
    @ParameterizedTest
    @ValueSource(strings = {"streaming", "xslt"})
    void theDocumentReadFromItIsWrittenBackToValidCii(String importer) throws IOException {
        String esj = directory.resolve("invoice.esj.json").toString();
        Cli.Run converted = Cli.run("convert", twoTerms(), "--importer", importer,
                "--to", "esj", "--out", esj);
        assertEquals(ExitCode.SUCCESS, converted.exitCode(), converted.err());

        Cli.Run run = Cli.run("validate", esj);

        assertEquals(ExitCode.SUCCESS, run.exitCode(), run.text() + run.err());
        assertTrue(run.text().contains("official artefacts over the written CII:"), run.text());
        assertTrue(run.text().contains("EXTENDED CII Schematron:   OK"), run.text());

        String cii = Cli.run("convert", esj, "--to", "cii").text();
        assertEquals(1, cii.split("<ram:SpecifiedTradePaymentTerms>", -1).length - 1, cii);
        assertTrue(cii.contains(">20270214<"), cii);
    }

    private String twoTerms() throws IOException {
        String xml = new String(Fixtures.bytes(EXTENDED), StandardCharsets.UTF_8);
        assertTrue(xml.contains(TERMS));
        Path file = directory.resolve("two-terms.xml");
        Files.writeString(file, xml.replace(TERMS, TWO_TERMS), StandardCharsets.UTF_8);
        return file.toString();
    }
}

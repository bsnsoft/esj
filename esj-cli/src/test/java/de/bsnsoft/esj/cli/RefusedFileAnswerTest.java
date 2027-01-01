package de.bsnsoft.esj.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * What the answer says about a file it cannot judge: an empty one, one in the old format
 * ZUGFeRD 1.0, one in a national format, and XML of another kind. Each gets the JSON of its
 * answer and the badge, as a file without an e-invoice does.
 */
class RefusedFileAnswerTest {

    @TempDir
    private Path directory;

    @ParameterizedTest
    @CsvSource({"empty.xml, ''", "blanks.xml, '  \n\t  \n'"})
    void anEmptyFileIsSaidToBeEmpty(String name, String content) throws IOException {
        String file = Fixtures.write(directory, name, content.getBytes(StandardCharsets.UTF_8));
        Path badge = directory.resolve(name + ".svg");

        Cli.Run run = Cli.run("validate", "--output", "json", "--badge", badge.toString(),
                file);

        assertEquals(ExitCode.INPUT, run.exitCode(), run.err());
        String json = run.text();
        assertTrue(json.contains("\"reason\": \"empty\""), json);
        assertTrue(json.contains("\"dataThere\": false"), json);
        assertTrue(json.contains("\"de\": \"Die Datei ist leer.\""), json);
        assertTrue(json.contains("\"en\": \"The file is empty.\""), json);
        assertTrue(Files.readString(badge).contains("<svg"), "the badge is drawn");
    }

    @Test
    void anXmlFileOfZugferd1NamesTheOldFormat() {
        String file = Fixtures.write(directory, "old.xml", TestPdfs.ZUGFERD_1_INVOICE);

        Cli.Run run = Cli.run("validate", "--output", "json", file);

        assertEquals(ExitCode.INPUT, run.exitCode(), run.err());
        String json = run.text();
        assertTrue(json.contains("\"reason\": \"zugferd-1\""), json);
        assertTrue(json.contains("\"dataThere\": true"), json);
        assertTrue(json.contains("\"de\": \"Die Rechnung hat das alte Format ZUGFeRD 1.0 von"
                + " 2014. Es entspricht nicht EN 16931.\""), json);
        assertTrue(json.contains("\"en\": \"The invoice uses the old format ZUGFeRD 1.0 of"
                + " 2014. It does not meet EN 16931.\""), json);
    }

    @Test
    void aPdfWithZugferd1NamesTheOldFormat() {
        String file = Fixtures.write(directory, "old.pdf", TestPdfs.facturX(TestPdfs.ZUGFERD_1,
                TestPdfs.ZUGFERD_1_INVOICE, "BASIC"));

        String json = Cli.run("validate", "--output", "json", file).text();

        assertTrue(json.contains("\"reason\": \"zugferd-1\""), json);
        assertTrue(json.contains("Die Rechnung hat das alte Format ZUGFeRD 1.0 von 2014."),
                json);
    }

    @ParameterizedTest
    @CsvSource({
        "FatturaPA, FatturaElettronica, http://ivaservizi.agenziaentrate.gov.it/docs/xsd/fatture/v1.2",
        "KSeF FA, Faktura, http://crd.gov.pl/wzor/2023/06/29/12648/",
        "Facturae, Facturae, http://www.facturae.gob.es/formato/Versiones/Facturaev3_2_2.xml"})
    void anInvoiceOfANationalFormatNamesItsFormat(String format, String root, String namespace) {
        String file = Fixtures.write(directory, "national.xml", ("<?xml version=\"1.0\"?>"
                + "<p:" + root + " xmlns:p=\"" + namespace + "\"/>")
                .getBytes(StandardCharsets.UTF_8));

        Cli.Run run = Cli.run("validate", "--output", "json", file);

        assertEquals(ExitCode.INPUT, run.exitCode(), run.err());
        String json = run.text();
        assertTrue(json.contains("\"reason\": \"other-format\""), json);
        assertTrue(json.contains("\"de\": \"Die Rechnung hat das Format " + format
                + ". Es entspricht nicht EN 16931.\""), json);
        assertTrue(json.contains("\"en\": \"The invoice uses the format " + format
                + ". It does not meet EN 16931.\""), json);
    }

    @Test
    void xmlOfAnotherKindIsNoInvoiceOfAFormatTheStandardKnows() {
        String file = Fixtures.write(directory, "order.xml",
                "<?xml version=\"1.0\"?><order xmlns=\"urn:example:order\"/>"
                        .getBytes(StandardCharsets.UTF_8));

        String json = Cli.run("validate", "--output", "json", file).text();

        assertTrue(json.contains("\"reason\": \"other-xml\""), json);
        assertTrue(json.contains("\"de\": \"Die XML-Datei ist keine Rechnung in einem Format,"
                + " das EN 16931 kennt.\""), json);
    }

    @Test
    void bytesOfAnotherKindStayAsTheyWere() {
        String file = Fixtures.write(directory, "note.txt",
                "a note".getBytes(StandardCharsets.UTF_8));

        String json = Cli.run("validate", "--output", "json", file).text();

        assertTrue(json.contains("\"reason\": \"other-kind\""), json);
        assertTrue(json.contains("\"de\": \"Die Datei ist weder ein PDF noch eine"
                + " XML-Rechnung.\""), json);
    }
}

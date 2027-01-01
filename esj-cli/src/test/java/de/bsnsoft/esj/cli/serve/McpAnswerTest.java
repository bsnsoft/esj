package de.bsnsoft.esj.cli.serve;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsnsoft.esj.cli.PageWeightCommandsTest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The answer over the protocol of {@code esj mcp}: a file it refuses, and a file whose page
 * names an account in another country than its data.
 */
class McpAnswerTest {

    @TempDir
    private Path temp;

    @TempDir
    private Path files;

    /** Calls the tool validate on a file over the standard streams and returns the answer. */
    private String validate(Path file) {
        String call = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":"
                + "{\"name\":\"validate\",\"arguments\":{\"path\":" + new String(
                        Jv.of(file.toString()).toBytes(), StandardCharsets.UTF_8) + "}}}\n";
        List<Jv> answers = new ArrayList<>();
        assertEquals(0, Stdio.run(ServeFixture.config(temp, ServeFixture.log()),
                new ByteArrayInputStream(call.getBytes(StandardCharsets.UTF_8)),
                line -> answers.add(Jv.parse(line, Integer.MAX_VALUE))));
        assertEquals(1, answers.size(), answers.toString());
        return new String(answers.get(0).toBytes(), StandardCharsets.UTF_8);
    }

    @Test
    void aFileWithAPasswordIsRefusedWithItsAnswer() throws IOException {
        String answer = validate(PageWeightCommandsTest.locked(files));
        assertTrue(answer.contains("\"isError\":true") || answer.contains("\"isError\": true"),
                answer);
        assertTrue(answer.contains("\"kind\":\"no-invoice\""), answer);
        assertTrue(answer.contains("\"reason\":\"password\""), answer);
        assertTrue(answer.contains("Die PDF-Datei ist mit einem Passwort gesch"), answer);
        assertTrue(answer.contains("The PDF is protected by a password. Ask the supplier for a"
                + " file without one."), answer);
    }

    @Test
    void anAccountAbroadSaysDoNotPayAndAsksTheSupplierNothing() throws IOException {
        String answer = validate(PageWeightCommandsTest.lithuanian(files));
        assertTrue(answer.contains("\"kind\":\"do-not-pay\""), answer);
        assertTrue(answer.contains("Do not pay: check the account"), answer);
        assertTrue(answer.contains("Konto in einem anderen Land"), answer);
        assertTrue(answer.contains("LT12 1000 0111 0100 1000"), answer);
        assertFalse(answer.contains("\"request\""), answer);
    }
}

package de.bsnsoft.esj.render.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * What a layout reads of a document for one line of it: the values below a path, and no
 * others, without looking at the rest of the document.
 *
 * <p>{@link InvoiceLayout#under(SemanticDocument, SemanticPath)} stops at the first value that
 * is not below the path, which is right only while everything below a path follows it without
 * a gap. The test holds it against the plain way of asking every value.
 */
class ValuesUnderPathTest {

    @Test
    void findsWhatAskingEveryValueFindsForEveryPathOfTheExamples() {
        int asked = 0;
        for (String name : Corpus.EXAMPLES) {
            asked += compare(Corpus.example(name));
        }
        for (String name : Corpus.instances()) {
            asked += compare(Corpus.instance(name));
        }
        // Everything above compares lists; this says that there were lists to compare.
        assertEquals(true, asked > 2_000, asked + " paths were asked for");
    }

    /** Line 1 is not the beginning of line 10, and line 10 stands behind line 9. */
    @Test
    void keepsOneLineApartFromTheLinesWhoseNumberBeginsLikeIt() {
        SemanticDocument.Builder builder = SemanticDocument.builder();
        for (int line = 0; line < 120; line++) {
            builder.put("/BG-25/" + line + "/BT-126", String.valueOf(line));
            builder.put("/BG-25/" + line + "/BG-31/BT-153", "item " + line);
        }
        SemanticDocument document = builder.build();

        compare(document);
        assertEquals(List.of(SemanticPath.of("/BG-25/1/BT-126"),
                        SemanticPath.of("/BG-25/1/BG-31/BT-153")),
                InvoiceLayout.under(document, SemanticPath.group("/BG-25/1")));
        assertEquals(List.of(), InvoiceLayout.under(document, SemanticPath.group("/BG-25/120")));
        assertEquals(120, InvoiceLayout.instances(document, SemanticPath.root(), "BG-25").size());
    }

    private static int compare(SemanticDocument document) {
        Set<SemanticPath> prefixes = new LinkedHashSet<>();
        for (SemanticPath path : document.values().keySet()) {
            for (int count = 0; count <= path.segments().size(); count++) {
                prefixes.add(path.prefix(count));
            }
        }
        for (SemanticPath prefix : prefixes) {
            List<SemanticPath> expected = new ArrayList<>();
            for (SemanticPath path : document.values().keySet()) {
                if (path.startsWith(prefix)) {
                    expected.add(path);
                }
            }
            assertEquals(expected, InvoiceLayout.under(document, prefix), prefix.toString());
        }
        return prefixes.size();
    }
}

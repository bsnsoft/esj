package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Text the letter sets small and muted inside a line: the code behind a name.
 *
 * <p>The text of a cell, a label or an address line passes through wrapping and measuring as
 * one string, so the part that is set differently is marked inside it, with two noncharacters
 * no text of a person contains. {@link Fonts.Face#width(String, float)} measures a marked part
 * at the size it is set in and {@link Sheet#show} sets it. A face knows the marks only where
 * the layout asked for them ({@link Fonts#withAsides()}), and {@link #foreign} takes them out
 * of the document first, so a document cannot set its own text aside.
 */
final class Aside {

    /** How large an aside is set, against the line it stands in. */
    static final float SCALE = 0.85f;

    /** Begins an aside. */
    private static final char OPEN = '\uFDD0';

    /** Ends it. */
    private static final char CLOSE = '\uFDD1';

    /** A noncharacter without a meaning here, which a face writes as a question mark. */
    private static final char FOREIGN = '\uFDD2';

    private Aside() {
        throw new AssertionError("no instances");
    }

    /**
     * One piece of a line.
     *
     * @param text  the text, without marks
     * @param aside whether it is set aside
     */
    record Part(String text, boolean aside) {
    }

    /** Returns a text marked as an aside. */
    static String of(String text) {
        return OPEN + text + CLOSE;
    }

    /** Tells whether a character is one of the two marks. */
    static boolean mark(int codePoint) {
        return codePoint == OPEN || codePoint == CLOSE;
    }

    /** Tells whether a text carries an aside. */
    static boolean in(String text) {
        return text.indexOf(OPEN) >= 0 || text.indexOf(CLOSE) >= 0;
    }

    /**
     * Cuts a line into its pieces. A line that was wrapped inside an aside carries one of the
     * two marks, and everything on that side of it is the aside.
     *
     * @param line the line
     * @return the pieces, none of them empty
     */
    static List<Part> parts(String line) {
        List<Part> parts = new ArrayList<>();
        int from = 0;
        boolean aside = line.indexOf(CLOSE) >= 0
                && (line.indexOf(OPEN) < 0 || line.indexOf(CLOSE) < line.indexOf(OPEN));
        for (int i = 0; i <= line.length(); i++) {
            if (i < line.length() && !mark(line.charAt(i))) {
                continue;
            }
            if (i > from) {
                parts.add(new Part(line.substring(from, i), aside));
            }
            if (i < line.length()) {
                aside = line.charAt(i) == OPEN;
            }
            from = i + 1;
        }
        return parts;
    }

    /**
     * Returns a document whose text carries no marks: the document itself where none of its
     * values has one, which is every document outside a test or an attack.
     *
     * @param document the document
     * @return the document to lay out
     */
    static SemanticDocument foreign(SemanticDocument document) {
        boolean marked = false;
        for (SemanticValue value : document.values().values()) {
            if (in(value)) {
                marked = true;
                break;
            }
        }
        if (!marked) {
            return document;
        }
        SemanticDocument.Builder builder = document.toBuilder();
        for (Map.Entry<SemanticPath, SemanticValue> entry : document.values().entrySet()) {
            SemanticValue value = entry.getValue();
            if (in(value)) {
                builder.set(entry.getKey(), new SemanticValue(foreign(value.content()),
                        foreign(value.scheme()), foreign(value.schemeVersion()),
                        foreign(value.mimeCode()), foreign(value.filename())));
            }
        }
        return builder.build();
    }

    private static boolean in(SemanticValue value) {
        return in(value.content()) || component(value.scheme())
                || component(value.schemeVersion()) || component(value.mimeCode())
                || component(value.filename());
    }

    private static boolean component(String text) {
        return text != null && in(text);
    }

    private static String foreign(String text) {
        return text == null ? null : text.replace(OPEN, FOREIGN).replace(CLOSE, FOREIGN);
    }
}

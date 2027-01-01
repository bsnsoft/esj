package de.bsnsoft.esj.pdf;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSObject;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;

/**
 * Counts what a PDF viewer may do with a file beyond showing it: run a script, start a
 * program, send a form, act when the file opens, or follow a link out of the web or to a
 * file.
 *
 * <p>The walk starts at the trailer and takes every object that can be reached from it
 * once, as many as the file may declare and no more; where a file has more, the walk stops
 * and says so, and what it found until then stands. It reads dictionaries and arrays and
 * never decodes a stream, so the text of a script is never read. It does not go into what
 * only draws a page — its resources and contents, the appearance of an annotation, the
 * structure tree, the metadata, the streams of an attachment — because no action is there,
 * and a page may refer to more objects there than a run has memory for.
 *
 * <p>What an invoice carries is not counted: a link with the scheme {@code http},
 * {@code https}, {@code mailto}, {@code tel} or {@code sms}, a link without a scheme that
 * does not point to a file ({@code www.example.org/a}), and an action on opening that only
 * moves within the file: to a page, a view, an article, or by a named step other than the
 * print dialog.
 */
final class ActiveContent {

    /** What the walk counts, in the order a finding names it. */
    enum Kind {
        SCRIPT("script", true),
        LAUNCH("launch action", true),
        SUBMIT("submit action", true),
        ON_OPENING("action on opening", true),
        OTHER_LINK("link with a scheme other than http, https, mailto, tel or sms", false),
        OTHER_FILE("link to another file", false);

        private final String words;
        private final boolean forbidden;

        Kind(String words, boolean forbidden) {
            this.words = words;
            this.forbidden = forbidden;
        }

        /** Tells whether PDF/A, which a hybrid invoice is, forbids this kind. */
        boolean forbidden() {
            return forbidden;
        }

        String words(long count) {
            return count == 1 ? words : plural();
        }

        private String plural() {
            return switch (this) {
                case SCRIPT -> "scripts";
                case LAUNCH -> "launch actions";
                case SUBMIT -> "submit actions";
                case ON_OPENING -> "actions on opening";
                case OTHER_LINK -> "links with a scheme other than http, https, mailto, tel or"
                        + " sms";
                case OTHER_FILE -> "links to another file";
            };
        }
    }

    private static final COSName S = COSName.S;
    private static final COSName JS = COSName.JS;
    private static final COSName JAVA_SCRIPT = COSName.JAVA_SCRIPT;
    private static final COSName LAUNCH = COSName.getPDFName("Launch");
    private static final COSName SUBMIT_FORM = COSName.getPDFName("SubmitForm");
    private static final COSName IMPORT_DATA = COSName.getPDFName("ImportData");
    private static final COSName URI = COSName.URI;
    private static final COSName GO_TO_REMOTE = COSName.getPDFName("GoToR");
    private static final COSName GO_TO_EMBEDDED = COSName.getPDFName("GoToE");
    private static final COSName OPEN_ACTION = COSName.getPDFName("OpenAction");
    private static final COSName ADDITIONAL = COSName.AA;
    private static final COSName OPENED = COSName.O;
    private static final COSName NAMED = COSName.getPDFName("Named");
    private static final COSName PRINT = COSName.getPDFName("Print");

    /** The actions that only move within the file, and do nothing else on opening it. */
    private static final Set<COSName> MOVING = Set.of(COSName.getPDFName("GoTo"),
            COSName.getPDFName("GoTo3DView"), COSName.getPDFName("GoToDp"),
            COSName.getPDFName("Thread"), NAMED);

    /** The schemes of the links an invoice carries. */
    private static final Set<String> PLAIN = Set.of("http", "https", "mailto", "tel", "sms");

    /** The scheme of a link (RFC 3986, 3.1), with the colon. */
    private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");

    /** A link that names a file by a drive letter. */
    private static final Pattern DRIVE = Pattern.compile("^[A-Za-z]:([\\\\/]|$)");

    /** The keys whose objects only draw, describe or carry data, and hold no action. */
    private static final Set<COSName> DRAWING = Set.of(COSName.RESOURCES, COSName.CONTENTS,
            COSName.AP, COSName.MK, COSName.FONT, COSName.XOBJECT, COSName.METADATA,
            COSName.STRUCT_TREE_ROOT, COSName.PARENT_TREE, COSName.getPDFName("Thumb"),
            COSName.PIECE_INFO, COSName.getPDFName("OutputIntents"), COSName.EF);

    private ActiveContent() {
        throw new AssertionError("no instances");
    }

    /**
     * What the walk found.
     *
     * @param found    every kind that was found, with how often; empty where there is none
     * @param complete whether every object was looked through, and not only as many as the
     *                 walk takes
     */
    record Result(Map<Kind, Long> found, boolean complete) {

        /** Tells whether a kind PDF/A forbids was found. */
        boolean forbidden() {
            return found.keySet().stream().anyMatch(Kind::forbidden);
        }
    }

    /**
     * Counts the active content of a document.
     *
     * @param document   the document
     * @param maxObjects the most objects the walk takes; at that number it stops
     * @return what was found, and whether every object was looked through
     */
    static Result count(PDDocument document, long maxObjects) {
        Map<Kind, Long> found = new EnumMap<>(Kind.class);
        COSDictionary trailer = document.getDocument().getTrailer();
        if (trailer == null) {
            return new Result(found, true);
        }
        COSDictionary catalog = trailer.getCOSDictionary(COSName.ROOT);
        if (catalog != null) {
            onOpening(catalog.getDictionaryObject(OPEN_ACTION), found);
        }
        Set<COSBase> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<COSBase> pending = new ArrayDeque<>();
        pending.push(trailer);
        seen.add(trailer);
        boolean complete = true;
        while (!pending.isEmpty() && complete) {
            COSBase next = pending.pop();
            if (next instanceof COSDictionary dictionary) {
                look(dictionary, found);
                for (Map.Entry<COSName, COSBase> entry : dictionary.entrySet()) {
                    if (!DRAWING.contains(entry.getKey())
                            && !follow(entry.getValue(), seen, pending, maxObjects)) {
                        complete = false;
                        break;
                    }
                }
            } else if (next instanceof COSArray array) {
                for (int i = 0; i < array.size(); i++) {
                    if (!follow(array.get(i), seen, pending, maxObjects)) {
                        complete = false;
                        break;
                    }
                }
            }
        }
        return new Result(found, complete);
    }

    /**
     * Puts an object on the list of those to look at, once.
     *
     * @return whether the walk may go on: false where the object is one more than it takes
     */
    private static boolean follow(COSBase value, Set<COSBase> seen, Deque<COSBase> pending,
                                  long maxObjects) {
        COSBase object = value instanceof COSObject reference ? reference.getObject() : value;
        if (!(object instanceof COSDictionary) && !(object instanceof COSArray)) {
            return true;
        }
        if (!seen.contains(object)) {
            if (seen.size() >= maxObjects) {
                return false;
            }
            seen.add(object);
            pending.push(object);
        }
        return true;
    }

    /** Counts what one dictionary is, where it is an action or holds one on opening. */
    private static void look(COSDictionary dictionary, Map<Kind, Long> found) {
        COSName type = dictionary.getCOSName(S);
        // A rendition action may carry a script of its own beside what it plays.
        if (JAVA_SCRIPT.equals(type) || dictionary.containsKey(JS)) {
            add(found, Kind.SCRIPT);
        } else if (LAUNCH.equals(type)) {
            add(found, Kind.LAUNCH);
        } else if (SUBMIT_FORM.equals(type)) {
            add(found, Kind.SUBMIT);
        } else if (GO_TO_REMOTE.equals(type) || GO_TO_EMBEDDED.equals(type)
                || IMPORT_DATA.equals(type)) {
            add(found, Kind.OTHER_FILE);
        } else if (URI.equals(type)) {
            Kind kind = link(dictionary.getDictionaryObject(URI));
            if (kind != null) {
                add(found, kind);
            }
        }
        // A page that acts when it is shown: the first page acts when the file opens.
        if (COSName.PAGE.equals(dictionary.getCOSName(COSName.TYPE))
                && dictionary.getDictionaryObject(ADDITIONAL) instanceof COSDictionary acts) {
            onOpening(acts.getDictionaryObject(OPENED), found);
        }
    }

    /**
     * Counts an action on opening, unless it only moves within the file. A destination is a
     * place to show and no action at all. Of the named steps, the print dialog counts.
     */
    private static void onOpening(COSBase action, Map<Kind, Long> found) {
        if (!(action instanceof COSDictionary dictionary)) {
            return;
        }
        COSName type = dictionary.getCOSName(S);
        if (type == null) {
            // Without a type it is no action, and a viewer has nothing to run.
            return;
        }
        boolean moves = MOVING.contains(type)
                && !(NAMED.equals(type) && PRINT.equals(dictionary.getCOSName(COSName.N)));
        if (!moves) {
            add(found, Kind.ON_OPENING);
        }
    }

    /**
     * Tells what a link is: nothing to count where an invoice carries it (to the web, to
     * mail, to a telephone, or without a scheme to something that is not a file), a link to
     * another file where it names a path or a drive, and another link otherwise.
     *
     * @return the kind, or null where the link is not counted
     */
    static Kind link(COSBase uri) {
        return uri instanceof COSString text ? link(text.getString()) : Kind.OTHER_LINK;
    }

    static Kind link(String uri) {
        String value = uri.strip();
        if (DRIVE.matcher(value).find()) {
            return Kind.OTHER_FILE;
        }
        var scheme = SCHEME.matcher(value);
        if (scheme.find()) {
            String name = scheme.group().substring(0, scheme.group().length() - 1);
            return PLAIN.contains(name.toLowerCase(Locale.ROOT)) ? null : Kind.OTHER_LINK;
        }
        boolean file = value.startsWith("/") || value.startsWith("\\") || value.startsWith("./")
                || value.startsWith("../") || value.startsWith(".\\")
                || value.startsWith("..\\");
        return file ? Kind.OTHER_FILE : null;
    }

    private static void add(Map<Kind, Long> found, Kind kind) {
        found.merge(kind, 1L, Long::sum);
    }

    /**
     * Returns what was found in words: every kind with its count, in a fixed order.
     *
     * @param found what {@link #count(PDDocument, long)} found, not empty
     * @return the words, such as {@code 2 scripts, 1 launch action}
     */
    static String describe(Map<Kind, Long> found) {
        StringBuilder words = new StringBuilder();
        for (Map.Entry<Kind, Long> entry : found.entrySet()) {
            if (!words.isEmpty()) {
                words.append(", ");
            }
            words.append(entry.getValue()).append(' ')
                    .append(entry.getKey().words(entry.getValue()));
        }
        return words.toString();
    }
}

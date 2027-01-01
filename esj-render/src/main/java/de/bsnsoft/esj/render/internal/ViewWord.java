package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.render.RenderLanguage;
import java.util.List;
import java.util.Locale;

/**
 * The words of the page {@code esj view} writes that are its own, written for the person
 * who opens an invoice.
 *
 * <p>A label names a thing; a sentence is there only where the reader has something to do,
 * and then it says what. Nothing here explains what the tool did. The page takes the words
 * of the report and of the letter wherever it says what they say — the heading of the
 * report, the name of a credit note's amount — from {@link ReportWord} and {@link Word}.
 *
 * <p>The verdict words are the page's own. The report writes the verdict in the spelling
 * every form of a run uses for it, in both languages, because a pipeline branches on it; a
 * page is read by a person, who reads the verdict in their own language.
 */
enum ViewWord {

    /** The tab of the received PDF. */
    TAB_PDF("PDF", "PDF"),

    /** The tab of the letter rendered from the data. */
    TAB_INVOICE("Invoice", "Rechnung"),

    /** The tab of the KoSIT visualization. */
    TAB_KOSIT("KoSIT", "KoSIT"),

    /** A link of the PDF tab: the clean copy, where the tab shows the marked copy. */
    WITHOUT_MARKS("Without marks", "Ohne Markierungen"),

    /** In the place of that link: why the PDF beside the list carries no marks. */
    NOT_MARKED("The places could not be marked in this PDF.",
            "Die Fundstellen ließen sich in diesem PDF nicht markieren."),

    /** The title of the marked copy, which a browser shows over it. */
    MARKED_TITLE("Marked copy, not the invoice", "Markierte Kopie, nicht die Rechnung"),

    /** The title of the copy without marks, which a browser shows over it. */
    COPY_TITLE("Copy of the pages, not the invoice", "Kopie der Seiten, nicht die Rechnung"),

    /**
     * The link to the PDF as it was received. A browser downloads it, or where it does not
     * honour the request for a page opened from the disk, opens it in a tab of its own.
     */
    RECEIVED_FILE("Received file, unchanged", "Erhaltene Datei, unverändert"),

    /** Under the PDF where the copy leaves out values the viewer would draw. */
    VALUES_NOT_DRAWN("Form fields whose value only a PDF viewer would draw are empty here.",
            "Formularfelder, deren Wert erst ein PDF-Programm zeichnen würde, sind hier leer."),

    /** In the place of the PDF where no copy of its pages could be made. */
    NO_COPY("The pages of this PDF cannot be shown here.",
            "Die Seiten dieses PDFs lassen sich hier nicht anzeigen."),

    /** An account on the pages that is not the one of the invoice data. */
    OTHER_ACCOUNT("The PDF names another account.", "Im PDF steht ein anderes Konto."),

    /** Values that are not on the pages. One argument: their names. */
    NOT_ON_PAGE("Not in the PDF: %1$s.", "Nicht im PDF: %1$s."),

    /** What nobody could look for on the pages. One argument: its names, and why. */
    OPEN("Not compared with the PDF: %1$s.", "Nicht mit dem PDF verglichen: %1$s."),

    /**
     * Why a verdict is open with findings above it: the invoice names an extension this
     * build has no rules for. One argument: how many findings against the core model do not
     * decide.
     */
    EXTENSION_OPEN("This program has no rules for the extension this invoice names, so the"
            + " verdict is open. Findings against the core model that do not decide: %1$s.",
            "Für die Erweiterung, die diese Rechnung nennt, hat dieses Programm keine Regeln,"
            + " deshalb bleibt das Urteil offen. Befunde gegen das Kernmodell, die nicht"
            + " entscheiden: %1$s."),

    /**
     * Why a verdict is open with findings above it: the invoice names an edition of EN 16931
     * this build has no rules for. One argument: how many findings against the edition of 2017
     * do not decide.
     */
    EDITION_OPEN("This program has no rules for the edition of EN 16931 this invoice names, so"
            + " the verdict is open. Findings against the edition of 2017 that do not decide:"
            + " %1$s.",
            "Für die Ausgabe der EN 16931, die diese Rechnung nennt, hat dieses Programm keine"
            + " Regeln, deshalb bleibt das Urteil offen. Befunde gegen die Ausgabe 2017, die"
            + " nicht entscheiden: %1$s."),

    /** What stands after the first names of a list that is longer. One argument: how many. */
    AND_MORE(" and %1$s more", " und %1$s weitere"),

    /** The one quiet line over the letter. */
    CAPTION_INVOICE("Rendered from the invoice data", "Aus den Rechnungsdaten erzeugt"),

    /** The one quiet line over a KoSIT visualization that does not show every value. */
    KOSIT_INCOMPLETE("This view does not show every detail of the invoice.",
            "Diese Ansicht zeigt nicht alle Angaben der Rechnung."),

    /** The one link of the report tab. */
    SAVE_PDF("Save as PDF", "Als PDF speichern"),

    /** The folder the page and its files are in, before its path. */
    FOLDER("Folder:", "Ablage:"),

    /** The number of an invoice. */
    NUMBER("Invoice number", "Rechnungsnummer"),

    /** The date of an invoice. */
    DATE("Invoice date", "Rechnungsdatum"),

    /** The amount an invoice closes with. */
    DUE("Amount due", "Fälliger Betrag"),

    /** The verdict of an invoice that passed every check. */
    VALID("VALID", "GÜLTIG"),

    /** The verdict of an invoice that failed one. */
    INVALID("INVALID", "UNGÜLTIG"),

    /** The verdict where a check that belongs to the verdict did not run. */
    UNDECIDED("UNDECIDED", "NICHT ENTSCHIEDEN"),

    /** The verdict where nothing was checked. */
    NOT_CHECKED("NOT CHECKED", "NICHT GEPRÜFT"),

    /** The verdict of a subject a limit stopped before it was judged. */
    NO_VERDICT("NO VERDICT", "KEIN ERGEBNIS"),

    /** The headline of a page whose run met a bound before it could answer. */
    NO_RESULT("No result", "Kein Ergebnis"),

    /** No finding at all. */
    NO_FINDINGS("No findings", "Keine Befunde"),

    /** One error. */
    ERROR("%1$s error", "%1$s Fehler"),

    /** Several errors. */
    ERRORS("%1$s errors", "%1$s Fehler"),

    /** One warning. */
    WARNING("%1$s warning", "%1$s Warnung"),

    /** Several warnings. */
    WARNINGS("%1$s warnings", "%1$s Warnungen"),

    /** One note. */
    NOTE("%1$s note", "%1$s Hinweis"),

    /** Several notes. */
    NOTES("%1$s notes", "%1$s Hinweise"),

    /** An invoice that a domain signed and nobody changed since. */
    SIGNATURE_SIGNED("Signed by %1$s, unchanged", "Signiert von %1$s, unverändert"),

    /** What to do about it: a forger can sign as well, with a domain of his own. */
    SIGNATURE_SIGNED_ASK("Compare the domain with the one you know this sender by.",
            "Vergleichen Sie die Domain mit der, die Sie von diesem Absender kennen."),

    /** The domain of the seller's e-mail address, where it did not sign. */
    SIGNATURE_SELLER("The seller's e-mail address in the invoice belongs to %1$s.",
            "Die E-Mail-Adresse des Verkäufers in der Rechnung gehört zu %1$s."),

    /** An invoice that names no such address. */
    SIGNATURE_SELLER_NONE("The invoice names no e-mail address of the seller.",
            "Die Rechnung nennt keine E-Mail-Adresse des Verkäufers."),

    /** What of a signed PDF the signature is about. */
    SIGNATURE_PAGES("The signature covers the invoice data, not the pages of the PDF. Pay by"
            + " the invoice data.",
            "Die Signatur schützt die Rechnungsdaten, nicht die Seiten des PDF. Zahlen Sie"
                    + " nach den Rechnungsdaten."),

    /** A file that was changed after it was signed, or whose signature was. */
    SIGNATURE_BROKEN("The signature does not fit this file.",
            "Die Signatur passt nicht zu dieser Datei."),

    /** A signature whose key the domain does not publish. */
    SIGNATURE_KEY_UNKNOWN("Signed with a key that %1$s has not published.",
            "Signiert mit einem Schlüssel, den %1$s nicht veröffentlicht hat."),

    /** A signature whose key was withdrawn or did not count on that day. */
    SIGNATURE_KEY_NOT_VALID("Signed with a key that is not valid for %1$s.",
            "Signiert mit einem Schlüssel, der für %1$s nicht gilt."),

    /** An invoice without the signature its seller's domain promises. */
    SIGNATURE_MISSING("Not signed, although %1$s signs every invoice.",
            "Nicht signiert, obwohl %1$s alle Rechnungen signiert."),

    /** The same, where somebody else signed it. */
    SIGNATURE_BY_ANOTHER("Signed by %1$s, not by %2$s.", "Signiert von %1$s, nicht von %2$s."),

    /** What to do about each of these. */
    SIGNATURE_DOUBT_ASK("Ask the sender before you pay, but not at an address or number from"
            + " this invoice.",
            "Fragen Sie vor der Zahlung beim Absender nach, aber nicht unter einer Adresse oder"
                    + " Nummer aus dieser Rechnung."),

    /** An invoice without a signature, which nothing says it should have. */
    SIGNATURE_UNSIGNED("Not signed", "Nicht signiert"),

    /** A signature that was not checked, because the DNS did not answer. */
    SIGNATURE_NO_ANSWER("Signature not checked: no answer from the DNS",
            "Signatur nicht geprüft: keine Antwort vom DNS"),

    /** What to do about it. */
    SIGNATURE_NO_ANSWER_ASK("Open the invoice again before you pay. If this stays so, ask the"
            + " sender, but not at an address or number from this invoice.",
            "Öffnen Sie die Rechnung vor der Zahlung noch einmal. Bleibt es dabei, fragen Sie"
                    + " beim Absender nach, aber nicht unter einer Adresse oder Nummer aus dieser"
                    + " Rechnung."),

    /** An address of the seller a person may read and this program could not. */
    SIGNATURE_ADDRESS("Signature not checked: the seller's e-mail address cannot be read",
            "Signatur nicht geprüft: Die E-Mail-Adresse des Verkäufers ist nicht lesbar"),

    /** A signature that was not checked for another reason, which the report names. */
    SIGNATURE_NOT_CHECKED("Signature not checked", "Signatur nicht geprüft"),

    /** A PDF without an electronic invoice. */
    NO_INVOICE("This PDF contains no e-invoice.", "Dieses PDF enthält keine E-Rechnung."),

    /** What to do about it. */
    NO_INVOICE_ASK("Ask the sender for the e-invoice.",
            "Bitten Sie den Absender um die E-Rechnung."),

    /** A PDF whose attachments could not be told apart. */
    NOT_ESTABLISHED("Whether this PDF contains an e-invoice cannot be determined.",
            "Ob dieses PDF eine E-Rechnung enthält, lässt sich nicht feststellen."),

    /** What to do about it. */
    NOT_ESTABLISHED_ASK("Ask the sender for the e-invoice as an XML file.",
            "Bitten Sie den Absender um die E-Rechnung als XML-Datei."),

    /** A PDF with several attachments that could each be the invoice. */
    SEVERAL("This PDF contains more than one possible e-invoice.",
            "Dieses PDF enthält mehrere mögliche E-Rechnungen."),

    /** What to do about it. */
    SEVERAL_ASK("Ask the sender which one applies.", "Fragen Sie den Absender, welche gilt."),

    /** The last entry of the control above the sheet: what else there is to know. */
    DETAILS("Details", "Details"),

    /** The heading over the small differences and the notes, in the details. */
    SECTION_NOTES("Small differences and notes", "Kleine Unterschiede und Hinweise"),

    /** The heading over what was checked, in the details. */
    SECTION_CHECKED("Checked", "Geprüft"),

    /** The heading over what no check of a file answers, in the details. */
    SECTION_NOT_CHECKED("Not checked", "Nicht geprüft"),

    /** The heading over the attachments that could each be the invoice. */
    SECTION_CANDIDATES("Attachments", "Anhänge"),

    /** The heading over the files beside the page. */
    SECTION_FILES("Files", "Dateien"),

    /** The folded technical report at the end of the details. */
    TECHNICAL("Technical validation report", "Technischer Prüfbericht"),

    /** The seller, in the details. */
    SELLER("Seller", "Verkäufer"),

    /** The buyer, in the details. */
    BUYER("Buyer", "Käufer"),

    /** The document type, where it is not a plain invoice. */
    TYPE("Type", "Art"),

    /** The points of a card that stand folded under the first three. One argument: how many. */
    MORE("%1$s more", "%1$s weitere"),

    /** The link to the copy of the pages without marks. */
    COPY_LINK("Copy of the PDF without marks", "Kopie des PDF ohne Markierungen"),

    /** The link to the report as a PDF. */
    REPORT_PDF("Validation report as PDF", "Prüfbericht als PDF"),

    /** The first column of the values found in the PDF. */
    COLUMN_WHAT("What", "Angabe"),

    /** The second column of the values found in the PDF. */
    COLUMN_VALUE("Value", "Wert"),

    /** The third column of the values found in the PDF. */
    COLUMN_PAGE("Page", "Seite"),

    /** A column of the table of candidates. */
    COLUMN_POSITION("No.", "Nr."),

    /** A column of the table of candidates. */
    COLUMN_NAME("File name", "Dateiname"),

    /** A column of the table of candidates. */
    COLUMN_CONTENT("Content", "Inhalt"),

    /** A column of the table of candidates. */
    COLUMN_SIZE("Size", "Größe"),

    /** A column of the table of candidates. */
    COLUMN_RELATIONSHIP("Relationship", "Beziehung"),

    /** A column of the table of candidates. */
    COLUMN_OPEN_WITH("Open with", "Öffnen mit"),

    /** What a candidate holds. */
    KIND_CII("CII invoice", "CII-Rechnung"),

    /** What a candidate holds. */
    KIND_UBL_INVOICE("UBL invoice", "UBL-Rechnung"),

    /** What a candidate holds. */
    KIND_UBL_CREDIT_NOTE("UBL credit note", "UBL-Gutschrift"),

    /** What a candidate holds. */
    KIND_UNDETERMINED("unknown", "unbekannt"),

    /** What a candidate holds. */
    KIND_UNREADABLE("unreadable", "nicht lesbar"),

    /** A cell of the table of candidates with nothing in it. */
    ABSENT("–", "–"),

    /** An invoice in ZUGFeRD 1.0. */
    UNSUPPORTED("The e-invoice is in ZUGFeRD 1.0, which does not conform to EN 16931.",
            "Die E-Rechnung hat das Format ZUGFeRD 1.0, das nicht der EN 16931 entspricht."),

    /** What to do about it. */
    UNSUPPORTED_ASK("Ask the sender for an EN 16931 e-invoice.",
            "Bitten Sie den Absender um eine E-Rechnung nach EN 16931."),

    /** An encrypted PDF. */
    ENCRYPTED("This PDF is encrypted.", "Dieses PDF ist verschlüsselt."),

    /** What to do about it. */
    ENCRYPTED_ASK("Ask the sender for an unencrypted copy.",
            "Bitten Sie den Absender um eine unverschlüsselte Fassung."),

    /** A file that could not be read as an invoice. */
    NOT_READ("This file is not a readable e-invoice.",
            "Diese Datei ist keine lesbare E-Rechnung."),

    /** What to do about it. */
    NOT_READ_ASK("Ask the sender to send the e-invoice again.",
            "Bitten Sie den Absender, die E-Rechnung erneut zu senden."),

    /** A file larger than a check allows. */
    LIMIT_SIZE_CHECK("The file is larger than this check allows.",
            "Die Datei ist größer, als diese Prüfung zulässt."),

    /** A file larger than a view allows. */
    LIMIT_SIZE_VIEW("The file is larger than this view allows.",
            "Die Datei ist größer, als diese Ansicht zulässt."),

    /** A check that took longer than allowed. */
    LIMIT_TIME_CHECK("The check took longer than allowed.",
            "Die Prüfung hat länger gedauert, als zulässig ist."),

    /** A view that took longer than allowed. */
    LIMIT_TIME_VIEW("Preparing the view took longer than allowed.",
            "Die Ansicht hat länger gedauert, als zulässig ist."),

    /** A letter of more pages than allowed. */
    LIMIT_PAGES("The invoice runs to more pages than this view allows.",
            "Die Rechnung hat mehr Seiten, als diese Ansicht zulässt."),

    /** An invoice that cannot be shown as a letter. */
    NOT_RENDERED("This invoice cannot be shown here.",
            "Diese Rechnung lässt sich hier nicht darstellen.");

    private final String english;
    private final String german;

    ViewWord(String english, String german) {
        this.english = english;
        this.german = german;
    }

    /**
     * Returns this word in a language.
     *
     * @param language the language of the page
     * @return the word
     */
    String in(RenderLanguage language) {
        return language == RenderLanguage.GERMAN ? german : english;
    }

    /**
     * Returns this word in a language, with what the run said filled into it, placed as it
     * stands and in no locale of the machine.
     *
     * @param language  the language of the page
     * @param arguments what the sentence says about, in the order it takes them
     * @return the sentence
     */
    String in(RenderLanguage language, List<String> arguments) {
        return arguments.isEmpty() ? in(language)
                : String.format(Locale.ROOT, in(language), arguments.toArray());
    }
}

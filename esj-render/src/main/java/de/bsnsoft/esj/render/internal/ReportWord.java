package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.internal.report.Phrase;
import de.bsnsoft.esj.render.RenderLanguage;
import java.util.List;
import java.util.Locale;

/**
 * The words of a validation report that are this module's and not the run's.
 *
 * <p>Both forms of the report write the same words, so they are written once here rather
 * than twice in two layouts. What is <em>not</em> here is anything a run produced: a
 * verdict, a rule identifier, a message of an artefact, a pack name and the label a pack
 * gives one of its components travel in the
 * {@link de.bsnsoft.esj.internal.report.ValidationOutcome} as
 * {@link de.bsnsoft.esj.internal.report.Text.Words} and are printed as they stand. A
 * report that translated a finding of a rule set would be rewording somebody else's rule,
 * and a report that translated the verdict would give a pipeline a second spelling of a
 * word it branches on.
 *
 * <p>What a run writes in this project's own words — the label of a check row it invented,
 * the reason a layer did not run, the line under the verdict — is a
 * {@link de.bsnsoft.esj.internal.report.Text.Phrased} text, and {@link #of(Phrase)}
 * is where each of those sentences is written in every language this module knows. A
 * report half in one language and half in another is the thing that split keeps out.
 *
 * <p>{@link Word} is the neighbouring enum and belongs to the invoice layout; a heading of
 * the report is not a heading of an invoice, so the two lists stay apart.
 */
enum ReportWord {

    /** The title of the whole page. */
    TITLE("Validation report", "Prüfbericht"),

    /** The label of the verdict. */
    VERDICT("Verdict", "Urteil"),

    /** The points of an answer behind the first three. One argument: how many. */
    MORE_POINTS("%1$s more points", "%1$s weitere Punkte"),

    /** The heading of the remarks of an answer, which weigh nothing for it. */
    REMARKS("Small differences", "Kleine Unterschiede"),

    /**
     * The line under the verdict that says which question it answers: conformance with the
     * standard and the official artefacts, which the German VAT classification of an invoice
     * is not (BMF letter of 15 October 2026, paragraphs 22 and 23).
     */
    SCOPE("Technical conformance with EN 16931; the German VAT classification (BMF letter of"
            + " 15 October 2026) is a separate question.",
            "Technische Prüfung nach EN 16931; die umsatzsteuerliche Einordnung (BMF-Schreiben"
                    + " vom 15.10.2026, Rn. 22 f.) ist davon getrennt."),

    /** The heading over what was judged. */
    IDENTITY("Identity", "Identität"),

    /** The input as the caller named it. */
    INPUT("Input", "Eingabe"),

    /** The syntax the bytes turned out to be. */
    SYNTAX("Detected syntax", "Erkannte Syntax"),

    /** The reader that built the semantic document the digests are of. */
    READER("Reader", "Leser"),

    /** The edition of the semantic model the document names, the paths being relative to it. */
    SEMANTIC_MODEL("Semantic model", "Semantisches Modell"),

    /** The specification the document names, or the conformance level of a container. */
    PROFILE("Profile", "Profil"),

    /** The digest of the bytes that were handed over. */
    INPUT_DIGEST("SHA-256 of the input", "SHA-256 der Eingabe"),

    /** The semantic digest of the document (specification, section 8.2). */
    SEMANTIC_DIGEST("Semantic digest", "Semantischer Digest"),

    /** The document digest (specification, section 8.3). */
    DOCUMENT_DIGEST("Document digest", "Dokument-Digest"),

    /** The digest the document records for the source it was imported from. */
    SOURCE_DIGEST("SHA-256 of the source", "SHA-256 der Quelle"),

    /** The rule material that was executed. */
    PACKS("Packs", "Pakete"),

    /** What produced the report. */
    TOOL("Tool", "Werkzeug"),

    /** The moment the caller passed, printed as given. */
    TIME("Time", "Zeitpunkt"),

    /** The verdict about the file an invoice was carried in. */
    SUBJECT_CONTAINER("Container", "Container"),

    /** The verdict about the invoice inside it. */
    SUBJECT_INVOICE("Invoice", "Rechnung"),

    /** The heading over the check table. */
    CHECKS("Checks", "Prüfungen"),

    /** The block of the file an invoice was carried in. */
    BLOCK_CONTAINER("Container", "Container"),

    /** The block of the official artefacts of the profile. */
    BLOCK_SYNTAX("Syntax", "Syntax"),

    /** The block of the structural layers and the business rules. */
    BLOCK_SEMANTIC("Semantic", "Semantik"),

    /** The block of the domain signature. */
    BLOCK_SIGNATURE("Domain signature", "Domain-Signatur"),

    /** A row that ran and found nothing. */
    STATUS_OK("OK", "OK"),

    /** A row that did not run. */
    STATUS_SKIPPED("skipped", "übersprungen"),

    /** A row that had nothing to run on. */
    STATUS_NOT_APPLICABLE("not applicable", "nicht anwendbar"),

    /** A row that ran over less than it was asked about. */
    STATUS_NO_VERDICT("no verdict", "kein Urteil"),

    /** A row that checked nothing and reports what the document declares. */
    STATUS_DECLARED("declared", "deklariert"),

    /** One finding that decides the verdict. */
    ERROR("error", "Fehler"),

    /** Several of them. */
    ERRORS("errors", "Fehler"),

    /** One finding that does not decide the verdict. */
    WARNING("warning", "Warnung"),

    /** Several of them. */
    WARNINGS("warnings", "Warnungen"),

    /** What the line of a re-levelled finding says about the level the artefact wrote. */
    FLAGGED("flagged %1$s by the artefact", "vom Artefakt als %1$s markiert"),

    /**
     * What the line of a native finding says where the specification of the document gave
     * the rule another level than the standard it comes from does.
     */
    LEVELLED("%1$s by the standard, levelled by the profile %2$s",
            "%1$s nach der Norm, vom Profil %2$s eingestuft"),

    /**
     * What the line of a native finding says where the invoice names an extension this
     * build has no rules for, so that the level of the standard does not decide.
     */
    BY_THE_STANDARD("%1$s by the standard", "%1$s nach der Norm"),

    /**
     * What the line of a structural finding says where the official check accepted the XML
     * and the finding therefore decides nothing about the invoice.
     */
    IN_AN_ESJ_DOCUMENT("%1$s in an ESJ document", "%1$s in einem ESJ-Dokument"),

    /** The heading over the findings. */
    FINDINGS("Findings", "Befunde"),

    /** What stands where no engine found anything. */
    NOTHING_FOUND("Nothing was found.", "Nichts gefunden."),

    /** The heading over the technical part of a PDF report, on a page of its own. */
    APPENDIX("Technical appendix", "Technischer Anhang"),

    /** The heading over the comparison of the invoice with the values in its PDF. */
    PAGES("Found in the PDF", "Im PDF gefunden"),

    /** What the comparison is about, and that the verdict does not depend on it. */
    PAGES_SCOPE("Do the figures of the e-invoice stand in the text of the PDF pages? The"
            + " verdict does not depend on it.",
            "Stehen die Angaben der E-Rechnung im Text der PDF-Seiten? Das Urteil hängt davon"
                    + " nicht ab."),

    /** The label of the line that names the values missing on the pages, under the verdict. */
    PAGES_MISMATCH("Not in the PDF", "Nicht im PDF"),

    /** The label of the line that says what was not compared with the pages, and why. */
    PAGES_OPEN("Not compared with the PDF", "Nicht mit dem PDF verglichen"),

    /** The column of the values that were looked for. */
    PAGES_VALUE("Value", "Angabe"),

    /** The column of what became of each. */
    PAGES_RESULT("Result", "Ergebnis"),

    /** The column of the pages a value is on. */
    PAGES_PAGE("Page", "Seite"),

    /** A value that is on a page. */
    PAGES_FOUND("found", "gefunden"),

    /**
     * A due date that is on a page as a payment period. One argument: the number of days.
     */
    PAGES_FOUND_DAYS("found as %1$s days from the invoice date",
            "gefunden als %1$s Tage ab Rechnungsdatum"),

    /** A value that is on none. */
    PAGES_MISSING("not in the PDF", "nicht im PDF"),

    /** The account the pages name instead. One argument: the IBAN. */
    PAGES_OTHER_IBAN("not in the PDF, which names another account: %1$s",
            "nicht im PDF, dort steht ein anderes Konto: %1$s"),

    /** Several of them. One argument: the IBANs. */
    PAGES_OTHER_IBANS("not in the PDF, which names other accounts: %1$s",
            "nicht im PDF, dort stehen andere Konten: %1$s"),

    /**
     * What the page names in the place of a value that is not on it. One argument: the
     * values, as the layouts of an invoice write them.
     */
    PAGES_ON_PAGE("In the PDF: %1$s", "Im PDF: %1$s"),

    /** Other accounts beside the one of the invoice. One argument: the IBANs. */
    PAGES_ALSO("also in the PDF: %1$s", "außerdem im PDF: %1$s"),

    /** A value, or all of them, that could not be compared. One argument: why. */
    PAGES_NOT_COMPARED("not compared: %1$s", "nicht verglichen: %1$s"),

    /** The page a value is on, where the line has no column for it. */
    PAGES_ON("page %1$s", "Seite %1$s"),

    /** Several of them. */
    PAGES_ON_SEVERAL("pages %1$s", "Seiten %1$s"),

    /** An account the invoice is paid to. */
    PAGES_IBAN("IBAN", "IBAN"),

    /** The number of an invoice. */
    PAGES_NUMBER("Invoice number", "Rechnungsnummer"),

    /** The date of an invoice. */
    PAGES_DATE("Invoice date", "Rechnungsdatum"),

    /** The total without VAT. */
    PAGES_NET("Total without VAT", "Gesamtbetrag netto"),

    /** The total with VAT. */
    PAGES_GROSS("Total with VAT", "Gesamtbetrag brutto"),

    /** The amount due. */
    PAGES_DUE("Amount due", "Fälliger Betrag"),

    /** The VAT of the whole invoice. */
    PAGES_VAT_TOTAL("VAT in total", "Umsatzsteuer gesamt"),

    /** The VAT of one rate. */
    PAGES_VAT("VAT", "Umsatzsteuer"),

    /** A VAT rate. */
    PAGES_RATE("VAT rate", "Steuersatz"),

    /** The date of the delivery. */
    PAGES_DELIVERY("Delivery date", "Lieferdatum"),

    /** The first day of the invoicing period. */
    PAGES_PERIOD_START("Invoicing period from", "Leistungszeitraum von"),

    /** The last day of the invoicing period. */
    PAGES_PERIOD_END("Invoicing period to", "Leistungszeitraum bis"),

    /** The due date. */
    PAGES_DUE_DATE("Due date", "Fälligkeitsdatum"),

    /** Why: a scan, or an empty page. */
    PAGES_NO_TEXT("a page carries no text", "eine Seite enthält keinen Text"),

    /** Why: fonts that do not name their characters. */
    PAGES_UNREADABLE("the text of the PDF cannot be read out",
            "der Text des PDFs lässt sich nicht auslesen"),

    /** Why: a bound. */
    PAGES_BOUND("the file holds more than this check reads",
            "die Datei enthält mehr, als diese Prüfung liest"),

    /** Why: a damaged file. */
    PAGES_FAILED("the pages cannot be read", "die Seiten lassen sich nicht lesen"),

    /** Why: an invoice without any of the values. */
    PAGES_NO_VALUES("the e-invoice states none of these values",
            "die E-Rechnung nennt keine dieser Angaben"),

    /** Why: an account that is no IBAN. */
    PAGES_NOT_AN_IBAN("the account number is not an IBAN",
            "die Kontonummer ist keine IBAN"),

    /** Why: an amount or a date that is none. */
    PAGES_NOT_A_VALUE("the e-invoice states no such value",
            "die E-Rechnung nennt dafür keinen gültigen Wert"),

    /** Why: a rate in a column of its own. */
    PAGES_NO_PERCENT("the number is in the PDF without a percent sign",
            "die Zahl steht dort ohne Prozentzeichen"),

    /** Why: a whole number that may be the amount. */
    PAGES_NO_CURRENCY("the number is in the PDF without a currency",
            "die Zahl steht dort ohne Währung"),

    /** Why: an amount that may be the end of a larger one. */
    PAGES_NUMBER_BEFORE("the number is in the PDF right behind another one",
            "die Zahl steht dort direkt hinter einer anderen"),

    /** Why: a month in a word this check does not know. */
    PAGES_MONTH("the month is in the PDF in another language",
            "der Monat steht dort in einer anderen Sprache"),

    /** Why: a letterhead or a whole page that is a picture. */
    PAGES_PICTURE("the PDF contains pictures, and what they show is not read",
            "das PDF enthält Bilder, und was darauf steht, wird nicht gelesen"),

    /** Why: form fields or notes the file does not draw. */
    PAGES_FIELDS("the PDF has form fields or notes it does not draw itself",
            "das PDF hat Formularfelder oder Notizen, die es nicht selbst zeichnet"),

    /** Why a value in the file counts as missing. */
    PAGES_INVISIBLE("the text is there and nobody sees it",
            "der Text ist da, aber unsichtbar"),

    /** How a due date was found: as a number of days. */
    PAGES_PAYMENT_PERIOD("as a number of days from the invoice date",
            "als Zahl von Tagen ab Rechnungsdatum"),

    /** Why a due date counts as missing: it ends the cash discount. */
    PAGES_CASH_DISCOUNT("it is the last day of the cash discount, and the PDF grants longer"
            + " without it", "es ist der letzte Tag der Skontofrist, und das PDF gewährt"
                    + " ohne Skonto länger"),

    /** Why a due date was not compared: the page words the terms another way. */
    PAGES_NO_PAYMENT_PERIOD("the PDF states the terms of payment in other words",
            "das PDF nennt die Zahlungsbedingungen in anderen Worten"),

    /** Why a due date was not compared: it is the invoice date. */
    PAGES_INVOICE_DAY("it is the invoice date", "es ist das Rechnungsdatum"),

    /** How a time of supply was found: by its month. */
    PAGES_FOUND_MONTH("found as its month", "gefunden als Monat"),

    /** How a delivery date was found: in a range of dates. */
    PAGES_FOUND_RANGE("found in a range of dates", "gefunden in einem Zeitraum"),

    /** How a time of supply was found: the page names its month. */
    PAGES_BY_MONTH("the PDF names the month", "das PDF nennt den Monat"),

    /** How a delivery date was found: the page names a range of dates. */
    PAGES_IN_A_RANGE("the PDF names a range of dates it lies in",
            "das PDF nennt einen Zeitraum, in dem es liegt"),

    /** Why a time of supply was not compared: the page names no other date. */
    PAGES_NO_OTHER_DATE("the PDF names no other date", "das PDF nennt kein anderes Datum"),

    /** The heading over what was done to the bytes before they were read. */
    PROVENANCE("Before the check", "Vor der Prüfung"),

    /** The heading over the rendered invoice. */
    INVOICE("The invoice", "Die Rechnung"),

    /** What the line under that heading says about the frame the invoice stands in. */
    INVOICE_FRAME("Rendered from the document this report is about, in a frame of its own"
            + " so that the page below cannot reach this one. Printing this page cuts the"
            + " invoice off at the frame; the PDF form of the report carries it as pages.",
            "Aus dem Dokument erzeugt, um das es in diesem Bericht geht, in einem eigenen"
                    + " Rahmen, damit die Seite darin diese hier nicht erreichen kann. Beim"
                    + " Drucken dieser Seite wird die Rechnung am Rahmen abgeschnitten; die"
                    + " PDF-Form des Berichts trägt sie als Seiten."),

    /** What stands in place of an invoice that could not be rendered. */
    INVOICE_REFUSED("The invoice could not be rendered:",
            "Die Rechnung konnte nicht dargestellt werden:"),

    /** The footer of the PDF form: the page number of the page count. */
    PAGE_OF("Page %1$d of %2$d", "Seite %1$d von %2$d"),

    /** The row of the XML parser. */
    ROW_XML("XML", "XML"),

    /** The row of what stands between the bytes and any document at all. */
    ROW_XML_BYTES("XML bytes", "XML-Bytes"),

    /** The row a syntax engine that did not run leaves behind. */
    ROW_PACK("Validation pack", "Prüfpaket"),

    /** The row of the official artefacts over the document written as a syntax. */
    ROW_WRITTEN_SYNTAX("Official artefacts over the written document (%1$s)",
            "Amtliche Artefakte über dem geschriebenen Dokument (%1$s)"),

    /** The row of the terms a registry declares to have no transport binding. */
    ROW_TERMS_WITHOUT_TRANSPORT("Terms of %1$s without a transport binding",
            "Begriffe aus %1$s ohne Transportbindung"),

    /** The row of the object structure of a PDF. */
    ROW_PDF_STRUCTURE("PDF structure", "PDF-Struktur"),

    /** The row of the PDF/A conformance a file declares. */
    ROW_PDFA("PDF/A-3 declared", "PDF/A-3 deklariert"),

    /** The row of the associated files array of a PDF. */
    ROW_PDF_AF("Associated file (/AF)", "Zugeordnete Datei (/AF)"),

    /** The row of the Factur-X XMP packet. */
    ROW_PDF_XMP("Factur-X XMP metadata", "Factur-X-XMP-Metadaten"),

    /** The row of the parameters of an embedded file. */
    ROW_PDF_EMBEDDED("Embedded file params", "Parameter der eingebetteten Datei"),

    /** The row of the import that built the document. */
    ROW_IMPORT("Import", "Import"),

    /** The syntax of an invoice that was taken out of a container. */
    SYNTAX_FROM_ATTACHMENT("%1$s (from a PDF attachment)", "%1$s (aus einem PDF-Anhang)"),

    /** The streaming reader of the binding tables, named by the token of the option. */
    READER_STREAMING("%1$s — the streaming reader of the binding tables",
            "%1$s — der Streaming-Leser der Bindungstabellen"),

    /** The XSLT path of the vendored stylesheets, named by the token of the option. */
    READER_XSLT("%1$s — the XSLT path of the vendored visualization stylesheets",
            "%1$s — der XSLT-Weg der mitgelieferten Visualisierungs-Stylesheets"),

    /** An edition this project ships as a preview. One argument: the edition. */
    EDITION_PREVIEW("%1$s (preview)", "%1$s (Vorschau)"),

    /** A component of the pack that validates another syntax than this document. */
    SKIPPED_OTHER_SYNTAX("it validates no document of this syntax",
            "es prüft kein Dokument dieser Syntax"),

    /** A component of the pack that validates another profile than this document. */
    SKIPPED_OTHER_PROFILE("it validates no document of the profile this one names",
            "es prüft kein Dokument des Profils, das dieses nennt"),

    /** A rule set left out because the document failed the schema of its syntax. */
    SKIPPED_SCHEMA_INVALID("the document is not valid against the schema of its syntax, and"
            + " a rule set run over it would describe a document nobody sent",
            "das Dokument ist gegen das Schema seiner Syntax nicht gültig, und ein"
                    + " Regelsatz darüber würde ein Dokument beschreiben, das niemand"
                    + " gesendet hat"),

    /** The row of the rules of the core model of EN 16931 beside the verdict. */
    CORE_RULES("EN 16931 core rules", "EN-16931-Kernregeln"),

    /** The row of the rules of the profile beside the verdict. */
    PROFILE_RULES("Profile rules", "Profilregeln"),

    /** A set of rules that ran and found nothing it counts as fatal. */
    RULES_MET("met", "erfüllt"),

    /** A set of rules one of which counts as fatal and is broken. */
    RULES_VIOLATED("violated", "verletzt"),

    /** The rules of the core model, broken where the profile allows it. */
    RULES_RELAXED("not all met; the profile allows what differs",
            "nicht alle erfüllt; das Profil erlaubt die Abweichung"),

    /**
     * The rules of the core model, broken by an invoice of an extension whose own rules did
     * not run.
     */
    RULES_PERHAPS_RELAXED("not all met; the extension may allow what differs",
            "nicht alle erfüllt; die Erweiterung erlaubt die Abweichung vielleicht"),

    /** A set of rules that did not run, or did not finish. */
    RULES_NOT_DECIDED("not decided", "nicht entschieden"),

    /** A document that names EN 16931 and no profile beyond it. */
    RULES_NO_PROFILE("none; the invoice names EN 16931 alone",
            "keines; die Rechnung nennt nur EN 16931"),

    /** A rule set left out because the caller asked for the schema alone. */
    SKIPPED_BY_CALLER("the run was asked for the schema alone (--schema-only)",
            "der Lauf sollte nur das Schema prüfen (--schema-only)"),

    /** The row of the format layer of the specification. */
    ROW_FORMAT_L1("ESJ format (L1)", "ESJ-Format (L1)"),

    /** The row of the model layer of the specification. */
    ROW_MODEL_L2("Model (L2)", "Modell (L2)"),

    /** The row of the cardinality layer of the specification. */
    ROW_CARDINALITY_L3("Cardinality (L3)", "Kardinalität (L3)"),

    /** The row of the native rule engine, with the pack that decided it. */
    ROW_RULES("EN 16931 business rules (native, pack %1$s)",
            "EN-16931-Geschäftsregeln (nativ, Paket %1$s)"),

    /** The same row for a pack of an edition no official artefact release covers. */
    ROW_RULES_UNCORROBORATED(
            "EN 16931 business rules (native, pack %1$s, not corroborated by an official"
                    + " artefact)",
            "EN-16931-Geschäftsregeln (nativ, Paket %1$s, durch kein offizielles Artefakt"
                    + " bestätigt)"),

    /** One finding of a row that weighs nothing for the verdict. */
    NOTE("%1$s note", "%1$s Hinweis"),

    /** Several of them. */
    NOTES("%1$s notes", "%1$s Hinweise"),

    /** What a file declares about its PDF/A conformance, said to be a declaration. */
    PDFA_DECLARED("%1$s — declared, not validated", "%1$s — deklariert, nicht validiert"),

    /** A file that declares no PDF/A conformance at all. */
    PDFA_NONE("none declared", "keine deklariert"),

    /**
     * What a file declares about its PDF/A conformance, with the answer of the validator
     * the caller lent. The answer is the validator's own sentence and is printed as it
     * stands, like every other thing a run reports.
     */
    PDFA_DECLARED_VALIDATED("%1$s — %2$s", "%1$s — %2$s"),

    /** The same where the file declares no conformance and a validator ran anyway. */
    PDFA_NONE_VALIDATED("none declared — %1$s", "keine deklariert — %1$s"),

    /** What a container says the invoice attachment is to the document. */
    AF_RELATIONSHIP("AFRelationship %1$s", "AFRelationship %1$s"),

    /** A check that did not run and has nothing further to say. */
    REASON_NOT_RUN("it did not run", "sie lief nicht"),

    /** A layer about an ESJ document, over an input that arrived as XML. */
    REASON_INPUT_XML("the input arrived as XML", "die Eingabe kam als XML"),

    /** A container profile that carries no invoice line at all. */
    REASON_NO_INVOICE_LINE("the profile carries no invoice line",
            "das Profil trägt keine Rechnungsposition"),

    /** A layer that had no document to measure. */
    REASON_NO_DOCUMENT("no document was built", "es wurde kein Dokument gebaut"),

    /** A layer the format layer stopped. */
    REASON_FORMAT_REJECTED("the format layer rejected the document",
            "die Formatschicht hat das Dokument abgelehnt"),

    /** A layer the model layer stopped. */
    REASON_MODEL_REJECTED("the model layer rejected the document",
            "die Modellschicht hat das Dokument abgelehnt"),

    /** A layer whose predecessor measured nothing. */
    REASON_MODEL_MEASURED_NOTHING("the model layer measured nothing",
            "die Modellschicht hat nichts gemessen"),

    /** A layer that ran over less than the document. */
    REASON_MEASURED_LESS("it measured less than the document",
            "sie hat weniger gemessen als das Dokument"),

    /** An input that was never XML, so no binding was checked. */
    REASON_NO_XML("no XML", "kein XML"),

    /** Where the terms of such a registry stayed. */
    DETAIL_ONLY_IN_ESJ("by design in the ESJ document only: %1$s",
            "planmäßig nur im ESJ-Dokument: %1$s"),

    /** The verdict line of a run a bound of its own stopped. */
    DETAIL_LIMIT("a limit of this run was reached before the document had been read",
            "eine Grenze dieses Laufs wurde erreicht, bevor das Dokument gelesen war"),

    /** What the complete check was missing. */
    DETAIL_MISSING("missing from the check: %1$s", "fehlt in der Prüfung: %1$s"),

    /**
     * What the complete check was missing, for an invoice that names an extension this
     * build has no rules for.
     */
    DETAIL_EXTENSION_OPEN("missing from the check: %1$s. This build has no rules for the"
            + " extension the invoice names in BT-24, so the verdict is open. Findings against"
            + " the core model that are listed and do not decide: %2$s",
            "fehlt in der Prüfung: %1$s. Für die Erweiterung, die die Rechnung in BT-24"
            + " nennt, hat dieses Programm keine Regeln, deshalb bleibt das Urteil offen."
            + " Befunde gegen das Kernmodell, die aufgeführt sind und nicht entscheiden: %2$s"),

    /**
     * What the complete check was missing, for an invoice that names an edition of EN 16931
     * this build has no rules for.
     */
    DETAIL_EDITION_OPEN("missing from the check: %1$s. This build has no rules for the edition"
            + " of EN 16931 the invoice names in BT-24, so the verdict is open. Findings"
            + " against the edition of 2017 that are listed and do not decide: %2$s",
            "fehlt in der Prüfung: %1$s. Für die Ausgabe der EN 16931, die die Rechnung in"
            + " BT-24 nennt, hat dieses Programm keine Regeln, deshalb bleibt das Urteil"
            + " offen. Befunde gegen die Ausgabe 2017, die aufgeführt sind und nicht"
            + " entscheiden: %2$s"),

    /** A container whose profile is not an EN 16931 invoice. */
    DETAIL_NOT_EN16931("profile %1$s: not an EN 16931 invoice",
            "Profil %1$s: keine EN-16931-Rechnung"),

    /** A sound invoice inside a container that is wrong about it. */
    DETAIL_CONTAINER_WRONG("the container is wrong about the invoice it carries",
            "der Container macht falsche Angaben über die Rechnung, die er trägt"),

    /** Which profile a container names, beside a verdict about it. */
    SUBJECT_PROFILE("profile %1$s", "Profil %1$s"),

    /** A subject no verdict was reached about, because a bound was met. */
    SUBJECT_LIMIT("a limit of this run was reached",
            "eine Grenze dieses Laufs wurde erreicht"),

    /** Where an invoice was taken from. */
    PROVENANCE_ATTACHMENT("the invoice was taken out of attachment %1$s of the file, %2$s",
            "die Rechnung stammt aus Anhang %1$s der Datei, %2$s"),

    /** Bytes that were not written in the encoding they declare. */
    PROVENANCE_RECODED("the bytes were recoded: %1$s",
            "die Bytes wurden umkodiert: %1$s"),

    /** How many observations of the same kind were left out. */
    MORE_NOTES("… and %1$s more", "… und %1$s weitere"),

    /** One observation that was made more than once. */
    TIMES("%1$s (%2$s times)", "%1$s (%2$s-mal)"),

    /** What is left of a text longer than a report prints. */
    CUT("… (%1$s characters not shown)", "… (%1$s Zeichen nicht angezeigt)"),

    /** How many findings of a block were left out, and where every one of them is. */
    MORE_FINDINGS("… and %1$s more findings of this block; the ones printed are the"
            + " heaviest of it, and --output json carries every one of them",
            "… und %1$s weitere Befunde dieses Blocks; gedruckt sind die schwersten, und"
                    + " --output json trägt sie alle"),

    /** The same rules, reported by an official artefact as well. */
    ALSO_REPORTED("The same rules were reported by an official artefact over the XML; the"
            + " two engines are independent and neither report is merged into the other:"
            + " %1$s",
            "Dieselben Regeln hat ein offizielles Artefakt über dem XML gemeldet; die"
                    + " beiden Engines sind unabhängig, und kein Bericht wird in den"
                    + " anderen eingerechnet: %1$s"),

    /** One value of the document that did not reach the rendering of the invoice. */
    EXPORT_NOTE("%1$s value of the document did not reach this rendering of the invoice;"
            + " the PDF form of this report carries the document as pages.",
            "%1$s Wert des Dokuments hat diese Darstellung der Rechnung nicht erreicht;"
                    + " die PDF-Form dieses Berichts trägt das Dokument als Seiten."),

    /** Several of them. */
    EXPORT_NOTES("%1$s values of the document did not reach this rendering of the"
            + " invoice; the PDF form of this report carries the document as pages.",
            "%1$s Werte des Dokuments haben diese Darstellung der Rechnung nicht"
                    + " erreicht; die PDF-Form dieses Berichts trägt das Dokument als"
                    + " Seiten."),

    /**
     * An invoice whose document is larger than this form of the report renders, measured
     * before anything was rendered.
     */
    INVOICE_TOO_LARGE_DOCUMENT("The invoice is not in this file: the document carries %1$s"
            + " values, and its rendering would be larger than this form of the report"
            + " carries. It was therefore not rendered. The PDF form of the report carries"
            + " the invoice as pages, and esj render writes it on its own.",
            "Die Rechnung steht nicht in dieser Datei: das Dokument trägt %1$s Werte, und"
                    + " ihre Darstellung wäre größer, als diese Form des Berichts trägt."
                    + " Sie wurde deshalb nicht erzeugt. Die PDF-Form des Berichts trägt"
                    + " die Rechnung als Seiten, und esj render schreibt sie für sich."),

    /** An invoice whose rendering is larger than this form of the report carries. */
    INVOICE_TOO_LARGE("The invoice is not in this file: its rendering is %1$s characters,"
            + " more than this form of the report carries. The PDF form of the report"
            + " carries it as pages, and esj render writes it on its own.",
            "Die Rechnung steht nicht in dieser Datei: ihre Darstellung hat %1$s Zeichen"
                    + " und ist damit größer, als diese Form des Berichts trägt. Die"
                    + " PDF-Form des Berichts trägt sie als Seiten, und esj render"
                    + " schreibt sie für sich."),

    /** The row of what the check of a domain signature came to. */
    ROW_SIGNATURE("Result",
            "Ergebnis"),

    /** The row of who signed, where that is proven. */
    ROW_SIGNED_BY("Signed by",
            "Signiert von"),

    /** The row of who a signature names, where that is not proven. */
    ROW_SIGNER_NAMED("Named as signer",
            "Als Unterzeichner genannt"),

    /** The row of the domains of the seller's e-mail addresses. */
    ROW_SELLER_DOMAINS("Seller's e-mail domain",
            "E-Mail-Domain des Verkäufers"),

    /** The row of what a signature shows and what it does not. */
    ROW_SIGNATURE_MEANING("Meaning",
            "Bedeutung"),

    /** The row of what of a PDF a signature is about. */
    ROW_SIGNATURE_COVERS("Checked",
            "Geprüft"),

    /** Who signed. */
    SIGNATURE_SIGNER("%1$s, key %2$s, %3$s",
            "%1$s, Schlüssel %2$s, %3$s"),

    /** An invoice that names no e-mail address of the seller. */
    SIGNATURE_SELLER_NONE("none in the invoice",
            "keine in der Rechnung"),

    /** What a signature shows and what it does not. */
    SIGNATURE_MEANING("a signature shows which domain signed the file, not that this"
            + " domain is the supplier: compare it with the domain you know",
            "eine Signatur zeigt, welche Domain die Datei signiert hat, nicht, dass sie die"
                    + " des Lieferanten ist: mit der bekannten Domain vergleichen"),

    /** What of a PDF was checked. */
    SIGNATURE_PAGES("the XML inside the PDF; a signature does not cover the pages",
            "das XML im PDF; die Seiten deckt eine Signatur nicht ab"),

    /** The file is what a domain signed. */
    SIGNATURE_FITS("intact — %1$s signed exactly these bytes",
            "unversehrt — %1$s hat genau diese Bytes signiert"),

    /** The signature does not fit the file. */
    SIGNATURE_CHANGED("broken — the signature does not fit the file: one of the two was"
            + " changed",
            "gebrochen — die Signatur passt nicht zur Datei: eine von beiden wurde geändert"),

    /** The signature is not written in the form of its version. */
    SIGNATURE_MALFORMED("broken — the signature comment does not have the form of version 1",
            "gebrochen — der Signaturkommentar hat nicht die Form der Version 1"),

    /** The file carries several signatures. */
    SIGNATURE_SEVERAL_SIGNATURES("broken — the file carries more than one signature comment",
            "gebrochen — die Datei trägt mehr als einen Signaturkommentar"),

    /** A signed file in another encoding. */
    SIGNATURE_NOT_UTF8("broken — the file says that it is written in %1$s, and a signed"
            + " file is UTF-8",
            "gebrochen — die Datei nennt als Kodierung %1$s, und eine signierte Datei ist"
                    + " UTF-8"),

    /** A signed file that starts with something no signed file has. */
    SIGNATURE_PROLOG("broken — what stands in front of the root element is not allowed in"
            + " a signed file",
            "gebrochen — was vor dem Wurzelelement steht, ist in einer signierten Datei"
                    + " nicht erlaubt"),

    /** No key at its name. */
    SIGNATURE_NO_KEY("key-unknown — no key is published at %1$s",
            "Schlüssel unbekannt — unter %1$s ist kein Schlüssel veröffentlicht"),

    /** A withdrawn key. */
    SIGNATURE_KEY_WITHDRAWN("key-not-valid — the key at %1$s was withdrawn",
            "Schlüssel ungültig — der Schlüssel unter %1$s wurde zurückgezogen"),

    /** Signed too early. */
    SIGNATURE_KEY_NOT_YET_VALID("key-not-valid — the key at %1$s counts from %2$s on, and"
            + " the signature is of %3$s",
            "Schlüssel ungültig — der Schlüssel unter %1$s gilt ab %2$s, und die Signatur"
                    + " ist vom %3$s"),

    /** Signed too late. */
    SIGNATURE_KEY_EXPIRED("key-not-valid — the key at %1$s counted until %2$s, and the"
            + " signature is of %3$s",
            "Schlüssel ungültig — der Schlüssel unter %1$s galt bis %2$s, und die Signatur"
                    + " ist vom %3$s"),

    /** Several keys at one name. */
    SIGNATURE_SEVERAL_KEYS("key-not-valid — more than one key record is published at %1$s,"
            + " so none of them counts",
            "Schlüssel ungültig — unter %1$s steht mehr als ein Schlüsseleintrag, also zählt"
                    + " keiner"),

    /** A key record that cannot be used. */
    SIGNATURE_KEY_UNUSABLE("key-not-valid — the key record at %1$s cannot be used: its"
            + " member %2$s is missing or not readable",
            "Schlüssel ungültig — der Schlüsseleintrag unter %1$s ist unbrauchbar: die"
                    + " Angabe %2$s fehlt oder ist nicht lesbar"),

    /** Not signed although it should be. */
    SIGNATURE_ALL_SIGNED("missing — %1$s says that it signs every invoice from %2$s on,"
            + " and this one, received on %3$s, is not signed",
            "fehlt — %1$s erklärt, ab %2$s jede Rechnung zu signieren, und diese,"
                    + " eingegangen am %3$s, ist nicht signiert"),

    /** The same for an invoice with an earlier date. */
    SIGNATURE_ALL_SIGNED_DATED_EARLIER("missing — %1$s says that it signs every invoice"
            + " from %2$s on, and this one, received on %3$s, is not signed; it is dated"
            + " %4$s, but a forger can write any date",
            "fehlt — %1$s erklärt, ab %2$s jede Rechnung zu signieren, und diese,"
                    + " eingegangen am %3$s, ist nicht signiert; sie trägt das Datum %4$s,"
                    + " aber ein Fälscher kann jedes Datum schreiben"),

    /** Signed by a domain that is not the seller's. */
    SIGNATURE_SIGNED_BY_ANOTHER("missing — %1$s says that it signs every invoice from %2$s"
            + " on, and this one, received on %3$s, is signed by %4$s instead",
            "fehlt — %1$s erklärt, ab %2$s jede Rechnung zu signieren, und diese,"
                    + " eingegangen am %3$s, ist stattdessen von %4$s signiert"),

    /** Carries a signature that names another domain and could not be checked. */
    SIGNATURE_NAMES_ANOTHER("missing — %1$s says that it signs every invoice from %2$s"
            + " on, and this one, received on %3$s, carries only a signature that names %4$s,"
            + " about whose key the DNS gave no answer",
            "fehlt — %1$s erklärt, ab %2$s jede Rechnung zu signieren, und diese,"
                    + " eingegangen am %3$s, trägt nur eine Signatur, die %4$s nennt und zu deren"
                    + " Schlüssel das DNS keine Antwort gab"),

    /** Not signed, and nothing says that it should be. */
    SIGNATURE_NOTHING_PUBLISHED("unsigned — the file is not signed, and nothing published"
            + " for %1$s says that it should be",
            "nicht signiert — die Datei trägt keine Signatur, und für %1$s ist nichts"
                    + " veröffentlicht, wonach sie eine haben müsste"),

    /** Not signed, received before the day it would have to be. */
    SIGNATURE_BEFORE_ALL("unsigned — the file is not signed; %1$s signs every invoice from"
            + " %2$s on, and this one was received on %3$s",
            "nicht signiert — die Datei trägt keine Signatur; %1$s signiert ab %2$s jede"
                    + " Rechnung, und diese ging am %3$s ein"),

    /** Not signed, and no domain to ask. */
    SIGNATURE_NO_SELLER_DOMAIN("unsigned — the file is not signed, and it names no e-mail"
            + " address of the seller, so there was no domain to ask",
            "nicht signiert — die Datei trägt keine Signatur und nennt keine E-Mail-Adresse des"
                    + " Verkäufers, also gab es keine Domain zu fragen"),

    /** What stands where the seller's e-mail address belongs cannot be read as one. */
    SIGNATURE_ADDRESS_UNREADABLE("not-checked — what the invoice gives as the seller's e-mail"
            + " address (%1$s) cannot be read as one, so its domain was not asked whether it"
            + " signs every invoice",
            "nicht geprüft — was die Rechnung als E-Mail-Adresse des Verkäufers angibt (%1$s),"
                    + " ist nicht als solche lesbar, also wurde ihre Domain nicht gefragt, ob sie"
                    + " jede Rechnung signiert"),

    /** The DNS gave no answer. */
    SIGNATURE_NO_ANSWER("not-checked — the DNS gave no answer about %1$s: %2$s",
            "nicht geprüft — das DNS gab keine Antwort zu %1$s: %2$s"),

    /** A signature of another version. */
    SIGNATURE_UNKNOWN_VERSION("not-checked — the signature is of version %1$s, which this"
            + " program does not know",
            "nicht geprüft — die Signatur hat die Version %1$s, die dieses Programm nicht"
                    + " kennt"),

    /** A signature of another algorithm. */
    SIGNATURE_UNKNOWN_ALGORITHM("not-checked — the signature is made with %1$s, which this"
            + " program does not know",
            "nicht geprüft — die Signatur ist mit %1$s gemacht, das dieses Programm nicht"
                    + " kennt"),

    /** Several records about every invoice of a domain. */
    SIGNATURE_SEVERAL_POLICIES("not-checked — more than one record is published at %1$s,"
            + " so none of them counts",
            "nicht geprüft — unter %1$s steht mehr als ein Eintrag, also zählt keiner"),

    /** Such a record that cannot be used. */
    SIGNATURE_POLICY_UNUSABLE("not-checked — the record at %1$s cannot be used: its member"
            + " %2$s is not readable",
            "nicht geprüft — der Eintrag unter %1$s ist unbrauchbar: die Angabe %2$s ist"
                    + " nicht lesbar"),

    /** More names than a check asks for. */
    SIGNATURE_TOO_MANY_NAMES("not-checked — a domain of the seller has more parent names"
            + " than the %1$s a check asks for",
            "nicht geprüft — eine Domain des Verkäufers hat mehr übergeordnete Namen als die"
                    + " %1$s, nach denen eine Prüfung fragt"),

    /** The time of the run was up. */
    SIGNATURE_OUT_OF_TIME("not-checked — the time given to this run was up before the DNS"
            + " had answered",
            "nicht geprüft — die Zeit dieses Laufs war um, bevor das DNS geantwortet hatte");

    private final String english;
    private final String german;

    ReportWord(String english, String german) {
        this.english = english;
        this.german = german;
    }

    /**
     * Returns the words of one sentence a run wrote in this project's own voice.
     *
     * @param phrase which sentence
     * @return the word of this module that carries it
     */
    static ReportWord of(Phrase phrase) {
        return switch (phrase) {
            case ROW_XML -> ROW_XML;
            case ROW_XML_BYTES -> ROW_XML_BYTES;
            case ROW_PACK -> ROW_PACK;
            case ROW_WRITTEN_SYNTAX -> ROW_WRITTEN_SYNTAX;
            case ROW_TERMS_WITHOUT_TRANSPORT -> ROW_TERMS_WITHOUT_TRANSPORT;
            case ROW_PDF_STRUCTURE -> ROW_PDF_STRUCTURE;
            case ROW_PDFA -> ROW_PDFA;
            case ROW_PDF_AF -> ROW_PDF_AF;
            case ROW_PDF_XMP -> ROW_PDF_XMP;
            case ROW_PDF_EMBEDDED -> ROW_PDF_EMBEDDED;
            case ROW_IMPORT -> ROW_IMPORT;
            case SYNTAX_FROM_ATTACHMENT -> SYNTAX_FROM_ATTACHMENT;
            case READER_STREAMING -> READER_STREAMING;
            case READER_XSLT -> READER_XSLT;
            case EDITION_PREVIEW -> EDITION_PREVIEW;
            case SKIPPED_OTHER_SYNTAX -> SKIPPED_OTHER_SYNTAX;
            case SKIPPED_OTHER_PROFILE -> SKIPPED_OTHER_PROFILE;
            case SKIPPED_SCHEMA_INVALID -> SKIPPED_SCHEMA_INVALID;
            case SKIPPED_BY_CALLER -> SKIPPED_BY_CALLER;
            case ROW_FORMAT_L1 -> ROW_FORMAT_L1;
            case ROW_MODEL_L2 -> ROW_MODEL_L2;
            case ROW_CARDINALITY_L3 -> ROW_CARDINALITY_L3;
            case ROW_RULES -> ROW_RULES;
            case ROW_RULES_UNCORROBORATED -> ROW_RULES_UNCORROBORATED;
            case NOTE -> NOTE;
            case NOTES -> NOTES;
            case PDFA_DECLARED -> PDFA_DECLARED;
            case PDFA_NONE -> PDFA_NONE;
            case PDFA_DECLARED_VALIDATED -> PDFA_DECLARED_VALIDATED;
            case PDFA_NONE_VALIDATED -> PDFA_NONE_VALIDATED;
            case AF_RELATIONSHIP -> AF_RELATIONSHIP;
            case REASON_NOT_RUN -> REASON_NOT_RUN;
            case REASON_INPUT_XML -> REASON_INPUT_XML;
            case REASON_NO_INVOICE_LINE -> REASON_NO_INVOICE_LINE;
            case REASON_NO_DOCUMENT -> REASON_NO_DOCUMENT;
            case REASON_FORMAT_REJECTED -> REASON_FORMAT_REJECTED;
            case REASON_MODEL_REJECTED -> REASON_MODEL_REJECTED;
            case REASON_MODEL_MEASURED_NOTHING -> REASON_MODEL_MEASURED_NOTHING;
            case REASON_MEASURED_LESS -> REASON_MEASURED_LESS;
            case REASON_NO_XML -> REASON_NO_XML;
            case DETAIL_ONLY_IN_ESJ -> DETAIL_ONLY_IN_ESJ;
            case DETAIL_LIMIT -> DETAIL_LIMIT;
            case DETAIL_MISSING -> DETAIL_MISSING;
            case DETAIL_EXTENSION_OPEN -> DETAIL_EXTENSION_OPEN;
            case DETAIL_EDITION_OPEN -> DETAIL_EDITION_OPEN;
            case DETAIL_NOT_EN16931 -> DETAIL_NOT_EN16931;
            case DETAIL_CONTAINER_WRONG -> DETAIL_CONTAINER_WRONG;
            case SUBJECT_PROFILE -> SUBJECT_PROFILE;
            case SUBJECT_LIMIT -> SUBJECT_LIMIT;
            case PROVENANCE_ATTACHMENT -> PROVENANCE_ATTACHMENT;
            case PROVENANCE_RECODED -> PROVENANCE_RECODED;
            case MORE_NOTES -> MORE_NOTES;
            case TIMES -> TIMES;
            case CUT -> CUT;
            case MORE_FINDINGS -> MORE_FINDINGS;
            case ALSO_REPORTED -> ALSO_REPORTED;
            case EXPORT_NOTE -> EXPORT_NOTE;
            case EXPORT_NOTES -> EXPORT_NOTES;
            case INVOICE_TOO_LARGE -> INVOICE_TOO_LARGE;
            case INVOICE_TOO_LARGE_DOCUMENT -> INVOICE_TOO_LARGE_DOCUMENT;
            case ROW_SIGNATURE -> ROW_SIGNATURE;
            case ROW_SIGNED_BY -> ROW_SIGNED_BY;
            case ROW_SIGNER_NAMED -> ROW_SIGNER_NAMED;
            case ROW_SELLER_DOMAINS -> ROW_SELLER_DOMAINS;
            case ROW_SIGNATURE_MEANING -> ROW_SIGNATURE_MEANING;
            case ROW_SIGNATURE_COVERS -> ROW_SIGNATURE_COVERS;
            case SIGNATURE_SIGNER -> SIGNATURE_SIGNER;
            case SIGNATURE_SELLER_NONE -> SIGNATURE_SELLER_NONE;
            case SIGNATURE_MEANING -> SIGNATURE_MEANING;
            case SIGNATURE_PAGES -> SIGNATURE_PAGES;
            case SIGNATURE_FITS -> SIGNATURE_FITS;
            case SIGNATURE_CHANGED -> SIGNATURE_CHANGED;
            case SIGNATURE_MALFORMED -> SIGNATURE_MALFORMED;
            case SIGNATURE_SEVERAL_SIGNATURES -> SIGNATURE_SEVERAL_SIGNATURES;
            case SIGNATURE_NOT_UTF8 -> SIGNATURE_NOT_UTF8;
            case SIGNATURE_PROLOG -> SIGNATURE_PROLOG;
            case SIGNATURE_NO_KEY -> SIGNATURE_NO_KEY;
            case SIGNATURE_KEY_WITHDRAWN -> SIGNATURE_KEY_WITHDRAWN;
            case SIGNATURE_KEY_NOT_YET_VALID -> SIGNATURE_KEY_NOT_YET_VALID;
            case SIGNATURE_KEY_EXPIRED -> SIGNATURE_KEY_EXPIRED;
            case SIGNATURE_SEVERAL_KEYS -> SIGNATURE_SEVERAL_KEYS;
            case SIGNATURE_KEY_UNUSABLE -> SIGNATURE_KEY_UNUSABLE;
            case SIGNATURE_ALL_SIGNED -> SIGNATURE_ALL_SIGNED;
            case SIGNATURE_ALL_SIGNED_DATED_EARLIER -> SIGNATURE_ALL_SIGNED_DATED_EARLIER;
            case SIGNATURE_SIGNED_BY_ANOTHER -> SIGNATURE_SIGNED_BY_ANOTHER;
            case SIGNATURE_NOTHING_PUBLISHED -> SIGNATURE_NOTHING_PUBLISHED;
            case SIGNATURE_BEFORE_ALL -> SIGNATURE_BEFORE_ALL;
            case SIGNATURE_NO_SELLER_DOMAIN -> SIGNATURE_NO_SELLER_DOMAIN;
            case SIGNATURE_ADDRESS_UNREADABLE -> SIGNATURE_ADDRESS_UNREADABLE;
            case SIGNATURE_NAMES_ANOTHER -> SIGNATURE_NAMES_ANOTHER;
            case SIGNATURE_NO_ANSWER -> SIGNATURE_NO_ANSWER;
            case SIGNATURE_UNKNOWN_VERSION -> SIGNATURE_UNKNOWN_VERSION;
            case SIGNATURE_UNKNOWN_ALGORITHM -> SIGNATURE_UNKNOWN_ALGORITHM;
            case SIGNATURE_SEVERAL_POLICIES -> SIGNATURE_SEVERAL_POLICIES;
            case SIGNATURE_POLICY_UNUSABLE -> SIGNATURE_POLICY_UNUSABLE;
            case SIGNATURE_TOO_MANY_NAMES -> SIGNATURE_TOO_MANY_NAMES;
            case SIGNATURE_OUT_OF_TIME -> SIGNATURE_OUT_OF_TIME;
        };
    }

    /**
     * Returns this word in a language.
     *
     * @param language the language of the report
     * @return the word
     */
    String in(RenderLanguage language) {
        return language == RenderLanguage.GERMAN ? german : english;
    }

    /**
     * Returns this word in a language, with what a run said filled into it.
     *
     * <p>The arguments are texts of the run — a pack, a profile, a count — and are placed
     * as they stand. The locale takes no part in it: a report is the same file on every
     * machine, so a number that a formatter wrote in the digits of the machine's locale
     * would be the one thing in it that is not.
     *
     * @param language  the language of the report
     * @param arguments what the sentence says about, in the order it takes them
     * @return the sentence
     */
    String in(RenderLanguage language, List<String> arguments) {
        return arguments.isEmpty() ? in(language)
                : String.format(Locale.ROOT, in(language), arguments.toArray());
    }
}

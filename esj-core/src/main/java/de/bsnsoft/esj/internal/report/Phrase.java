package de.bsnsoft.esj.internal.report;

/**
 * A sentence of a report that this project writes itself.
 *
 * <p>A report carries two kinds of text side by side. One kind came out of the run and
 * belongs to somebody else — the message of a Schematron rule, the name of a pack, the
 * identifier of a business term, the label a pack gives one of its components — and is
 * printed exactly as it stands, because rewording another publisher's rule would make the
 * report say something the rule does not. The other kind is this project's own: the label
 * of a check row it invented, the reason a layer did not run, the sentence under the
 * verdict. Only the second kind may be translated, and this enum is the list of it.
 *
 * <p>The words themselves are not here. A run says <em>which</em> sentence it means and
 * with which arguments, and the renderer of the report holds the wording in every language
 * it writes; that way a run has no language and a report has one.
 *
 * <p>An argument is text of the run — a pack, a profile, a count — and is never
 * translated.
 */
public enum Phrase {

    /** The row of the XML parser. No argument. */
    ROW_XML,

    /** The row of what stands between the bytes and any document at all. No argument. */
    ROW_XML_BYTES,

    /** The row a syntax engine that did not run leaves behind. No argument. */
    ROW_PACK,

    /**
     * The row of the official artefacts over the XML a document that never was XML was
     * written to. One argument: the syntax it was written in.
     */
    ROW_WRITTEN_SYNTAX,

    /**
     * The row of the terms a registry declares to have no binding in any transport syntax,
     * beside the row of the artefacts that judged the document written without them. One
     * argument: the registry that declared it, as it names itself.
     */
    ROW_TERMS_WITHOUT_TRANSPORT,

    /** The row of the object structure of a PDF. No argument. */
    ROW_PDF_STRUCTURE,

    /** The row of the PDF/A conformance a file declares. No argument. */
    ROW_PDFA,

    /** The row of the associated files array of a PDF. No argument. */
    ROW_PDF_AF,

    /** The row of the Factur-X XMP packet. No argument. */
    ROW_PDF_XMP,

    /** The row of the parameters of an embedded file. No argument. */
    ROW_PDF_EMBEDDED,

    /** The row of the import, where one built the document. No argument. */
    ROW_IMPORT,

    /**
     * The syntax of an invoice that was taken out of a container. One argument: the
     * syntax, in the words the run uses for it.
     */
    SYNTAX_FROM_ATTACHMENT,

    /**
     * The streaming reader of the binding tables. One argument: the token it is named by
     * on the command line.
     */
    READER_STREAMING,

    /**
     * The XSLT path of the vendored visualization stylesheets. One argument: the token it
     * is named by on the command line.
     */
    READER_XSLT,

    /**
     * An edition of the semantic model this project ships as a preview. One argument: the
     * edition as the document names it.
     */
    EDITION_PREVIEW,

    /** A component of a pack that validates another syntax than this document. No argument. */
    SKIPPED_OTHER_SYNTAX,

    /** A component of a pack that validates another profile than this document. No argument. */
    SKIPPED_OTHER_PROFILE,

    /** A rule set left out because the document failed the schema of its syntax. No argument. */
    SKIPPED_SCHEMA_INVALID,

    /** A rule set left out because the caller asked for the schema alone. No argument. */
    SKIPPED_BY_CALLER,

    /** The row of the format layer of the specification. No argument. */
    ROW_FORMAT_L1,

    /** The row of the model layer of the specification. No argument. */
    ROW_MODEL_L2,

    /** The row of the cardinality layer of the specification. No argument. */
    ROW_CARDINALITY_L3,

    /** The row of the native rule engine. One argument: the pack, with its version. */
    ROW_RULES,

    /**
     * The row of the native rule engine where the pack is of an edition no official artefact
     * release covers. One argument: the pack, with its version.
     */
    ROW_RULES_UNCORROBORATED,

    /** One finding of a row that weighs nothing for the verdict. One argument: {@code 1}. */
    NOTE,

    /** Several of them. One argument: how many. */
    NOTES,

    /**
     * What a file declares about its PDF/A conformance, always said to be a declaration.
     * One argument: the conformance as the file writes it.
     */
    PDFA_DECLARED,

    /** A file that declares no PDF/A conformance at all. No argument. */
    PDFA_NONE,

    /**
     * What a file declares about its PDF/A conformance, and what a validator the caller
     * lent said about that claim. Two arguments: the conformance as the file writes it,
     * and the answer of the validator as it gave it.
     */
    PDFA_DECLARED_VALIDATED,

    /**
     * What a validator said about a file that declares no PDF/A conformance at all. One
     * argument: the answer of the validator as it gave it.
     */
    PDFA_NONE_VALIDATED,

    /**
     * What a container says the invoice attachment is to the document. One argument: the
     * relationship, quoted.
     */
    AF_RELATIONSHIP,

    /** A check that did not run and has nothing further to say. No argument. */
    REASON_NOT_RUN,

    /** A layer that is about an ESJ document, over an input that arrived as XML. No argument. */
    REASON_INPUT_XML,

    /** A container profile that carries no invoice line at all. No argument. */
    REASON_NO_INVOICE_LINE,

    /** A layer that had no document to measure. No argument. */
    REASON_NO_DOCUMENT,

    /** A layer the format layer stopped. No argument. */
    REASON_FORMAT_REJECTED,

    /** A layer the model layer stopped. No argument. */
    REASON_MODEL_REJECTED,

    /** A layer whose predecessor measured nothing. No argument. */
    REASON_MODEL_MEASURED_NOTHING,

    /** A layer that ran over less than the document. No argument. */
    REASON_MEASURED_LESS,

    /** An input that was never XML, so no binding was checked. No argument. */
    REASON_NO_XML,

    /**
     * What became of the terms of such a registry: they stayed where they were written.
     * One argument: their identifiers, as the run lists them.
     */
    DETAIL_ONLY_IN_ESJ,

    /** The verdict line of a run a bound of its own stopped. No argument. */
    DETAIL_LIMIT,

    /** What the complete check was missing. One argument: the components, as the run names them. */
    DETAIL_MISSING,

    /**
     * What the complete check was missing, for an invoice that names an extension of EN 16931
     * this build has no rules for. Two arguments: the components, as the run names them, and
     * how many findings against the core model were listed without deciding.
     */
    DETAIL_EXTENSION_OPEN,

    /**
     * What the complete check was missing, for an invoice that names an edition of EN 16931
     * this build has no rules for. Two arguments: the components, as the run names them, and
     * how many findings against the edition of 2017 were listed without deciding.
     */
    DETAIL_EDITION_OPEN,

    /** A container whose profile is not an EN 16931 invoice. One argument: the profile. */
    DETAIL_NOT_EN16931,

    /** A sound invoice inside a container that is wrong about it. No argument. */
    DETAIL_CONTAINER_WRONG,

    /** Which profile a container names, beside a verdict about it. One argument: the profile. */
    SUBJECT_PROFILE,

    /** A subject no verdict was reached about, because a bound was met. No argument. */
    SUBJECT_LIMIT,

    /**
     * Where an invoice was taken from. Two arguments: the position of the attachment and
     * its name.
     */
    PROVENANCE_ATTACHMENT,

    /** Bytes that were not written in the encoding they declare. One argument: what was done. */
    PROVENANCE_RECODED,

    /** How many observations of the same kind were left out. One argument: how many. */
    MORE_NOTES,

    /**
     * One observation that was made more than once, where identical ones are collapsed.
     * Two arguments: the observation, and how many times it was made.
     */
    TIMES,

    /**
     * What is left of a text that is longer than a report prints. One argument: how many
     * characters are not shown.
     */
    CUT,

    /** How many findings of a block were left out. One argument: how many. */
    MORE_FINDINGS,

    /**
     * The same rules, reported by an official artefact as well. One argument: the
     * identifiers, joined.
     */
    ALSO_REPORTED,

    /**
     * One value of the document that did not reach the rendering of the invoice below.
     * One argument: {@code 1}.
     */
    EXPORT_NOTE,

    /**
     * Values of the document that did not reach the rendering of the invoice below. One
     * argument: how many.
     */
    EXPORT_NOTES,

    /**
     * An invoice too large for this form of the report. One argument: how large the
     * rendering is, in characters.
     */
    INVOICE_TOO_LARGE,

    /**
     * A document larger than this form of the report renders, so that no rendering of it
     * was made at all. One argument: how many values the document carries.
     */
    INVOICE_TOO_LARGE_DOCUMENT,

    /** The row of what the check of a domain signature came to. No argument. */
    ROW_SIGNATURE,

    /** The row of who signed, where that is proven. No argument. */
    ROW_SIGNED_BY,

    /** The row of who a signature names, where that is not proven. No argument. */
    ROW_SIGNER_NAMED,

    /** The row of the domains of the seller's e-mail addresses. No argument. */
    ROW_SELLER_DOMAINS,

    /** The row of what a signature shows and what it does not. No argument. */
    ROW_SIGNATURE_MEANING,

    /** The row of what of a PDF a signature is about. No argument. */
    ROW_SIGNATURE_COVERS,

    /** Who signed. Three arguments: the domain, the name of the key, the time. */
    SIGNATURE_SIGNER,

    /** An invoice that names no e-mail address of the seller. No argument. */
    SIGNATURE_SELLER_NONE,

    /** What a signature shows and what it does not. No argument. */
    SIGNATURE_MEANING,

    /** What of a PDF was checked. No argument. */
    SIGNATURE_PAGES,

    /** The file is what a domain signed. One argument: the domain. */
    SIGNATURE_FITS,

    /** The signature does not fit the file. No argument. */
    SIGNATURE_CHANGED,

    /** The signature is not written in the form of its version. No argument. */
    SIGNATURE_MALFORMED,

    /** The file carries several signatures. No argument. */
    SIGNATURE_SEVERAL_SIGNATURES,

    /** A signed file in another encoding. One argument: the encoding. */
    SIGNATURE_NOT_UTF8,

    /** A signed file that starts with something no signed file has. No argument. */
    SIGNATURE_PROLOG,

    /** No key at its name. One argument: the name. */
    SIGNATURE_NO_KEY,

    /** A withdrawn key. One argument: its name. */
    SIGNATURE_KEY_WITHDRAWN,

    /**
     * Signed too early. Three arguments: the name of the key, its first day, the day of
     * signing.
     */
    SIGNATURE_KEY_NOT_YET_VALID,

    /**
     * Signed too late. Three arguments: the name of the key, its last day, the day of
     * signing.
     */
    SIGNATURE_KEY_EXPIRED,

    /** Several keys at one name. One argument: the name. */
    SIGNATURE_SEVERAL_KEYS,

    /**
     * A key record that cannot be used. Two arguments: its name, the member that is the
     * reason.
     */
    SIGNATURE_KEY_UNUSABLE,

    /**
     * Not signed although it should be. Three arguments: the domain, the day from which it
     * signs every invoice, the day of receipt.
     */
    SIGNATURE_ALL_SIGNED,

    /**
     * The same for an invoice with an earlier date. Four arguments: those of the last one,
     * and the invoice date.
     */
    SIGNATURE_ALL_SIGNED_DATED_EARLIER,

    /**
     * Signed by a domain that is not the seller's. Four arguments: the seller's domain, the
     * day from which it signs every invoice, the day of receipt, the domain that signed.
     */
    SIGNATURE_SIGNED_BY_ANOTHER,

    /**
     * Carries a signature that names a domain other than the seller's and could not be checked.
     * Four arguments: those of the last one, with the domain the signature names.
     */
    SIGNATURE_NAMES_ANOTHER,

    /**
     * Not signed, and nothing says that it should be. One argument: the domains that were
     * asked.
     */
    SIGNATURE_NOTHING_PUBLISHED,

    /**
     * Not signed, received before the day it would have to be. Three arguments: the domain,
     * that day, the day of receipt.
     */
    SIGNATURE_BEFORE_ALL,

    /** Not signed, and no domain to ask. No argument. */
    SIGNATURE_NO_SELLER_DOMAIN,

    /**
     * What stands where the seller's e-mail address belongs cannot be read as one. One
     * argument: the terms.
     */
    SIGNATURE_ADDRESS_UNREADABLE,

    /**
     * The DNS gave no answer. Two arguments: the name that was asked for, and what the
     * servers did.
     */
    SIGNATURE_NO_ANSWER,

    /** A signature of another version. One argument: the version. */
    SIGNATURE_UNKNOWN_VERSION,

    /** A signature of another algorithm. One argument: the algorithm. */
    SIGNATURE_UNKNOWN_ALGORITHM,

    /** Several records about every invoice of a domain. One argument: their name. */
    SIGNATURE_SEVERAL_POLICIES,

    /**
     * Such a record that cannot be used. Two arguments: its name, the member that is the
     * reason.
     */
    SIGNATURE_POLICY_UNUSABLE,

    /** More names than a check asks for one domain. One argument: how many it asks for. */
    SIGNATURE_TOO_MANY_NAMES,

    /** The time of the run was up. No argument. */
    SIGNATURE_OUT_OF_TIME
}

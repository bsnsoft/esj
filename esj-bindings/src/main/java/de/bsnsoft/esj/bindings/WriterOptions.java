package de.bsnsoft.esj.bindings;

import de.bsnsoft.esj.model.Registry;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * What a run of a writer of this module is allowed to do and how it shapes its output.
 *
 * <p>Five things are settings rather than rules of the format. The <em>indentation</em>
 * decides whether the document is written one element to a line, which is what a person
 * reads and a diff compares, or as one line, which is what a channel that pays for every
 * byte wants; both are the same document to a parser and both are deterministic. The
 * <em>bound on the output</em> is the writer's half of the limits the reader applies to its
 * input: a semantic document is data from somewhere, and a process that converts one must
 * be able to say how large the result may get before it starts. The <em>tax registration
 * scheme</em> is the one convention of a binding table whose value is a caller's to choose:
 * UBL asks which tax a registration belongs to and the semantic model says only that BT-32
 * is not the value added tax, so the writer states a code and the caller may state another
 * one. And the <em>origin comment</em> names this project in an XML comment, which says
 * nothing about the invoice and may be left out.
 *
 * <p>One more is a fact rather than a setting, handed over because only the caller knows it:
 * the <em>extension registries</em> the terms of the document come from. A registry may
 * declare that its terms belong to no transport syntax, and a writer that knows the registry
 * reports a value of such a term as left behind by design rather than as a loss.
 *
 * <p>Instances are immutable; every {@code with} method returns new options.
 * {@link #defaults()} is the one a caller who has no opinion gets, and it is the one the
 * tests of this module measure.
 */
public final class WriterOptions {

    /**
     * The scheme identifier BT-31 is written with, which BT-32 is by definition not and
     * which is therefore refused as the value of {@link #taxRegistrationScheme()}.
     */
    private static final String VAT = "VAT";

    /** The name a binding table calls the setting {@link #taxRegistrationScheme()} by. */
    private static final String TAX_REGISTRATION_SCHEME = "taxRegistrationScheme";

    private static final WriterOptions DEFAULTS = new WriterOptions(true,
            64L * 1024L * 1024L, UblWriter.DocumentType.AUTO, "FC", List.of(), true);

    private final boolean indent;
    private final long maxOutputBytes;
    private final UblWriter.DocumentType document;
    private final String taxRegistrationScheme;
    private final List<Registry> extensions;
    private final boolean originComment;

    private WriterOptions(boolean indent,
                          long maxOutputBytes,
                          UblWriter.DocumentType document,
                          String taxRegistrationScheme,
                          List<Registry> extensions,
                          boolean originComment) {
        this.indent = indent;
        this.maxOutputBytes = maxOutputBytes;
        this.document = document;
        this.taxRegistrationScheme = taxRegistrationScheme;
        this.extensions = List.copyOf(extensions);
        this.originComment = originComment;
    }

    /**
     * Returns the options a caller with no opinion gets: an indented document, the default
     * bound on its size, the UBL document chosen by the invoice type code, {@code FC} for
     * BT-32, no extension registries and the comment that names the writer.
     *
     * @return the defaults
     */
    public static WriterOptions defaults() {
        return DEFAULTS;
    }

    /**
     * Tells whether the document is written one element to a line.
     *
     * @return {@code true} if the output is indented, as it is by default
     */
    public boolean indent() {
        return indent;
    }

    /**
     * Returns the largest document this run may produce; sixty-four mebibytes by default.
     *
     * <p>Sixty-four mebibytes is the size of the largest semantic document the reader
     * limits of the specification, section 12.2 accept by default. A cross industry
     * invoice is longer than the semantic document it carries, so this bound is generous
     * rather than tight; it is there to stop a runaway rather than to size a buffer.
     *
     * @return the bound in bytes
     */
    public long maxOutputBytes() {
        return maxOutputBytes;
    }

    /**
     * Returns which of the two UBL documents {@link UblWriter} writes. It says nothing
     * about a cross industry invoice, which is one document.
     *
     * @return the document type, {@link UblWriter.DocumentType#AUTO} by default
     */
    public UblWriter.DocumentType document() {
        return document;
    }

    /**
     * Returns the tax registration scheme identifier the UBL writer states for BT-32.
     *
     * <p>{@code FC}, the default, is the UNTDID 1153 code for a fiscal number and it is
     * what the cross industry invoice binding of the same source model fixes for this
     * term, so a document converted from that syntax says the same thing in both.
     *
     * @return the identifier
     */
    public String taxRegistrationScheme() {
        return taxRegistrationScheme;
    }

    /**
     * Returns the extension registries the terms of the document may come from.
     *
     * <p>The writer asks each of them {@link Registry#withoutTransport()}. A value of a term
     * that a registry declaring {@code "transport": "none"} defines has no place in any
     * syntax by design, and the report names it as {@link WriteNote.Kind#TERM_BY_DESIGN}
     * with that registry, counted neither as written nor as dropped. A registry that
     * declares nothing changes nothing: its terms are written where the binding table has a
     * place for them and are losses where it has none, as the terms of a registry the writer
     * was not handed are.
     *
     * @return the registries, none by default
     */
    public List<Registry> extensions() {
        return extensions;
    }

    /**
     * Tells whether the document says in an XML comment before its first element that this
     * project wrote it, with the address of the project.
     *
     * <p>The comment is the same for every document and every version. It is no part of the
     * invoice: a schema, a Schematron and a reader do not see it.
     *
     * @return {@code true} if the comment is written, as it is by default
     */
    public boolean originComment() {
        return originComment;
    }

    /**
     * Returns these options writing one element to a line, or the whole document as one
     * line.
     *
     * @param value {@code true} to indent
     * @return the options
     */
    public WriterOptions withIndent(boolean value) {
        return new WriterOptions(value, maxOutputBytes, document, taxRegistrationScheme,
                extensions, originComment);
    }

    /**
     * Returns these options with another bound on the document this run may produce.
     *
     * @param value the bound in bytes
     * @return the options
     * @throws IllegalArgumentException if the bound is not positive
     */
    public WriterOptions withMaxOutputBytes(long value) {
        if (value <= 0) {
            throw new IllegalArgumentException("a bound on the output is positive: " + value);
        }
        return new WriterOptions(indent, value, document, taxRegistrationScheme, extensions,
                originComment);
    }

    /**
     * Returns these options writing one of the two UBL documents.
     *
     * @param value the document type
     * @return the options
     * @throws NullPointerException if {@code value} is {@code null}
     */
    public WriterOptions withDocument(UblWriter.DocumentType value) {
        return new WriterOptions(indent, maxOutputBytes,
                Objects.requireNonNull(value, "document"), taxRegistrationScheme, extensions,
                originComment);
    }

    /**
     * Returns these options with another tax registration scheme identifier for BT-32 in
     * UBL.
     *
     * <p>The semantic model says of BT-32 only that it is not the value added tax
     * identifier, and UBL requires every party tax scheme to name the tax it belongs to,
     * so a code is stated. {@code VAT} is refused: an element that carries it is BT-31 to
     * every reader of that syntax, and writing BT-32 into it would say something the
     * document does not.
     *
     * @param value the identifier
     * @return the options
     * @throws IllegalArgumentException if the identifier is blank or is {@code VAT}
     * @throws NullPointerException     if {@code value} is {@code null}
     */
    public WriterOptions withTaxRegistrationScheme(String value) {
        Objects.requireNonNull(value, "taxRegistrationScheme");
        if (value.isBlank()) {
            throw new IllegalArgumentException(
                    "a tax registration scheme identifier is not blank");
        }
        if (VAT.equals(value)) {
            throw new IllegalArgumentException("VAT is the scheme of BT-31, the value"
                    + " added tax identifier, and BT-32 is by definition a"
                    + " registration for another tax");
        }
        return new WriterOptions(indent, maxOutputBytes, document, value, extensions,
                originComment);
    }

    /**
     * Returns these options with the extension registries the terms of the document may
     * come from, replacing any named before.
     *
     * <p>Hand over the extension registries themselves, as {@code Registry.b2cExtension()}
     * returns one, and not a registry combined with them: the declaration that terms do
     * not travel belongs to the file that defines them, and a combination declares
     * nothing of its own.
     *
     * @param value the registries
     * @return the options
     * @throws NullPointerException if {@code value} is or holds {@code null}
     */
    public WriterOptions withExtensions(Collection<Registry> value) {
        return new WriterOptions(indent, maxOutputBytes, document, taxRegistrationScheme,
                List.copyOf(Objects.requireNonNull(value, "extensions")), originComment);
    }

    /**
     * Returns these options with or without the comment that names the writer.
     *
     * @param value {@code true} to write the comment
     * @return the options
     */
    public WriterOptions withOriginComment(boolean value) {
        return new WriterOptions(indent, maxOutputBytes, document, taxRegistrationScheme,
                extensions, value);
    }

    /**
     * Returns the value this run writes for one convention of a binding table: the value
     * of the table, unless the convention names a setting of these options.
     *
     * @param option the setting the convention names, or {@code null} where it names none
     * @param value  the value the binding table states
     * @return the value to write
     * @throws BindingFormatException if the convention names a setting these options do
     *                                not carry
     */
    String conventionValue(String option, String value) {
        if (option == null) {
            return value;
        }
        if (TAX_REGISTRATION_SCHEME.equals(option)) {
            return taxRegistrationScheme;
        }
        throw BindingFormatException.ofTable("a convention of a binding table names the writer"
                + " setting " + option + ", which these options do not carry");
    }

    /**
     * Tells whether another object is options with the same members.
     *
     * @param other the object to compare with
     * @return {@code true} if every member is equal
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof WriterOptions that
                && indent == that.indent
                && maxOutputBytes == that.maxOutputBytes
                && document == that.document
                && taxRegistrationScheme.equals(that.taxRegistrationScheme)
                && extensions.equals(that.extensions)
                && originComment == that.originComment;
    }

    /**
     * Returns a hash code consistent with {@link #equals(Object)}.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(indent, maxOutputBytes, document, taxRegistrationScheme,
                extensions, originComment);
    }

    /**
     * Returns the options as one line, which is what a message about them needs.
     *
     * @return a one-line description
     */
    @Override
    public String toString() {
        List<String> editions = new ArrayList<>();
        for (Registry registry : extensions) {
            editions.add(registry.edition());
        }
        return "WriterOptions[indent=" + indent + ", maxOutputBytes=" + maxOutputBytes
                + ", document=" + document + ", taxRegistrationScheme="
                + taxRegistrationScheme + ", extensions=" + editions
                + ", originComment=" + originComment + "]";
    }
}

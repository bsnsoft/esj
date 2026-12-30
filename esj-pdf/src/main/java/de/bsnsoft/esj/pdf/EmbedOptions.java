package de.bsnsoft.esj.pdf;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.sign.InvoiceSigner;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What {@link FacturX#embed} writes and what it is willing to spend.
 *
 * <p>The first two are written into the file and a consumer reads them there: the
 * profile becomes the XMP property {@code ConformanceLevel}, and the flavour decides the
 * name of the embedded file, the {@code DocumentFileName} property, the namespace of the
 * XMP extension schema and its {@code Version} — the three that {@link HybridFlavour}
 * keeps together because no specification lets a producer mix them. The next two are
 * this run's own business: the bounds the input is opened under, and a PDF/A validator
 * the caller may lend for the run.
 *
 * <p>The profile is one of the four that are EN 16931 invoices. MINIMUM and BASIC WL are
 * not — the first carries little more than the totals and the second carries no invoice
 * line — so a document of this project is never one of them and this module does not
 * write the claim.
 *
 * <p>The fifth is a fact only the caller knows: the extension registries the terms of the
 * document come from. The writer of the attachment is handed them, so that a value of a
 * term whose registry declares {@code "transport": "none"} is reported as left behind by
 * design rather than as a loss, as {@code WriterOptions.extensions()} says.
 *
 * <p>The sixth is the comment at the top of the attachment that names this project. It says
 * nothing about the invoice and may be left out.
 *
 * <p>The last is a signer, a preview: the attachment is signed as the last step before it goes
 * into the file, because a signature is over the bytes the recipient takes out of it.
 *
 * <p>Instances are immutable; every {@code with} method returns new options.
 */
public final class EmbedOptions {

    private static final EmbedOptions DEFAULTS = new EmbedOptions(FacturXProfile.EN_16931,
            HybridFlavour.FACTUR_X_1_0, PdfLimits.defaults(), Optional.empty(), List.of(),
            true, Optional.empty());

    private final FacturXProfile profile;
    private final HybridFlavour flavour;
    private final PdfLimits limits;
    private final Optional<PdfaCheck> check;
    private final List<Registry> extensions;
    private final boolean originComment;
    private final Optional<InvoiceSigner> signer;

    private EmbedOptions(FacturXProfile profile,
                         HybridFlavour flavour,
                         PdfLimits limits,
                         Optional<PdfaCheck> check,
                         List<Registry> extensions,
                         boolean originComment,
                         Optional<InvoiceSigner> signer) {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(flavour, "flavour");
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(check, "check");
        extensions = List.copyOf(Objects.requireNonNull(extensions, "extensions"));
        if (!profile.isEn16931Invoice()) {
            throw new IllegalArgumentException("the profile "
                    + Messages.quoted(profile.conformanceLevel()) + " is not an EN 16931"
                    + " invoice, and this module embeds no other kind");
        }
        this.profile = profile;
        this.flavour = flavour;
        this.limits = limits;
        this.check = check;
        this.extensions = extensions;
        this.originComment = originComment;
        this.signer = signer;
    }

    /**
     * Returns the defaults: the profile EN 16931, the flavour Factur-X 1.0, the default
     * limits, the declaration of the input taken as it is written, no extension registry, and
     * the comment that names the writer.
     *
     * @return the defaults
     */
    public static EmbedOptions defaults() {
        return DEFAULTS;
    }

    /**
     * Returns what the embedded invoice is called, which is the flavour's own name for
     * it.
     *
     * @return the attachment name
     */
    public String attachmentName() {
        return flavour.attachmentName();
    }

    /**
     * Returns these options with another profile.
     *
     * @param value the profile
     * @return the options
     * @throws IllegalArgumentException if the profile is not an EN 16931 invoice
     * @throws NullPointerException     if {@code value} is {@code null}
     */
    public EmbedOptions withProfile(FacturXProfile value) {
        return new EmbedOptions(value, flavour, limits, check, extensions, originComment,
                signer);
    }

    /**
     * Returns these options with another container flavour, which changes the attachment
     * name and the XMP schema together.
     *
     * @param value the flavour
     * @return the options
     * @throws NullPointerException if {@code value} is {@code null}
     */
    public EmbedOptions withFlavour(HybridFlavour value) {
        return new EmbedOptions(profile, value, limits, check, extensions, originComment,
                signer);
    }

    /**
     * Returns these options with other limits on the input.
     *
     * @param value the limits
     * @return the options
     * @throws NullPointerException if {@code value} is {@code null}
     */
    public EmbedOptions withLimits(PdfLimits value) {
        return new EmbedOptions(profile, flavour, value, check, extensions, originComment,
                signer);
    }

    /**
     * Returns these options with a PDF/A validator for the input, so that the run rests
     * on a validation rather than on what the input declares about itself.
     *
     * @param value the validator
     * @return the options
     * @throws NullPointerException if {@code value} is {@code null}
     */
    public EmbedOptions withCheck(PdfaCheck value) {
        return new EmbedOptions(profile, flavour, limits,
                Optional.of(Objects.requireNonNull(value, "value")), extensions, originComment,
                signer);
    }

    /**
     * Returns these options with the extension registries the terms of the document come
     * from, replacing any given before.
     *
     * <p>Hand over the extension registries themselves, as {@code Registry.b2cExtension()}
     * returns one, and not a registry combined with them: the declaration that terms do not
     * travel belongs to the file that defines them.
     *
     * @param value the registries
     * @return the options
     * @throws NullPointerException if {@code value} is or holds {@code null}
     */
    public EmbedOptions withExtensions(Collection<Registry> value) {
        return new EmbedOptions(profile, flavour, limits, check,
                List.copyOf(Objects.requireNonNull(value, "value")), originComment, signer);
    }

    /**
     * Returns these options with or without the comment that names the writer at the top of
     * the embedded invoice, {@code WriterOptions.withOriginComment}.
     *
     * @param value {@code true} to write the comment
     * @return the options
     */
    public EmbedOptions withOriginComment(boolean value) {
        return new EmbedOptions(profile, flavour, limits, check, extensions, value, signer);
    }

    /**
     * Returns these options with a signer for the embedded invoice. The signature is over the
     * embedded XML; the pages of the PDF are not covered by it.
     *
     * <p>A signature carries the time of signing, so two runs give two files unless
     * {@link InvoiceSigner#withClock} fixes it.
     *
     * @param value the signer
     * @return the options
     * @throws NullPointerException if {@code value} is {@code null}
     */
    @Preview
    public EmbedOptions withSigner(InvoiceSigner value) {
        return new EmbedOptions(profile, flavour, limits, check, extensions, originComment,
                Optional.of(Objects.requireNonNull(value, "value")));
    }

    /**
     * Returns the profile the invoice is written in, which the specification identifier of
     * the document has to name as well.
     *
     * @return the profile the invoice is written in, which the specification identifier
     */
    public FacturXProfile profile() {
        return profile;
    }

    /**
     * Returns the container specification the file declares itself under.
     *
     * @return the container specification the file declares itself under
     */
    public HybridFlavour flavour() {
        return flavour;
    }

    /**
     * Returns what opening the input PDF may cost.
     *
     * @return what opening the input PDF may cost
     */
    public PdfLimits limits() {
        return limits;
    }

    /**
     * Returns a PDF/A validator for the input, or an empty optional to go by what the
     * input declares about itself.
     *
     * @return a PDF/A validator for the input
     */
    public Optional<PdfaCheck> check() {
        return check;
    }

    /**
     * Returns the extension registries the terms of the document come from, none by
     * default.
     *
     * @return the extension registries the terms of the document come from, none by default
     */
    public List<Registry> extensions() {
        return extensions;
    }

    /**
     * Tells whether the embedded invoice starts with an XML comment that names this project.
     * It is no part of the invoice: a schema, a Schematron and a reader do not see it.
     *
     * @return {@code true} if the comment is written, as it is by default
     */
    public boolean originComment() {
        return originComment;
    }

    /**
     * Returns the signer of the embedded invoice, or an empty optional where it is not signed,
     * as by default.
     *
     * @return the signer
     */
    @Preview
    public Optional<InvoiceSigner> signer() {
        return signer;
    }

    /**
     * Tells whether another object is of this class and has equal components.
     *
     * @param other the object to compare with
     * @return {@code true} if every component is equal
     */
    @Override
    public boolean equals(Object other) {
        return other instanceof EmbedOptions that
                && Objects.equals(profile, that.profile)
                && Objects.equals(flavour, that.flavour)
                && Objects.equals(limits, that.limits)
                && Objects.equals(check, that.check)
                && Objects.equals(extensions, that.extensions)
                && originComment == that.originComment
                && signer.equals(that.signer);
    }

    /**
     * Returns a hash code consistent with {@link #equals(Object)}, combined as a record
     * combines the hash codes of its components.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        int hash = 0;
        hash = 31 * hash + Objects.hashCode(profile);
        hash = 31 * hash + Objects.hashCode(flavour);
        hash = 31 * hash + Objects.hashCode(limits);
        hash = 31 * hash + Objects.hashCode(check);
        hash = 31 * hash + Objects.hashCode(extensions);
        hash = 31 * hash + Boolean.hashCode(originComment);
        hash = 31 * hash + signer.hashCode();
        return hash;
    }

    /**
     * Returns the components as one line, in the form a record writes itself.
     *
     * @return a one-line description
     */
    @Override
    public String toString() {
        return "EmbedOptions[profile=" + profile
                + ", flavour=" + flavour
                + ", limits=" + limits
                + ", check=" + check
                + ", extensions=" + extensions
                + ", originComment=" + originComment
                + ", signer=" + signer
                + "]";
    }
}

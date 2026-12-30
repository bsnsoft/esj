package de.bsnsoft.esj.cli;

import com.fasterxml.jackson.core.JsonGenerator;
import de.bsnsoft.esj.internal.report.Phrase;
import de.bsnsoft.esj.internal.report.Text;
import de.bsnsoft.esj.internal.report.ValidationOutcome.Block;
import de.bsnsoft.esj.internal.report.ValidationOutcome.Row;
import de.bsnsoft.esj.render.internal.ViewPage;
import de.bsnsoft.esj.sign.SignatureReason;
import de.bsnsoft.esj.sign.SignatureResult;
import de.bsnsoft.esj.sign.SignatureStatus;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What the check of a domain signature came to, in the forms a run writes it: lines for a
 * person, a member of the JSON report, a block of the report file, and a line of the page
 * {@code esj view} writes.
 *
 * <p>Every form names the domain that signed. A signature shows nothing but that, and the
 * reader is the one who knows which domain the supplier has.
 *
 * @param result what the check found
 * @param pdf    whether the XML was taken out of a PDF, whose pages the signature is not about
 */
record SignatureOutcome(SignatureResult result, boolean pdf) {

    private static final String NO_SELLER_DOMAIN = "none in the invoice";

    /** The column the value of a row begins in, as in the other blocks of the report. */
    private static final int ROW_WIDTH = 29;

    /** Writes the lines a person reads, under the verdict. */
    void text(Console console) {
        console.line();
        console.line("Signature:        " + result.status().token() + " — " + result.message());
        signer().ifPresent(signer -> row(console, proven() ? "Signed by:" : "Named as signer:",
                signer));
        if (showsSeller()) {
            row(console, "Seller's e-mail domain:", seller().orElse(NO_SELLER_DOMAIN));
        }
        if (pdf) {
            row(console, "Checked:",
                    "the XML inside the PDF; a signature does not cover the pages");
        }
        if (proven()) {
            console.line("  A signature shows which domain signed the file, not that this domain"
                    + " is the supplier:");
            console.line("  compare it with the domain you know.");
        }
    }

    private static void row(Console console, String label, String value) {
        console.line("  " + label + " ".repeat(Math.max(1, ROW_WIDTH - 2 - label.length()))
                + value);
    }

    /** Writes the member {@code signature} of the JSON report. */
    void json(JsonGenerator generator) throws IOException {
        generator.writeObjectFieldStart("signature");
        generator.writeStringField("status", result.status().token());
        generator.writeStringField("domain", result.domain().orElse(null));
        generator.writeStringField("selector", result.selector().orElse(null));
        generator.writeStringField("time", result.time().map(Object::toString).orElse(null));
        generator.writeArrayFieldStart("sellerDomains");
        for (String domain : result.sellerDomains()) {
            generator.writeString(domain);
        }
        generator.writeEndArray();
        generator.writeStringField("reason", result.message());
        generator.writeEndObject();
    }

    /** Returns what the page of {@code esj view} says about it. */
    ViewPage.Signature view() {
        ViewPage.Signature.Kind kind = switch (result.reason()) {
            case ALL_SIGNED, ALL_SIGNED_DATED_EARLIER, NAMES_ANOTHER ->
                    ViewPage.Signature.Kind.MISSING;
            case SIGNED_BY_ANOTHER -> ViewPage.Signature.Kind.BY_ANOTHER;
            case NO_ANSWER, OUT_OF_TIME -> ViewPage.Signature.Kind.NO_ANSWER;
            case ADDRESS_UNREADABLE -> ViewPage.Signature.Kind.ADDRESS_UNREADABLE;
            default -> switch (result.status()) {
                case INTACT -> ViewPage.Signature.Kind.SIGNED;
                case BROKEN -> ViewPage.Signature.Kind.BROKEN;
                case KEY_UNKNOWN -> ViewPage.Signature.Kind.KEY_UNKNOWN;
                case KEY_NOT_VALID -> ViewPage.Signature.Kind.KEY_NOT_VALID;
                case UNSIGNED -> ViewPage.Signature.Kind.UNSIGNED;
                case MISSING, NOT_CHECKED -> ViewPage.Signature.Kind.NOT_CHECKED;
            };
        };
        // The domain that says it signs every invoice can be a parent of the seller's, so it
        // is the one the reason names. Beside a sound signature those are told it does not
        // speak for, and without one all of them: a forger names an address of his own.
        Optional<String> seller = switch (kind) {
            case MISSING, BY_ANOTHER -> Optional.of(result.arguments().get(0));
            case SIGNED, UNSIGNED -> joined(result.otherSellerDomains());
            default -> Optional.empty();
        };
        return new ViewPage.Signature(kind, result.domain(), seller, pdf);
    }

    /** Returns the block of the report file. */
    Block block() {
        List<Row> rows = new ArrayList<>();
        rows.add(row(Phrase.ROW_SIGNATURE, Text.of(
                Phrase.valueOf("SIGNATURE_" + result.reason().name()),
                result.arguments().toArray(String[]::new))));
        if (result.domain().isPresent()) {
            rows.add(row(proven() ? Phrase.ROW_SIGNED_BY : Phrase.ROW_SIGNER_NAMED,
                    Text.of(Phrase.SIGNATURE_SIGNER, result.domain().get(),
                            result.selector().orElseThrow(),
                            result.time().orElseThrow().toString())));
        }
        if (showsSeller()) {
            rows.add(row(Phrase.ROW_SELLER_DOMAINS, seller().map(Text::words)
                    .orElseGet(() -> Text.of(Phrase.SIGNATURE_SELLER_NONE))));
        }
        if (pdf) {
            rows.add(row(Phrase.ROW_SIGNATURE_COVERS, Text.of(Phrase.SIGNATURE_PAGES)));
        }
        if (proven()) {
            rows.add(row(Phrase.ROW_SIGNATURE_MEANING, Text.of(Phrase.SIGNATURE_MEANING)));
        }
        return new Block(Block.Kind.SIGNATURE, rows, List.of());
    }

    private static Row row(Phrase label, Text detail) {
        return new Row(Text.of(label), Row.Status.STATED, 0, 0, Optional.of(detail));
    }

    /** Tells whether the named domain signed these bytes, whatever else is to be said. */
    private boolean proven() {
        return result.status() == SignatureStatus.INTACT
                || result.reason() == SignatureReason.SIGNED_BY_ANOTHER;
    }

    private Optional<String> signer() {
        return result.domain().map(domain -> domain + ", key "
                + result.selector().orElseThrow() + ", " + result.time().orElseThrow());
    }

    /** Tells whether the seller's domains are a row: beside a signature they are not equal to. */
    private boolean showsSeller() {
        return result.domain().isPresent()
                && !result.sellerDomains().equals(List.of(result.domain().get()));
    }

    private Optional<String> seller() {
        return joined(result.sellerDomains());
    }

    private static Optional<String> joined(List<String> domains) {
        return domains.isEmpty() ? Optional.empty() : Optional.of(String.join(", ", domains));
    }
}

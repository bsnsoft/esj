package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticType;
import de.bsnsoft.esj.SemanticValue;
import de.bsnsoft.esj.model.Registry;
import de.bsnsoft.esj.model.Term;
import de.bsnsoft.esj.render.RenderLanguage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What an invoice says about itself in a few words — seller and buyer, type, number, date,
 * amount due — read from the document and written as the letter writes them.
 */
final class InvoiceFacts {

    private final SemanticDocument document;
    private final Registry registry;
    private final RenderLanguage language;

    InvoiceFacts(SemanticDocument document, Registry registry, RenderLanguage language) {
        this.document = document;
        this.registry = registry;
        this.language = language;
    }

    /** Returns the type of the document by name, where it is not a plain invoice. */
    Optional<String> kind() {
        String code = content("/BT-3");
        if (code.isEmpty() || "380".equals(code)) {
            return Optional.empty();
        }
        return Optional.of(codeList("BT-3").flatMap(DisplayNames.CodeList::of)
                .flatMap(list -> DisplayNames.of(list, code, language))
                .orElse(code));
    }

    /** Returns who the invoice is from and to whom it goes. */
    String parties() {
        return orAbsent(content("/BG-4/BT-27")) + " → " + orAbsent(content("/BG-7/BT-44"));
    }

    /** Returns the name of the seller, or empty. */
    String seller() {
        return content("/BG-4/BT-27");
    }

    /** Returns the name of the buyer, or empty. */
    String buyer() {
        return content("/BG-7/BT-44");
    }

    /**
     * Returns the facts in one quiet line: seller, number, date and amount due, each where
     * the invoice states it.
     */
    String line() {
        List<String> parts = new ArrayList<>();
        for (String part : List.of(seller(), number(), date(), due())) {
            if (!part.isEmpty()) {
                parts.add(part);
            }
        }
        return String.join(" · ", parts);
    }

    String number() {
        return content("/BT-1");
    }

    String date() {
        return formatted("/BT-2", SemanticType.DATE);
    }

    /** Returns the amount the invoice closes with, the currency of the document behind it. */
    String due() {
        String amount = formatted("/BG-22/BT-115", SemanticType.AMOUNT);
        if (amount.isEmpty()) {
            return "";
        }
        String currency = content("/BT-5");
        return currency.isEmpty() ? amount : amount + "\u00a0" + currency;
    }

    /** Tells whether the document is a credit note, as the letter tells it. */
    boolean creditNote() {
        return LetterLayout.CREDIT_NOTES.contains(content("/BT-3"));
    }

    private String content(String path) {
        return document.value(SemanticPath.of(path)).map(SemanticValue::content)
                .map(ReportContent::plain).map(Characters::oneLine).orElse("");
    }

    private String formatted(String path, SemanticType type) {
        String value = content(path);
        return value.isEmpty() ? "" : Formats.value(type, value, language);
    }

    private Optional<String> codeList(String termId) {
        return registry == null ? Optional.empty()
                : registry.term(termId).flatMap(Term::codeList);
    }

    private String orAbsent(String value) {
        return value.isEmpty() ? ViewWord.ABSENT.in(language) : value;
    }
}

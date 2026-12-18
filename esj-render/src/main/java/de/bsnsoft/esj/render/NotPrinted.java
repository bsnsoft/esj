package de.bsnsoft.esj.render;

import de.bsnsoft.esj.SemanticPath;
import java.util.Objects;

/**
 * A value of the document that stands nowhere on the pages of a rendering, and why.
 *
 * @param path   the semantic path of the value
 * @param reason why the layout leaves it out
 */
public record NotPrinted(SemanticPath path, Reason reason) {

    /**
     * Why a layout leaves a value out. Every constant is one group of the closed list
     * {@code docs/letter-layout.md} prints; a later release may add one.
     */
    public enum Reason {

        /**
         * The value is there for the programs that send and check the invoice: the business
         * process (BT-23), the specification the document follows (BT-24) and the buyer's
         * electronic address (BT-49).
         */
        TECHNICAL,

        /**
         * The value is about the buyer's own organization, which the buyer knows: its legal
         * registration identifier (BT-47) and its contact (BT-56, BT-57, BT-58).
         */
        BUYER_ORGANIZATION
    }

    /**
     * Checks the members.
     *
     * @param path   the semantic path of the value
     * @param reason why the layout leaves it out
     * @throws NullPointerException if one is {@code null}
     */
    public NotPrinted {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(reason, "reason");
    }
}

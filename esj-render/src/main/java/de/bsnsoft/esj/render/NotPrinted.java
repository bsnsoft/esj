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
         * process (BT-23), the specification the document follows (BT-24), the buyer's
         * electronic address (BT-49), and a code whose meaning the page says in the sender's
         * own words: of a VAT exemption reason (BT-121 beside BT-120), of the reason of an
         * allowance or a charge (BT-98, BT-105, BT-140, BT-145 beside BT-97, BT-104, BT-139,
         * BT-144), and of the subject of a note (BT-21 beside BT-22).
         */
        TECHNICAL,

        /**
         * The value is a sum of zero: of the allowances (BT-107), of the charges (BT-108), the
         * paid amount (BT-113) or the rounding amount (BT-114). The totals leave its row out.
         */
        ZERO,

        /**
         * The value is about the buyer's own organization, which the buyer knows: its legal
         * registration identifier (BT-47) and its contact (BT-56, BT-57, BT-58).
         */
        BUYER_ORGANIZATION,

        /**
         * The value is a detail of the seller, and the template says that the letterhead
         * prints those ({@code "sellerDetails": "none"}): the trade name (BT-28), the
         * identifiers (BT-29, BT-30), the legal information (BT-33), the electronic address
         * (BT-34), the subdivision and the country (BT-39, BT-40) and the contact (BT-41,
         * BT-42, BT-43). The layout has not seen the letterhead and cannot say whether it
         * does. The seller's name and address are on the page either way.
         */
        LETTERHEAD,

        /**
         * The value is the net unit price of a line (BT-146) or the quantity it is a price for
         * (BT-149, BT-150), and the template gives its column to a figure the buyer was shown
         * ({@code "replaces": true}). The net amount of the line is on the page either way.
         */
        REPLACED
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

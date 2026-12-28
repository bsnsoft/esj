package de.bsnsoft.esj.render.internal;

import de.bsnsoft.esj.render.RenderLanguage;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * What a template says about the columns the layout gives the table of invoice lines: what a
 * column is called, and how wide it is against the others.
 *
 * <p>The columns, their order and their figures are the layout's. A sender decides the words
 * over them, because a header that fits a table of six columns does not fit one of seven: a
 * column that a template calls <i>net</i> takes the room of its figures, and one called
 * <i>Unit price, net (EUR)</i> wraps. A label stands in the header as it is written, without
 * the currency the layout would put behind its own.
 *
 * @param looks the columns the template says something about
 */
record LineColumns(Map<Column, Look> looks) {

    /** The widest a column may be asked to be, against the others. */
    static final float MAX_WIDTH = 100f;

    /** A column the layout gives the table of invoice lines. */
    enum Column {

        /** The identifier of the line, BT-126. */
        LINE("line"),

        /** The name of the item, BT-153, with everything that hangs under the row. */
        ITEM("item"),

        /** The invoiced quantity BT-129 with its unit. */
        QUANTITY("quantity"),

        /** The net unit price, BT-146. */
        UNIT_PRICE("unitPrice"),

        /** The VAT category and rate, BT-151 and BT-152. */
        VAT("vat"),

        /** The net amount of the line, BT-131. */
        NET_AMOUNT("netAmount");

        private final String token;

        Column(String token) {
            this.token = token;
        }

        /** Returns the word a template names this column by. */
        String token() {
            return token;
        }
    }

    /**
     * What a template says about one column.
     *
     * @param labels what the column is called, per language; a language left out keeps the
     *               word of the layout
     * @param width  how wide it is against the others, or {@code null} to keep the
     *               proportion of the layout
     */
    record Look(Map<RenderLanguage, String> labels, Float width) {

        /**
         * Checks the members.
         *
         * @throws NullPointerException if the labels are {@code null}
         */
        Look {
            labels = Map.copyOf(labels);
        }
    }

    /**
     * Checks the member.
     *
     * @throws NullPointerException if the map, or something in it, is {@code null}
     */
    LineColumns {
        Objects.requireNonNull(looks, "looks");
        Map<Column, Look> copy = new EnumMap<>(Column.class);
        copy.putAll(looks);
        looks = Map.copyOf(copy);
    }

    /** Returns the columns as the layout has them. */
    static LineColumns defaults() {
        return new LineColumns(Map.of());
    }

    /**
     * Returns what a column is called.
     *
     * @param column   the column
     * @param language the language of the rendering
     * @return the label, or {@code null} where the template leaves it to the layout
     */
    String label(Column column, RenderLanguage language) {
        Look look = looks.get(column);
        return look == null ? null : look.labels().get(language);
    }

    /**
     * Returns how wide a column is against the others.
     *
     * @param column the column
     * @param layout the proportion the layout gives it
     * @return the proportion
     */
    float width(Column column, float layout) {
        Look look = looks.get(column);
        return look == null || look.width() == null ? layout : look.width();
    }
}

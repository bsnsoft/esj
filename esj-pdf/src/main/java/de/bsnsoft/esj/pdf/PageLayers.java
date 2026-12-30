package de.bsnsoft.esj.pdf;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;

/**
 * Which layers of a document a viewer shows when it opens the file (PDF 32000-1, 8.11).
 *
 * <p>Text on a layer that is switched off is not on the page. What a person switches on
 * afterwards, and the expressions a layer may be bound to, are not looked at.
 */
final class PageLayers {

    private static final COSName OC_PROPERTIES = COSName.OCPROPERTIES;
    private static final COSName BASE_STATE = COSName.getPDFName("BaseState");
    private static final COSName OFF = COSName.OFF;
    private static final COSName ON = COSName.getPDFName("ON");
    private static final COSName OCGS = COSName.getPDFName("OCGs");
    private static final COSName MEMBERSHIP = COSName.getPDFName("OCMD");

    /** The most layers one document is asked about. */
    private static final int MAX_LAYERS = 10_000;

    private final Set<COSDictionary> exceptions;
    private final boolean shownByDefault;

    private PageLayers(Set<COSDictionary> exceptions, boolean shownByDefault) {
        this.exceptions = exceptions;
        this.shownByDefault = shownByDefault;
    }

    static PageLayers of(COSDictionary catalog) {
        Set<COSDictionary> exceptions = Collections.newSetFromMap(new IdentityHashMap<>());
        COSDictionary properties = catalog.getCOSDictionary(OC_PROPERTIES);
        COSDictionary state = properties == null ? null
                : properties.getCOSDictionary(COSName.D);
        boolean shown = state == null || !OFF.equals(state.getCOSName(BASE_STATE));
        COSArray listed = state == null ? null : state.getCOSArray(shown ? OFF : ON);
        for (int i = 0; listed != null && i < Math.min(MAX_LAYERS, listed.size()); i++) {
            if (listed.getObject(i) instanceof COSDictionary layer) {
                exceptions.add(layer);
            }
        }
        return new PageLayers(exceptions, shown);
    }

    /**
     * Tells whether what belongs to a layer is hidden.
     *
     * @param layer the layer or the group of layers, as the page refers to it
     * @return {@code true} if a viewer does not show it
     */
    boolean hidden(COSBase layer) {
        if (!(layer instanceof COSDictionary dictionary)) {
            return false;
        }
        if (!MEMBERSHIP.equals(dictionary.getCOSName(COSName.TYPE))) {
            return exceptions.contains(dictionary) == shownByDefault;
        }
        COSBase members = dictionary.getDictionaryObject(OCGS);
        if (members instanceof COSDictionary one) {
            return exceptions.contains(one) == shownByDefault;
        }
        if (!(members instanceof COSArray several) || several.size() == 0) {
            return false;
        }
        // Shown where any of them is, which is what the entry means unless it says more.
        for (int i = 0; i < Math.min(MAX_LAYERS, several.size()); i++) {
            if (several.getObject(i) instanceof COSDictionary one
                    && exceptions.contains(one) != shownByDefault) {
                return false;
            }
        }
        return true;
    }
}

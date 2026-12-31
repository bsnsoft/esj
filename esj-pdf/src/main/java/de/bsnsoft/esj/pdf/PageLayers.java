package de.bsnsoft.esj.pdf;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;

/**
 * Which layers of a document a viewer shows when it opens the file (PDF 32000-1, 8.11).
 *
 * <p>Text on a layer that is switched off is not on the page. Text may also be bound to a
 * group of layers, by a word for how many of them have to be on or by an expression over
 * them. A group that is malformed, and one that takes more to evaluate than anybody needs,
 * hides nothing. What a person switches on afterwards is not looked at, and neither is the
 * use a layer is meant for, such as the screen or the printer.
 */
final class PageLayers {

    private static final COSName BASE_STATE = COSName.getPDFName("BaseState");
    private static final COSName OFF = COSName.OFF;
    private static final COSName ON = COSName.getPDFName("ON");
    private static final COSName OCGS = COSName.getPDFName("OCGs");
    private static final COSName LAYER = COSName.getPDFName("OCG");
    private static final COSName MEMBERSHIP = COSName.getPDFName("OCMD");
    private static final COSName EXPRESSION = COSName.getPDFName("VE");

    /** The most layers one document is asked about. */
    private static final int MAX_LAYERS = 10_000;

    /** How deep the expression of a group may nest. */
    private static final int MAX_DEPTH = 32;

    /** How many layers and operators all groups of a document may be asked about together. */
    private static final int MAX_STEPS = 100_000;

    private final Set<COSDictionary> listed;
    private final Set<COSDictionary> exceptions;
    private final boolean shownByDefault;
    private final Map<COSDictionary, Boolean> groups = new IdentityHashMap<>();
    private int steps;

    private PageLayers(Set<COSDictionary> listed, Set<COSDictionary> exceptions,
                       boolean shownByDefault) {
        this.listed = listed;
        this.exceptions = exceptions;
        this.shownByDefault = shownByDefault;
    }

    static PageLayers of(COSDictionary catalog) {
        COSDictionary properties = catalog.getCOSDictionary(COSName.OCPROPERTIES);
        COSDictionary state = properties == null ? null
                : properties.getCOSDictionary(COSName.D);
        boolean shown = state == null || !OFF.equals(state.getCOSName(BASE_STATE));
        Set<COSDictionary> exceptions = Collections.newSetFromMap(new IdentityHashMap<>());
        collect(state == null ? null : state.getCOSArray(shown ? OFF : ON), exceptions);
        Set<COSDictionary> listed = Collections.newSetFromMap(new IdentityHashMap<>());
        collect(properties == null ? null : properties.getCOSArray(OCGS), listed);
        return new PageLayers(listed, exceptions, shown);
    }

    private static void collect(COSArray layers, Set<COSDictionary> into) {
        for (int i = 0; layers != null && i < Math.min(MAX_LAYERS, layers.size()); i++) {
            if (layers.getObject(i) instanceof COSDictionary layer) {
                into.add(layer);
            }
        }
    }

    /**
     * Tells whether an object is a layer or a group of layers: it says so, or the document
     * lists it as one.
     */
    boolean isLayer(COSBase base) {
        if (!(base instanceof COSDictionary dictionary)) {
            return false;
        }
        COSName type = dictionary.getCOSName(COSName.TYPE);
        return LAYER.equals(type) || MEMBERSHIP.equals(type) || listed.contains(dictionary)
                || exceptions.contains(dictionary);
    }

    /**
     * Tells whether what belongs to a layer is hidden.
     *
     * @param layer the layer or the group of layers, as the page refers to it
     * @return {@code true} if a viewer does not show it
     */
    boolean hidden(COSBase layer) {
        if (!isLayer(layer)) {
            return false;
        }
        COSDictionary dictionary = (COSDictionary) layer;
        if (!MEMBERSHIP.equals(dictionary.getCOSName(COSName.TYPE))) {
            return !on(dictionary);
        }
        Boolean known = groups.get(dictionary);
        if (known == null) {
            Boolean shown = dictionary.getDictionaryObject(EXPRESSION) instanceof COSArray wanted
                    ? evaluated(wanted, 0) : Boolean.valueOf(counted(dictionary));
            known = Boolean.FALSE.equals(shown);
            groups.put(dictionary, known);
        }
        return known;
    }

    private boolean on(COSDictionary layer) {
        return exceptions.contains(layer) != shownByDefault;
    }

    /** Tells whether as many layers of a group are on as its word asks for. */
    private boolean counted(COSDictionary group) {
        COSBase members = group.getDictionaryObject(OCGS);
        int on = 0;
        int off = 0;
        if (members instanceof COSArray several) {
            for (int i = 0; i < several.size(); i++) {
                if (++steps > MAX_STEPS) {
                    return true;
                }
                if (several.getObject(i) instanceof COSDictionary one) {
                    on += on(one) ? 1 : 0;
                    off += on(one) ? 0 : 1;
                }
            }
        } else if (members instanceof COSDictionary one) {
            on += on(one) ? 1 : 0;
            off += on(one) ? 0 : 1;
        }
        if (on + off == 0) {
            return true;
        }
        COSName policy = group.getCOSName(COSName.P);
        return switch (policy == null ? "" : policy.getName()) {
            case "AllOn" -> off == 0;
            case "AnyOff" -> off > 0;
            case "AllOff" -> on == 0;
            // AnyOn, which is also what the entry means that is not there.
            default -> on > 0;
        };
    }

    /**
     * Evaluates an expression: an operator and what it applies to, layers and expressions.
     *
     * @return whether it holds, or {@code null} where it is none or takes too much
     */
    private Boolean evaluated(COSArray expression, int depth) {
        if (depth == MAX_DEPTH || ++steps > MAX_STEPS || expression.size() < 2
                || !(expression.getObject(0) instanceof COSName operator)) {
            return null;
        }
        boolean and = "And".equals(operator.getName());
        boolean not = "Not".equals(operator.getName());
        if (!and && !not && !"Or".equals(operator.getName()) || not && expression.size() != 2) {
            return null;
        }
        boolean all = true;
        boolean any = false;
        for (int i = 1; i < expression.size(); i++) {
            COSBase operand = expression.getObject(i);
            Boolean holds = ++steps > MAX_STEPS ? null
                    : operand instanceof COSArray inner ? evaluated(inner, depth + 1)
                    : operand instanceof COSDictionary layer ? Boolean.valueOf(on(layer)) : null;
            if (holds == null) {
                return null;
            }
            all &= holds;
            any |= holds;
        }
        return not ? !any : and ? all : any;
    }
}

package de.bsnsoft.esj.xr;

import de.bsnsoft.esj.xml.InvoiceSyntax;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.sf.saxon.s9api.Axis;
import net.sf.saxon.s9api.XdmNode;
import net.sf.saxon.s9api.XdmNodeKind;
import net.sf.saxon.s9api.XdmSequenceIterator;

/**
 * The identification schemes a cross industry invoice writes beside an identifier instead of
 * on it, which the stylesheet does not carry.
 *
 * <p>CII writes the invoiced object identifier (BT-18) and the invoice line object identifier
 * (BT-128) as {@code ram:IssuerAssignedID} of a referenced document whose type code is
 * {@code 130}, and their scheme as the sibling {@code ram:ReferenceTypeCode} ({@code VN},
 * {@code ABZ}, {@code AWR} …). The stylesheet writes a scheme only where the matched element
 * carries a {@code schemeID} of its own, which that element never does, so the scheme was
 * lost on the XSLT path while the streaming reader, which follows the binding table and its
 * flag {@code scheme-as-sibling-element}, kept it. A UBL document writes both schemes as
 * {@code @schemeID}, which the stylesheet carries.
 *
 * <p>The mapper finds the scheme by the {@code xr:src} attribute the stylesheet writes on
 * every element of the XR representation: the path of the source element, one step per
 * ancestor, with a position where an element has siblings of the same name. This class
 * computes the same path for each identifier that has a scheme beside it, so the lookup is
 * one map access per identifier. A document without such a scheme costs one walk over the
 * referenced documents of the header and of each line and nothing else.
 */
final class XrSiblingSchemes {

    private static final List<String> HEADER = List.of(
            "SupplyChainTradeTransaction", "ApplicableHeaderTradeAgreement");

    private static final List<String> LINE_SETTLEMENT = List.of(
            "SupplyChainTradeTransaction", "IncludedSupplyChainTradeLineItem",
            "SpecifiedLineTradeSettlement");

    private static final String DOCUMENT = "AdditionalReferencedDocument";

    private static final String OBJECT_TYPE = "130";

    private XrSiblingSchemes() {
        throw new AssertionError("no instances");
    }

    /**
     * Returns the scheme of each identifier that states one beside it, by the source path the
     * stylesheet writes into {@code xr:src}.
     *
     * @param root   the root element of the document the stylesheet was given
     * @param syntax the syntax of the document
     * @return the scheme by source path; empty for a document of another syntax or without
     *         such a scheme
     */
    static Map<String, String> of(XdmNode root, InvoiceSyntax syntax) {
        if (syntax != InvoiceSyntax.CII) {
            return Map.of();
        }
        Map<String, String> schemes = new HashMap<>();
        Map<XdmNode, String> steps = new HashMap<>();
        collect(XrCoverage.along(List.of(root), HEADER), schemes, steps);
        collect(XrCoverage.along(List.of(root), LINE_SETTLEMENT), schemes, steps);
        return schemes;
    }

    private static void collect(List<XdmNode> parents, Map<String, String> schemes,
                                Map<XdmNode, String> steps) {
        for (XdmNode parent : parents) {
            for (XdmNode reference : XrCoverage.along(List.of(parent), List.of(DOCUMENT))) {
                String type = text(reference, "TypeCode");
                String scheme = text(reference, "ReferenceTypeCode");
                if (!OBJECT_TYPE.equals(type) || scheme == null || scheme.isEmpty()) {
                    continue;
                }
                for (XdmNode id : XrCoverage.along(List.of(reference),
                        List.of("IssuerAssignedID"))) {
                    schemes.put(path(id, steps), scheme);
                }
            }
        }
    }

    private static String text(XdmNode element, String child) {
        List<XdmNode> found = XrCoverage.along(List.of(element), List.of(child));
        return found.isEmpty() ? null : found.get(0).getStringValue().strip();
    }

    /**
     * Returns the path the stylesheet writes for an element: for each ancestor and the element
     * itself a slash, the lexical name and, where a sibling of the same name exists, the
     * position among them.
     *
     * <p>The steps of all children of a parent are taken in one pass and kept, so a document
     * with a scheme on every one of many lines costs one pass over the lines and not one per
     * line.
     */
    static String path(XdmNode element, Map<XdmNode, String> steps) {
        List<String> parts = new ArrayList<>();
        for (XdmNode node = element;
             node != null && node.getNodeKind() == XdmNodeKind.ELEMENT;
             node = node.getParent()) {
            parts.add(step(node, steps));
        }
        StringBuilder path = new StringBuilder();
        for (int i = parts.size() - 1; i >= 0; i--) {
            path.append('/').append(parts.get(i));
        }
        return path.toString();
    }

    private static String step(XdmNode node, Map<XdmNode, String> steps) {
        String known = steps.get(node);
        if (known != null) {
            return known;
        }
        XdmNode parent = node.getParent();
        if (parent == null || parent.getNodeKind() != XdmNodeKind.ELEMENT) {
            return lexical(node);
        }
        List<XdmNode> children = new ArrayList<>();
        Map<String, Integer> counts = new HashMap<>();
        XdmSequenceIterator<XdmNode> siblings = parent.axisIterator(Axis.CHILD);
        while (siblings.hasNext()) {
            XdmNode sibling = siblings.next();
            if (sibling.getNodeKind() == XdmNodeKind.ELEMENT) {
                children.add(sibling);
                counts.merge(lexical(sibling), 1, Integer::sum);
            }
        }
        Map<String, Integer> seen = new HashMap<>();
        for (XdmNode child : children) {
            String name = lexical(child);
            int position = seen.merge(name, 1, Integer::sum);
            steps.put(child, counts.get(name) > 1 ? name + "[" + position + "]" : name);
        }
        return steps.get(node);
    }

    private static String lexical(XdmNode node) {
        String prefix = node.getNodeName().getPrefix();
        String local = node.getNodeName().getLocalName();
        return prefix == null || prefix.isEmpty() ? local : prefix + ":" + local;
    }
}

package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.xr.internal.XmlFrontDoor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.sf.saxon.s9api.QName;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XPathCompiler;
import net.sf.saxon.s9api.XPathExecutable;
import net.sf.saxon.s9api.XPathSelector;
import net.sf.saxon.s9api.XdmNode;
import net.sf.saxon.s9api.XdmNodeKind;

/**
 * Decides which findings of a rule set are ones of a known defect of the rule, and levels
 * them.
 *
 * <p>A finding names its node by the location the artefact reports, the full path its
 * Schematron skeleton writes: {@code /*:Invoice[namespace-uri()='…'][1]/*:…[1]}. That path
 * is walked down the document to find the node, and the condition of the defect is
 * evaluated with the node as its context item. The location comes from a document a
 * stranger wrote, so it is read only where it has exactly that form: one step per element,
 * each with a local name, a namespace in quotes and a position. It is never compiled as an
 * expression. A location of any other form names no node here, and the finding keeps the
 * level the artefact gave it. So does a finding whose condition raises an error, or whose
 * path names no node.
 */
final class KnownDefects {

    /**
     * One step of a location as the Schematron skeleton writes it, for an element in a
     * namespace, groups 1 and 2, or in none, group 3, with its position, group 4.
     */
    private static final Pattern STEP = Pattern.compile(
            "/(?:\\*:([^\\s\\[\\]/'\"@*:()=]+)\\[namespace-uri\\(\\)='([^']*)'\\]"
                    + "|([^\\s\\[\\]/'\"@*:()=]+))\\[([1-9][0-9]{0,8})\\]");

    private static final Map<String, XPathExecutable> COMPILED = new ConcurrentHashMap<>();

    private KnownDefects() {
        throw new AssertionError("no instances");
    }

    /**
     * Compiles a condition, so that a manifest with an expression that does not compile is
     * refused when it is read rather than when a document meets it.
     *
     * @param condition the expression
     * @param where     where it was read, for a message
     * @throws PackException if it does not compile
     */
    static void check(String condition, String where) {
        try {
            compile(condition);
        } catch (SaxonApiException e) {
            throw new PackException(where + " has a known defect whose condition is not an"
                    + " XPath expression: " + condition, e);
        }
    }

    /**
     * Finds the findings of one rule set that are ones of a known defect.
     *
     * @param document    the parsed document the rule set ran over
     * @param findings    what the rule set found
     * @param defects     the known defects of the pack
     * @param asPublished whether the findings keep the level of the artefact
     * @param matched     where a finding of a defect is added, as the report lists it
     * @return the findings, those of a defect levelled from fatal to a warning unless
     *         {@code asPublished} holds
     */
    static List<SyntaxFinding> apply(XdmNode document, List<SyntaxFinding> findings,
                                     List<KnownDefect> defects, boolean asPublished,
                                     List<KnownDefectFinding> matched) {
        if (defects.isEmpty()) {
            return findings;
        }
        Nodes nodes = new Nodes(document);
        List<SyntaxFinding> result = new ArrayList<>(findings.size());
        for (SyntaxFinding finding : findings) {
            Optional<KnownDefect> defect = defects.stream()
                    .filter(candidate -> candidate.concerns(finding))
                    .filter(candidate -> holds(nodes, finding.location(),
                            candidate.condition()))
                    .findFirst();
            if (defect.isEmpty()) {
                result.add(finding);
                continue;
            }
            SyntaxFinding reported = asPublished || !finding.fatal() ? finding
                    : new SyntaxFinding(finding.engine(), finding.category(), Severity.WARNING,
                            finding.flag(), finding.code(), finding.message(),
                            finding.location(), finding.line(), finding.column(),
                            finding.packId(), finding.packVersion(), finding.packRelease(),
                            finding.component());
            result.add(reported);
            matched.add(new KnownDefectFinding(reported, defect.orElseThrow()));
        }
        return result;
    }

    /**
     * Tells whether a condition holds at the node a location names.
     *
     * @param document  the document
     * @param location  the location the artefact reported
     * @param condition the condition of a defect
     * @return whether the location names an element and the condition is true there
     */
    static boolean holds(XdmNode document, String location, String condition) {
        return holds(new Nodes(document), location, condition);
    }

    private static boolean holds(Nodes nodes, String location, String condition) {
        Optional<XdmNode> node = nodes.at(location);
        if (node.isEmpty()) {
            return false;
        }
        try {
            XPathSelector test = compile(condition).load();
            test.setContextItem(node.orElseThrow());
            return test.effectiveBooleanValue();
        } catch (SaxonApiException | RuntimeException e) {
            // A condition that cannot be evaluated over this node does not hold: the finding
            // keeps the level the artefact gave it.
            return false;
        }
    }

    /**
     * Finds the elements the locations of one document name.
     *
     * <p>An invoice may have a finding on each of its lines, and counting the lines from the
     * first for each of them would take a time that grows with their square. So the children
     * of the element last walked through are kept for each depth, by name. Findings come in
     * the order of the document, so the list of the lines is made once.
     */
    private static final class Nodes {

        /** The children of one element, by name, in the order of the document. */
        private record Level(XdmNode parent, Map<QName, List<XdmNode>> children) {
        }

        private final XdmNode document;
        private final List<Level> levels = new ArrayList<>();

        Nodes(XdmNode document) {
            this.document = document;
        }

        /** Returns the element a location names, empty where it names none. */
        Optional<XdmNode> at(String location) {
            Matcher step = STEP.matcher(location);
            XdmNode node = document;
            int end = 0;
            for (int depth = 0; end < location.length(); depth++) {
                if (!step.find(end) || step.start() != end) {
                    return Optional.empty();
                }
                end = step.end();
                QName name = step.group(3) != null ? new QName(step.group(3))
                        : new QName(step.group(2), step.group(1));
                List<XdmNode> named = children(depth, node).getOrDefault(name, List.of());
                int position = Integer.parseInt(step.group(4));
                if (position > named.size()) {
                    return Optional.empty();
                }
                node = named.get(position - 1);
            }
            return node == document ? Optional.empty() : Optional.of(node);
        }

        private Map<QName, List<XdmNode>> children(int depth, XdmNode parent) {
            if (depth < levels.size() && levels.get(depth).parent().equals(parent)) {
                return levels.get(depth).children();
            }
            Map<QName, List<XdmNode>> children = new HashMap<>();
            for (XdmNode child : parent.children()) {
                if (child.getNodeKind() == XdmNodeKind.ELEMENT) {
                    children.computeIfAbsent(child.getNodeName(), name -> new ArrayList<>())
                            .add(child);
                }
            }
            levels.subList(depth, levels.size()).clear();
            levels.add(new Level(parent, children));
            return children;
        }
    }

    private static XPathExecutable compile(String expression) throws SaxonApiException {
        XPathExecutable compiled = COMPILED.get(expression);
        if (compiled != null) {
            return compiled;
        }
        XPathCompiler compiler = XmlFrontDoor.processor().newXPathCompiler();
        compiled = compiler.compile(expression);
        // The conditions of the packs of a process are a handful; a process that reads packs
        // from directories it is given keeps no more than this many of them.
        if (COMPILED.size() < 256) {
            COMPILED.putIfAbsent(expression, compiled);
        }
        return compiled;
    }
}

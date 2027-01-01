package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.xr.internal.XmlFrontDoor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XPathCompiler;
import net.sf.saxon.s9api.XPathExecutable;
import net.sf.saxon.s9api.XPathSelector;
import net.sf.saxon.s9api.XdmItem;
import net.sf.saxon.s9api.XdmNode;

/**
 * Decides which findings of a rule set are ones of a known defect of the rule, and levels
 * them.
 *
 * <p>A finding names its node by the location the artefact reports, the full path its
 * Schematron skeleton writes: {@code /*:Invoice[namespace-uri()='…'][1]/*:…[1]}. That path
 * is evaluated over the document to find the node, and the condition of the defect is
 * evaluated with the node as its context item. The location comes from a document a
 * stranger wrote, so it is read only where it has exactly that form: one step per element,
 * each with a local name, a namespace in quotes and a position. A location of any other form
 * names no node here, and the finding keeps the level the artefact gave it. So does a
 * finding whose condition raises an error, or whose path names no node or several.
 */
final class KnownDefects {

    /**
     * One step of a location as the Schematron skeleton writes it, for an element in a
     * namespace or in none. A name cannot hold a quote, a bracket, a slash or a colon, and a
     * namespace in quotes cannot hold a quote, so nothing in a location of this form can end
     * a step early and start an expression of its own.
     */
    private static final Pattern LOCATION = Pattern.compile(
            "(?:/(?:\\*:[^\\s\\[\\]/'\"@*:()=]+\\[namespace-uri\\(\\)='[^']*'\\]"
                    + "|[^\\s\\[\\]/'\"@*:()=]+)\\[[1-9][0-9]{0,8}\\])+");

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
        List<SyntaxFinding> result = new ArrayList<>(findings.size());
        for (SyntaxFinding finding : findings) {
            Optional<KnownDefect> defect = defects.stream()
                    .filter(candidate -> candidate.concerns(finding))
                    .filter(candidate -> holds(document, finding.location(),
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
     * @return whether the location names exactly one element and the condition is true there
     */
    static boolean holds(XdmNode document, String location, String condition) {
        if (!LOCATION.matcher(location).matches()) {
            return false;
        }
        try {
            XPathSelector path = XmlFrontDoor.processor().newXPathCompiler().compile(location)
                    .load();
            path.setContextItem(document);
            List<XdmItem> nodes = new ArrayList<>();
            path.iterator().forEachRemaining(nodes::add);
            if (nodes.size() != 1 || !(nodes.get(0) instanceof XdmNode node)) {
                return false;
            }
            XPathSelector test = compile(condition).load();
            test.setContextItem(node);
            return test.effectiveBooleanValue();
        } catch (SaxonApiException | RuntimeException e) {
            // A condition that cannot be evaluated over this node does not hold: the finding
            // keeps the level the artefact gave it.
            return false;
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

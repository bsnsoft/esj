package de.bsnsoft.esj.invoice;

import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.internal.Problems;

/**
 * The codes of the refusals of the domain API that no finding code of the specification
 * names, and the start of every such refusal. The codes are Java-only: they appear in no
 * validator, in no binding and in the specification nowhere.
 */
final class Refusals {

    /** Two values that are each fine stand in the wrong order: arguments start, end. */
    static final String ORDER = "ESJ-ARG-ORDER";

    /** A number lies outside the range its term allows: value, then min, above or max. */
    static final String RANGE = "ESJ-ARG-RANGE";

    /** A value the term or the group needs is missing or blank: member, where known. */
    static final String MISSING = "ESJ-ARG-MISSING";

    /** A value states something its place has no term for: member. */
    static final String NOT_ALLOWED = "ESJ-ARG-NOT-ALLOWED";

    /** The buyer (BG-7). */
    static final SemanticPath BUYER = SemanticPath.group("/BG-7");

    /** The payee (BG-10). */
    static final SemanticPath PAYEE = SemanticPath.group("/BG-10");

    private Refusals() {
        throw new AssertionError("no instances");
    }

    /**
     * Starts a refusal of the kind {@link Problem.Kind#DATA}.
     *
     * @param code    the code
     * @param message the English message
     * @return the builder
     */
    static Problems.Builder of(String code, String message) {
        return Problems.of(Problem.Kind.DATA, message).code(code);
    }

    /**
     * Returns the path of one instance of a repeatable group.
     *
     * @param parent the group instance it lies in, or the root
     * @param group  the business group
     * @param index  the occurrence index
     * @return the group path
     */
    static SemanticPath instance(SemanticPath parent, String group, int index) {
        return SemanticPath.group(parent + "/" + group + "/" + index);
    }
}

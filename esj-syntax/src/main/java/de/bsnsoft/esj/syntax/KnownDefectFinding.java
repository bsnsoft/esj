package de.bsnsoft.esj.syntax;

import de.bsnsoft.esj.Preview;
import java.util.Objects;

/**
 * A finding of a run that is one of a known defect of its rule: the condition of the defect
 * holds at the node the finding is about.
 *
 * <p>Where the run levelled the finding ({@link SyntaxOptions#asPublished()} is false), it
 * is a warning and its {@link SyntaxFinding#flag()} is the level of the artefact; a run that
 * asked for the rules as published keeps it as the artefact flagged it and still names the
 * defect beside it.
 *
 * @param finding the finding, as the report lists it
 * @param defect  the defect it is one of
 */
@Preview
public record KnownDefectFinding(SyntaxFinding finding, KnownDefect defect) {

    /**
     * Creates the pair.
     *
     * @param finding the finding, as the report lists it
     * @param defect  the defect it is one of
     * @throws NullPointerException if an argument is {@code null}
     */
    @Preview
    public KnownDefectFinding {
        Objects.requireNonNull(finding, "finding");
        Objects.requireNonNull(defect, "defect");
    }
}

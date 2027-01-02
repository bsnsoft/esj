package de.bsnsoft.esj.check;

import de.bsnsoft.esj.Preview;
import de.bsnsoft.esj.validate.Severity;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * One finding of a check, from whichever part of it found it.
 *
 * <p>Two levels are kept. {@link #severity()} is the level the verdict was made on, and
 * {@link #flag()} is the level the artefact or the rule itself declares. They differ where
 * the profile an invoice names levels a rule, and where a pack names a finding as a known
 * defect of the published rule.
 *
 * @param source   the part of the check that found it
 * @param engine   the engine within that part: the token of the official engine
 *                 ({@code xsd}, {@code schematron}), the engine of a native rule,
 *                 {@code l1}, {@code l2} or {@code l3} for a structural layer,
 *                 {@code container} or {@code xml}
 * @param code     the identifier of the rule or of the finding
 * @param severity the level that counted for the verdict
 * @param flag     the level the artefact or the rule declares
 * @param message  what was found, in the words of whoever found it
 * @param location where in the XML an official artefact found it, as the expression it
 *                 reports; empty for every other finding
 * @param line     the line an official artefact reported, where it reported one
 * @param column   the column an official artefact reported, where it reported one
 * @param paths    the business term paths the finding is about, such as {@code /BT-1};
 *                 empty where they are not known
 */
@Preview
public record CheckFinding(Source source,
                           String engine,
                           String code,
                           Severity severity,
                           Severity flag,
                           String message,
                           Optional<String> location,
                           OptionalInt line,
                           OptionalInt column,
                           List<String> paths) {

    /** The part of a check a finding comes from. */
    @Preview
    public enum Source {

        /** The PDF the invoice came out of. */
        CONTAINER,

        /** The XML as bytes, before any document was read from it. */
        XML,

        /** The official artefacts, run over the XML as it arrived. */
        ARTEFACTS,

        /** The official artefacts, run over the XML an ESJ document was written to. */
        WRITTEN,

        /** The structural layers of the ESJ specification. */
        LAYERS,

        /** The native business rules. */
        RULES
    }

    /**
     * Checks that nothing is missing and copies the paths.
     *
     * @param source   the part of the check that found it
     * @param engine   the engine within that part
     * @param code     the identifier of the rule or of the finding
     * @param severity the level that counted for the verdict
     * @param flag     the level the artefact or the rule declares
     * @param message  what was found
     * @param location where in the XML an official artefact found it
     * @param line     the line an official artefact reported
     * @param column   the column an official artefact reported
     * @param paths    the business term paths the finding is about
     */
    public CheckFinding {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(engine, "engine");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(flag, "flag");
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(line, "line");
        Objects.requireNonNull(column, "column");
        paths = List.copyOf(paths);
    }
}

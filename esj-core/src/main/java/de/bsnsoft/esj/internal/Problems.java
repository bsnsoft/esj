package de.bsnsoft.esj.internal;

import de.bsnsoft.esj.Problem;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.validate.FindingCode;
import de.bsnsoft.esj.validate.Severity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Builds the {@link Problem} an exception of this project carries, so that every module
 * fills its members the same way: the term from the path where none is stated, every
 * argument escaped and held to one length.
 */
public final class Problems {

    /**
     * The longest argument value a problem carries. An argument may be document content or
     * the caller's input, and a problem reaches a log line as readily as a message does
     * (specification, section 12.6).
     */
    public static final int ARGUMENT_LENGTH = 128;

    private Problems() {
        throw new AssertionError("no instances");
    }

    /**
     * Starts a problem.
     *
     * @param kind    what kind of problem it is
     * @param message the English message
     * @return the builder
     */
    public static Builder of(Problem.Kind kind, String message) {
        return new Builder(kind, message);
    }

    /**
     * Returns one argument value as a problem carries it: escaped as a message escapes
     * document content and held to {@link #ARGUMENT_LENGTH} characters.
     *
     * @param value the value; its string form is taken
     * @return the value as an argument
     */
    public static String argument(Object value) {
        return Messages.forMessage(String.valueOf(value), ARGUMENT_LENGTH);
    }

    /**
     * Returns arguments as a problem carries them, from names and values that alternate.
     *
     * @param namesAndValues a name, its value, the next name, its value, and so on
     * @return the arguments, in the order given, every value as {@link #argument(Object)}
     *         returns it
     * @throws IllegalArgumentException if the number of elements is odd
     */
    public static Map<String, String> arguments(Object... namesAndValues) {
        if (namesAndValues.length % 2 != 0) {
            throw new IllegalArgumentException("arguments come in pairs of name and value");
        }
        Map<String, String> arguments = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            arguments.put((String) namesAndValues[i], argument(namesAndValues[i + 1]));
        }
        return Collections.unmodifiableMap(arguments);
    }

    /** Collects the members of one problem. */
    public static final class Builder {

        private final Problem.Kind kind;
        private final String message;
        private String code;
        private Severity severity = Severity.ERROR;
        private SemanticPath path;
        private String term;
        private final List<SemanticPath> related = new ArrayList<>();
        private final Map<String, String> arguments = new LinkedHashMap<>();

        private Builder(Problem.Kind kind, String message) {
            this.kind = Objects.requireNonNull(kind, "kind");
            this.message = message == null ? "" : message;
        }

        /**
         * Sets the code.
         *
         * @param value the code, or {@code null} for none
         * @return this builder
         */
        public Builder code(String value) {
            this.code = value == null || value.isEmpty() ? null : value;
            return this;
        }

        /**
         * Sets the code to a finding code.
         *
         * @param value the finding code, or {@code null} for none
         * @return this builder
         */
        public Builder code(FindingCode value) {
            return code(value == null ? null : value.code());
        }

        /**
         * Sets the severity, which is {@link Severity#ERROR} unless set.
         *
         * @param value the severity
         * @return this builder
         */
        public Builder severity(Severity value) {
            this.severity = Objects.requireNonNull(value, "severity");
            return this;
        }

        /**
         * Sets the path.
         *
         * @param value the path, or {@code null} for none
         * @return this builder
         */
        public Builder path(SemanticPath value) {
            this.path = value;
            return this;
        }

        /**
         * Sets the term; without one, the term is the last term of the path.
         *
         * @param value the term or group identifier, or {@code null}
         * @return this builder
         */
        public Builder term(String value) {
            this.term = value == null || value.isEmpty() ? null : value;
            return this;
        }

        /**
         * Adds a related place.
         *
         * @param value the path, ignored where {@code null}
         * @return this builder
         */
        public Builder related(SemanticPath value) {
            if (value != null) {
                related.add(value);
            }
            return this;
        }

        /**
         * Adds an argument, escaped and held to {@link #ARGUMENT_LENGTH}.
         *
         * @param name  the name of the argument
         * @param value the value, ignored where {@code null}
         * @return this builder
         */
        public Builder argument(String name, Object value) {
            if (value != null) {
                arguments.put(name, Problems.argument(value));
            }
            return this;
        }

        /**
         * Adds arguments that are already in the form a problem carries.
         *
         * @param values the arguments, in order
         * @return this builder
         */
        public Builder arguments(Map<String, String> values) {
            arguments.putAll(values);
            return this;
        }

        /**
         * Returns the problem.
         *
         * @return the problem
         */
        public Problem build() {
            Optional<String> stated = Optional.ofNullable(term);
            if (stated.isEmpty() && path != null && !path.isRoot()) {
                stated = Optional.of(path.term());
            }
            return new Problem(kind, Optional.ofNullable(code), severity,
                    Optional.ofNullable(path), stated, related, arguments, message);
        }
    }
}

package de.bsnsoft.esj;

import de.bsnsoft.esj.internal.Messages;
import de.bsnsoft.esj.internal.Problems;
import de.bsnsoft.esj.validate.Finding;
import de.bsnsoft.esj.validate.FindingCode;
import de.bsnsoft.esj.validate.Severity;
import de.bsnsoft.esj.validate.ValidationLayer;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One problem as data: what kind of problem it is, its stable code, the place in the
 * document it is about and the values a sentence about it needs.
 *
 * <p>It is what an exception of this project carries beside its English message
 * ({@link HasProblem}), and what a build report lists ({@code BuildReport.problems()} of
 * {@code esj-typed}). A caller that shows a problem to a person in another language, or that
 * marks the input field it belongs to, reads these members and never the message: the
 * message is English, written for a log line, and free to change between releases. The code
 * and the names of the arguments are not; they are listed in {@code docs/java-api.md}.
 *
 * <p><strong>The place.</strong> {@link #path()} is the semantic path the problem is about,
 * absent where it is about no place in a document. The root path stands only for the
 * document as a whole — a term missing at its top level — and never for a place that is
 * not known. {@link #term()} is the business term or group the problem is about: the last
 * term of the path, or, where the path names the group instance a term is missing from,
 * carried too often in or not allowed in, that term. A problem about a value that was built
 * before it was placed in a document knows the term and not yet the instance, and then
 * carries the term and a path only where the term has one place in every invoice.
 * {@link #related()} names the other places a problem between two values involves.
 *
 * <p><strong>The arguments</strong> are the values a sentence about the problem needs —
 * {@code value}, {@code min}, {@code max} — in the order the code's entry in the table
 * names them. A value that comes out of a document or out of the caller's input is
 * escaped as a message escapes it (specification, section 9.5) and held to an excerpt, so a
 * problem never carries a whole attachment.
 *
 * <p>A problem is a value: it is immutable, and it can be serialized although the types of
 * some of its members cannot.
 *
 * @param kind      what kind of problem it is, and so who can act on it
 * @param code      the stable code of the problem: a finding code of the specification,
 *                  section 9.6, a rule identifier such as {@code BR-CO-10}, or a code of
 *                  this implementation such as {@code ESJ-ARG-ORDER}; empty where the
 *                  problem has none
 * @param severity  how much the problem weighs; every exception carries
 *                  {@link Severity#ERROR}
 * @param path      the semantic path the problem is about, or empty where it is about no
 *                  place in a document or the place is not known
 * @param term      the business term or group the problem is about, or empty
 * @param related   the other places a problem between several values involves, in the
 *                  order the problem names them
 * @param arguments the values a sentence about the problem needs, by name, in order
 * @param message   the English message; an exception that reports this one problem
 *                  returns the same text from {@link Throwable#getMessage()}
 * @serial exclude
 */
public record Problem(Kind kind,
                      Optional<String> code,
                      Severity severity,
                      Optional<SemanticPath> path,
                      Optional<String> term,
                      List<SemanticPath> related,
                      Map<String, String> arguments,
                      String message) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * What kind of problem it is, which is what decides who can act on it.
     */
    public enum Kind {

        /**
         * A value or a document is not what it has to be. The person who entered the value
         * or sent the document can mend it; the code and the place say which value.
         */
        DATA,

        /**
         * A resource bound of the party that reads, writes or renders was reached. It says
         * nothing about the document: the same input succeeds with a larger bound.
         */
        LIMIT,

        /**
         * The installation or the configuration cannot do what was asked: a validation or
         * rule pack, a template, a resource of the installation. The operator mends it, not
         * the person who entered the data.
         */
        SETUP,

        /**
         * A defect of this project or of the machinery it runs on. Nobody but a developer
         * can mend it.
         */
        INTERNAL
    }

    /**
     * Copies the lists and the map and checks that every member is present.
     *
     * @param kind      what kind of problem it is
     * @param code      the stable code of the problem, or empty
     * @param severity  how much the problem weighs
     * @param path      the semantic path the problem is about, or empty
     * @param term      the business term or group the problem is about, or empty
     * @param related   the other places the problem involves
     * @param arguments the values a sentence about the problem needs, by name, in order
     * @param message   the English message
     * @throws NullPointerException     if a member, an element of {@code related}, or a name
     *                                  or value of {@code arguments} is {@code null}
     * @throws IllegalArgumentException if {@code code} or {@code term} is present and
     *                                  empty, or an argument name is empty
     */
    public Problem {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(term, "term");
        Objects.requireNonNull(message, "message");
        if (code.isPresent() && code.get().isEmpty()) {
            throw new IllegalArgumentException("a code is not empty");
        }
        if (term.isPresent() && term.get().isEmpty()) {
            throw new IllegalArgumentException("a term is not empty");
        }
        related = List.copyOf(related);
        Map<String, String> copy = new LinkedHashMap<>();
        for (Map.Entry<String, String> argument : arguments.entrySet()) {
            String name = Objects.requireNonNull(argument.getKey(), "argument name");
            if (name.isEmpty()) {
                throw new IllegalArgumentException("an argument has a name");
            }
            copy.put(name, Objects.requireNonNull(argument.getValue(), name));
        }
        arguments = Collections.unmodifiableMap(copy);
    }

    /**
     * Creates a problem of a kind that has no code and no place: a pack that does not load,
     * a template that is not a template, a failure of the machinery.
     *
     * @param kind    what kind of problem it is
     * @param message the English message
     * @return the problem, of severity {@link Severity#ERROR}
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Problem of(Kind kind, String message) {
        return new Problem(kind, Optional.empty(), Severity.ERROR, Optional.empty(),
                Optional.empty(), List.of(), Map.of(), message);
    }

    /**
     * Returns a finding of the structural validator in the shape of a problem, so that a
     * caller that shows both handles one type.
     *
     * <p>The code is the finding code, the severity the finding's. The path is the
     * finding's path where the specification, section 9.5 gives the finding one, and empty
     * where the finding's path is empty because it names no place; the findings of layer
     * L3 name the instance a term is missing from, and at the top level of the document
     * that is the root path. The term is the subject where the subject is a term or group
     * identifier, and otherwise the last term of the path. Every other subject — a member
     * access of layer L1, a component name of layer L2 — is the argument {@code subject}.
     * The kind is {@link Kind#LIMIT} for {@code ESJ-L1-LIMIT} and {@link Kind#DATA} for
     * every other code.
     *
     * @param finding the finding
     * @return the problem
     * @throws NullPointerException if {@code finding} is {@code null}
     */
    public static Problem of(Finding finding) {
        Objects.requireNonNull(finding, "finding");
        FindingCode code = finding.code();
        boolean names = switch (code) {
            case ESJ_L3_MISSING_TERM, ESJ_L3_MISSING_GROUP, ESJ_L3_INDEX_GAP,
                 ESJ_L3_MAX_CARDINALITY, ESJ_L2_UNKNOWN_TERM, ESJ_L2_INDEX_REQUIRED,
                 ESJ_L2_INDEX_FORBIDDEN, ESJ_L2_PARENT_CHAIN -> true;
            default -> false;
        };
        boolean instance = code.layer() == ValidationLayer.L3;
        Optional<SemanticPath> path = finding.path().isRoot() && !instance
                ? Optional.empty()
                : Optional.of(finding.path());
        String subject = finding.subject();
        Optional<String> term;
        Map<String, String> arguments = new LinkedHashMap<>();
        if (names && !subject.isEmpty()) {
            term = Optional.of(subject);
        } else {
            term = path.filter(place -> !place.isRoot()).map(SemanticPath::term);
            if (!subject.isEmpty()) {
                arguments.put("subject", Messages.abbreviated(subject, Problems.ARGUMENT_LENGTH));
            }
        }
        return new Problem(code == FindingCode.ESJ_L1_LIMIT ? Kind.LIMIT : Kind.DATA,
                Optional.of(code.code()), finding.severity(), path, term, List.of(), arguments,
                finding.message());
    }

    /**
     * Returns the problem as one line: the code, or the kind where there is none, the
     * severity, the path where there is one, and the message.
     *
     * @return a short description of the problem
     */
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder(code.orElse(kind.name()))
                .append(" [").append(severity.token()).append(']');
        path.ifPresent(place -> text.append(' ').append(place.isRoot() ? "/" : place));
        return text.append(": ").append(message).toString();
    }

    /**
     * Writes the problem as its serial form, which holds the paths as text.
     *
     * @return the serial form
     */
    @Serial
    private Object writeReplace() {
        return new SerialForm(this);
    }

    /** The serial form of a problem: every member as a type that serializes. */
    private static final class SerialForm implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        /**
         * The kind.
         *
         * @serial the kind
         */
        private final Kind kind;

        /**
         * The code.
         *
         * @serial the code, or {@code null}
         */
        private final String code;

        /**
         * The severity.
         *
         * @serial the severity
         */
        private final Severity severity;

        /**
         * The text of the path.
         *
         * @serial the text of the path, or {@code null}
         */
        private final String path;

        /**
         * The term.
         *
         * @serial the term, or {@code null}
         */
        private final String term;

        /**
         * The texts of the related paths.
         *
         * @serial the texts of the related paths
         */
        private final ArrayList<String> related;

        /**
         * The arguments.
         *
         * @serial the arguments, in order
         */
        private final LinkedHashMap<String, String> arguments;

        /**
         * The message.
         *
         * @serial the message
         */
        private final String message;

        SerialForm(Problem problem) {
            this.kind = problem.kind;
            this.code = problem.code.orElse(null);
            this.severity = problem.severity;
            this.path = problem.path.map(SemanticPath::toString).orElse(null);
            this.term = problem.term.orElse(null);
            this.related = new ArrayList<>();
            for (SemanticPath place : problem.related) {
                this.related.add(place.toString());
            }
            this.arguments = new LinkedHashMap<>(problem.arguments);
            this.message = problem.message;
        }

        @Serial
        private Object readResolve() {
            List<SemanticPath> places = new ArrayList<>();
            for (String place : related) {
                places.add(place(place));
            }
            return new Problem(kind, Optional.ofNullable(code), severity,
                    Optional.ofNullable(path).map(SerialForm::place), Optional.ofNullable(term),
                    places, arguments, message);
        }

        private static SemanticPath place(String text) {
            if (text.isEmpty()) {
                return SemanticPath.root();
            }
            try {
                return SemanticPath.of(text);
            } catch (EsjFormatException notAValuePath) {
                return SemanticPath.group(text);
            }
        }
    }
}

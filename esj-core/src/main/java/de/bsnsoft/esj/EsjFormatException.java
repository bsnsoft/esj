package de.bsnsoft.esj;

import de.bsnsoft.esj.internal.Messages;
import de.bsnsoft.esj.internal.Problems;
import de.bsnsoft.esj.validate.FindingCode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Signals content that the format does not allow: a semantic path that does not match the
 * grammar of the specification, section 5.1, a value that breaks a rule of section 6, an
 * envelope member with a value the specification does not define, or a registry file that
 * is not a registry.
 *
 * <p>This exception is thrown while a value, path or document is being built, and by a
 * reader that was asked to reject rather than to report: a document that fails layer L1
 * is not a document, so a reader cannot hand one back. A validator that inspects an
 * existing document reports findings instead (specification, section 9.5), and so does
 * {@code de.bsnsoft.esj.json.EsjReader.readWithFindings}.
 *
 * <p>An exception that a reader throws carries the three fields of the finding it stands
 * for — the finding code of the specification, section 9.6, the semantic path and the
 * subject — so that a caller can react to the kind of problem and to its place without
 * reading English text. It is the same finding in another shape: {@link #code()} is the
 * code the reader would have reported for that input, {@link #path()} the path and
 * {@link #subject()} the subject that finding carries. Reporting and throwing are both
 * conformant, and a caller that must handle both portably catches the exception and
 * branches on its code exactly as it would on a finding's (specification, sections 3.2,
 * 9.5 and 9.6).
 *
 * <p>A writer throws it with the same code a validator would report for the value: a date
 * whose year has three digits is {@code ESJ-L2-DATE}, an empty scheme is
 * {@code ESJ-L1-EMPTY-STRING}. A value built on its own knows no place; the layer that
 * writes it into a document adds the place with {@link #at(SemanticPath)}, so that the
 * exception a caller of the typed editor or of the domain API meets names the path it
 * wrote to. {@link #problem()} carries all of it as data, with the values a sentence about
 * the problem needs.
 */
public final class EsjFormatException extends EsjException {

    private static final long serialVersionUID = 1L;

    /**
     * The longest location a detail message reproduces. A location is built out of
     * document content, so without a bound a document would decide how long a log line is
     * (specification, section 12.6). {@link #location()} is the whole of it and is what a
     * program reads.
     */
    private static final int LOCATION_IN_MESSAGE = 512;


    /**
     * The kind of problem.
     *
     * @serial the finding code of the specification, section 9.6, or {@code null}
     */
    private final FindingCode code;

    /**
     * The place in the document the problem sits in.
     *
     * @serial where the problem sits in the document as it was received, written as a
     *         member access, or {@code null}
     */
    private final String location;

    /**
     * The semantic path of the finding this exception stands for.
     *
     * @serial the text of the path, the empty string for the root path, or {@code null}
     *         where the thrower named none
     */
    private final String path;

    /**
     * The values a sentence about the problem needs.
     *
     * @serial the arguments by name, in order, each value escaped and held to an excerpt,
     *         or {@code null} where there are none
     */
    private final LinkedHashMap<String, String> arguments;

    /**
     * Creates an exception with a message and no code or location.
     *
     * @param message the detail message, in English
     */
    public EsjFormatException(String message) {
        this(message, null, null, null);
    }

    /**
     * Creates an exception with a message and a cause, and no code or location.
     *
     * @param message the detail message, in English
     * @param cause   the underlying failure
     */
    public EsjFormatException(String message, Throwable cause) {
        this(message, null, null, cause);
    }

    /**
     * Creates an exception that names the kind of problem and the place it sits in.
     *
     * @param message  the detail message, in English
     * @param code     the finding code of the specification, section 9.6, or {@code null}
     * @param location the place in the document, written as a member access, for
     *                 example {@code values["/BT-1"].value}, or {@code null}
     */
    public EsjFormatException(String message, FindingCode code, String location) {
        this(message, code, location, null);
    }

    /**
     * Creates an exception that names the kind of problem, the place it sits in and the
     * underlying failure.
     *
     * @param message  the detail message, in English
     * @param code     the finding code of the specification, section 9.6, or {@code null}
     * @param location the place in the document, written as a member access, or
     *                 {@code null}
     * @param cause    the underlying failure, or {@code null}
     */
    public EsjFormatException(String message, FindingCode code, String location, Throwable cause) {
        this(message, code, null, location, cause);
    }

    /**
     * Creates an exception that carries the three fields of a finding: the kind of
     * problem, the semantic path and the subject (specification, section 9.5).
     *
     * @param message  the detail message, in English
     * @param code     the finding code of the specification, section 9.6, or {@code null}
     * @param path     the semantic path the finding names, the root path where it names
     *                 none, or {@code null}
     * @param location the subject: the place in the document written as a member access,
     *                 for example {@code values["/BT-1"].value}, or {@code null}
     * @param cause    the underlying failure, or {@code null}
     */
    public EsjFormatException(String message,
                              FindingCode code,
                              SemanticPath path,
                              String location,
                              Throwable cause) {
        this(located(message, location), code, path == null ? null : path.toString(),
                location, null, cause);
    }

    /**
     * Creates the exception with its message already complete.
     *
     * @param message   the whole detail message
     * @param code      the finding code, or {@code null}
     * @param path      the text of the path, or {@code null}
     * @param location  the subject, or {@code null}
     * @param arguments the arguments as a problem carries them, or {@code null}
     * @param cause     the underlying failure, or {@code null}
     */
    private EsjFormatException(String message,
                               FindingCode code,
                               String path,
                               String location,
                               Map<String, String> arguments,
                               Throwable cause) {
        super(message, cause);
        this.code = code;
        this.location = location;
        this.path = path;
        this.arguments = arguments == null || arguments.isEmpty()
                ? null
                : new LinkedHashMap<>(arguments);
    }

    /**
     * Creates an exception that names the kind of problem and the values a sentence about
     * it needs, and no place: what a value built on its own, before it stands anywhere in
     * a document, throws.
     *
     * <p>The arguments are kept in the order given. Every value is escaped as a message
     * escapes document content (specification, section 9.5) and held to an excerpt, because
     * an argument is as likely to be content a stranger wrote as a message is.
     *
     * @param message   the detail message, in English
     * @param code      the finding code of the specification, section 9.6
     * @param arguments the values a sentence about the problem needs, by name
     * @return the exception
     * @throws NullPointerException if an argument, a name or a value is {@code null}
     */
    public static EsjFormatException of(String message,
                                        FindingCode code,
                                        Map<String, String> arguments) {
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(code, "code");
        Map<String, String> held = new LinkedHashMap<>();
        for (Map.Entry<String, String> argument : arguments.entrySet()) {
            held.put(Objects.requireNonNull(argument.getKey(), "name"),
                    Problems.argument(Objects.requireNonNull(argument.getValue(), "value")));
        }
        return new EsjFormatException(message, code, null, null, held, null);
    }

    /**
     * Returns this problem placed at a path: the exception a writer throws when the value
     * it was about to write at {@code place} was refused.
     *
     * <p>The new exception carries the same code and arguments, the path, the subject the
     * specification, section 9.5 fixes for that code — empty for a grammar code such as
     * {@code ESJ-L2-DATE}, the member of {@code values} for the content of a value and that
     * member's component for a component — and this exception as its cause. Its message is
     * this message with the place appended. An exception that already names a path is
     * returned as it is, so that a value refused deep down keeps the place it was refused
     * at, however many layers it passes on its way out.
     *
     * @param place the value path the refused value was to be written at
     * @return the placed exception, or this one where it already names a path
     * @throws NullPointerException if {@code place} is {@code null}
     */
    public EsjFormatException at(SemanticPath place) {
        Objects.requireNonNull(place, "place");
        if (path != null && !path.isEmpty()) {
            return this;
        }
        String subject = location != null ? location : subjectAt(place);
        String message = location != null
                ? getMessage()
                : getMessage() + " (at " + (subject.isEmpty()
                        ? place.toString()
                        : Messages.abbreviated(subject, LOCATION_IN_MESSAGE)) + ")";
        return new EsjFormatException(message, code, place.toString(),
                subject.isEmpty() ? null : subject, arguments, this);
    }

    /**
     * Returns the problem as data: the kind {@link Problem.Kind#DATA}, the finding code,
     * the path where one is named, the term the path ends at and the arguments; a subject
     * becomes the argument {@code subject}.
     *
     * @return the problem
     */
    @Override
    public Problem problem() {
        Problems.Builder problem = Problems.of(Problem.Kind.DATA, getMessage())
                .code(code);
        if (path != null && !path.isEmpty()) {
            problem.path(path());
        }
        if (arguments != null) {
            problem.arguments(Collections.unmodifiableMap(arguments));
        }
        if (location != null && !location.isEmpty()) {
            problem.arguments(Map.of("subject",
                    Messages.abbreviated(location, Problems.ARGUMENT_LENGTH)));
        }
        return problem.build();
    }

    /**
     * Returns the subject the specification, section 9.5 fixes for this code at a path.
     */
    private String subjectAt(SemanticPath place) {
        if (code == null) {
            return "";
        }
        String member = "values[\"" + Messages.forSubject(place.toString()) + "\"]";
        String component = arguments == null ? null : arguments.get("member");
        return switch (code) {
            case ESJ_L1_EMPTY_STRING, ESJ_L1_VALUE_MEMBER, ESJ_L1_JSON_TYPE,
                 ESJ_L1_VALUE_SHAPE, ESJ_L1_SURROGATE, ESJ_L1_DUPLICATE_MEMBER ->
                    component == null || component.equals("value")
                            ? member
                            : member + "." + component;
            case ESJ_L2_COMPONENT_NOT_ALLOWED, ESJ_L2_COMPONENT_MISSING ->
                    component == null ? "" : component;
            case ESJ_L2_UNKNOWN_TERM, ESJ_L2_INDEX_REQUIRED, ESJ_L2_INDEX_FORBIDDEN,
                 ESJ_L2_PARENT_CHAIN -> place.isRoot() ? "" : place.term();
            default -> "";
        };
    }

    private static String located(String message, String location) {
        return location == null || location.isEmpty()
                ? message
                : message + " (at " + Messages.abbreviated(location, LOCATION_IN_MESSAGE) + ")";
    }

    /**
     * Returns the kind of problem, where one was named.
     *
     * @return the finding code of the specification, section 9.6, or an empty optional
     */
    public Optional<FindingCode> code() {
        return Optional.ofNullable(code);
    }

    /**
     * Returns the place in the document the problem sits in, where one was named. It is
     * written the way a program would address that place in the document as it was
     * received, so a value member reads {@code values["/BG-4/BT-27"].value}.
     *
     * @return the location, or an empty optional
     */
    public Optional<String> location() {
        return Optional.ofNullable(location);
    }

    /**
     * Returns the semantic path of the finding this exception stands for: the member of
     * {@code values} the problem sits in, and the root path where it sits in no such member
     * or the thrower named no place. It is the {@code path} a reader that reports would have
     * given the same finding (specification, section 9.5). A builder that refuses a value at
     * a path that ends at a group names that group path.
     *
     * @return the path, the root path where there is none
     */
    public SemanticPath path() {
        if (path == null || path.isEmpty()) {
            return SemanticPath.root();
        }
        try {
            return SemanticPath.of(path);
        } catch (EsjFormatException notAValuePath) {
            return SemanticPath.group(path);
        }
    }

    /**
     * Returns the subject of the finding this exception stands for: the member access
     * {@link #location()} names, whole, or the empty string where it names none. It is the
     * {@code subject} a reader that reports would have given the same finding
     * (specification, section 9.5).
     *
     * @return the subject, or the empty string
     */
    public String subject() {
        return location == null ? "" : location;
    }
}

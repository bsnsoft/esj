package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.check.internal.Bounds;
import de.bsnsoft.esj.check.internal.CheckException;

/**
 * A condition the tool reports to its caller: one line on the error stream and one exit
 * code.
 *
 * <p>It carries no stack trace worth showing, because the situations it stands for are
 * situations of the input and of the request rather than defects of the tool. Where it
 * wraps another exception, that exception is the cause and is printed only under
 * {@code --debug}.
 *
 * <p>Five of them are told apart by their exit code, and the third is the one a caller
 * must not confuse with the others: {@link #input} is an input the tool could not read,
 * {@link #unsupported} a request this version does not serve, and {@link #limit} a bound
 * of this run that was reached — a document the tool says nothing about, because the
 * limits are the reading party's policy and no part of conformance (specification,
 * sections 3.1 and 12.2). A message of the third kind names the bound and the switch that
 * raises it; {@link Bounds#refusal(String, String)} writes it. {@link #output} is the
 * fourth: the work was done and the result did not reach its destination. {@link
 * #constrained} is the fifth: the input was read and understood, and the target syntax
 * cannot carry all of it under a constraint the caller set.
 *
 * <p>It is a {@link CheckException}, the condition the check of an invoice ends with, so that
 * one handler answers both; {@link ExitCode#of(CheckException)} turns either into its code.
 */
final class CliException extends CheckException {

    private static final long serialVersionUID = 1L;

    private CliException(int exitCode, String message, Throwable cause) {
        super(kind(exitCode), null, message, cause);
    }

    private static Kind kind(int exitCode) {
        return switch (exitCode) {
            case ExitCode.INPUT -> Kind.INPUT;
            case ExitCode.UNSUPPORTED -> Kind.UNSUPPORTED;
            case ExitCode.LIMIT -> Kind.LIMIT;
            case ExitCode.OUTPUT -> Kind.OUTPUT;
            case ExitCode.CONSTRAINED -> Kind.CONSTRAINED;
            default -> throw new IllegalArgumentException("no condition leaves with " + exitCode);
        };
    }

    /** Returns a condition of the input, which the tool leaves with {@link ExitCode#INPUT}. */
    public static CliException input(String message) {
        return new CliException(ExitCode.INPUT, message, null);
    }

    /** Returns a condition of the input that another exception reported. */
    public static CliException input(String message, Throwable cause) {
        return new CliException(ExitCode.INPUT, message, cause);
    }

    /**
     * Returns a bound of this run that was reached, which the tool leaves with
     * {@link ExitCode#LIMIT}.
     *
     * <p>Nothing is thereby said about the document: a reader configured with more reads
     * the same bytes, and a caller that meets this asks for more rather than recording an
     * invalid invoice.
     */
    public static CliException limit(String message) {
        return new CliException(ExitCode.LIMIT, message, null);
    }

    /** Returns a bound of this run that another exception reported. */
    public static CliException limit(String message, Throwable cause) {
        return new CliException(ExitCode.LIMIT, message, cause);
    }

    /**
     * Returns a refusal to have written the output: {@link ExitCode#OUTPUT}.
     *
     * <p>It is for a destination the command opened itself, such as the file a rendering
     * was asked to be written to, and it is no statement about the input. The command may
     * have done its work; what failed is the delivery of the result, and a caller that
     * received nothing must not read a successful exit code. A failure on the standard
     * output is not raised at all but remembered by {@link Console} and reported once,
     * because a command that has already written half of its bytes cannot take them back.
     *
     * @param message what could not be written, and why
     * @param cause   the failure underneath
     * @return the exception to throw
     */
    static CliException output(String message, Throwable cause) {
        return new CliException(ExitCode.OUTPUT, message, cause);
    }

    /**
     * Returns a conversion that cannot be completed under the constraints the caller asked
     * for: {@link ExitCode#CONSTRAINED}.
     *
     * <p>{@code esj convert --fail-on-loss} is the case: the document was read and
     * understood, the target syntax has no place for part of it, and the caller said that a
     * result which leaves something behind is no result. Nothing is said about the invoice
     * by it.
     *
     * @param message what could not be carried, and which constraint refused it
     * @return the exception to throw
     */
    static CliException constrained(String message) {
        return new CliException(ExitCode.CONSTRAINED, message, null);
    }

    /** Returns a request the tool understands and does not serve in this version. */
    public static CliException unsupported(String message) {
        return new CliException(ExitCode.UNSUPPORTED, message, null);
    }

    /** Returns the exit code this condition leaves with. */
    int exitCode() {
        return ExitCode.of(this);
    }
}

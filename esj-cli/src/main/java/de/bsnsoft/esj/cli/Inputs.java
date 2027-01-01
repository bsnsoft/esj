package de.bsnsoft.esj.cli;

import de.bsnsoft.esj.check.internal.Bounds;
import de.bsnsoft.esj.check.internal.Input;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * Reads the input of a command from the file it names or from the standard input; the
 * bound the input is held to, and what it holds, are {@link Input}'s.
 */
final class Inputs {

    private Inputs() {
        throw new AssertionError("no instances");
    }

    /**
     * Reads one input.
     *
     * <p>An input of no bytes is refused here rather than handed on, because every
     * later step would describe it as something it is not: the detector would report a
     * byte sequence it does not recognize and send the user after a syntax that is not
     * the problem, and {@code --from} would turn that into a complaint about a document
     * that is not there. A pipeline whose first stage produced nothing is a common
     * enough way to arrive here to be worth its own sentence.
     *
     * @param argument a file name, or {@code -} for the standard input
     * @param console  the streams of the process
     * @return the input
     * @throws CliException if the file cannot be read, is empty, or is larger than the
     *                      bound that applies to its kind
     */
    static Input read(String argument, Console console) {
        Bounds bounds = console.options().bounds();
        if (Input.STDIN_ARGUMENT.equals(argument)) {
            return Input.read(Input.STDIN_NAME, console.in(), Input.UNKNOWN_SIZE, bounds);
        }
        Path path = path(argument);
        if (!Files.exists(path)) {
            throw CliException.input("no such file: " + argument);
        }
        if (Files.isDirectory(path)) {
            throw CliException.input("not a file: " + argument);
        }
        try (InputStream in = Files.newInputStream(path)) {
            return Input.read(argument, in, size(path), bounds);
        } catch (IOException e) {
            throw CliException.input("cannot read " + argument + ": " + Input.reason(e, argument),
                    e);
        }
    }

    /** Returns the length of a regular file, or {@link Input#UNKNOWN_SIZE} where it has none. */
    private static long size(Path path) {
        try {
            return Files.isRegularFile(path) ? Files.size(path) : Input.UNKNOWN_SIZE;
        } catch (IOException e) {
            return Input.UNKNOWN_SIZE;
        }
    }

    private static Path path(String argument) {
        try {
            return Path.of(argument);
        } catch (InvalidPathException e) {
            throw CliException.input("not a usable file name: " + argument, e);
        }
    }

}

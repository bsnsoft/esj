package de.bsnsoft.esj.typed.internal;

import de.bsnsoft.esj.EsjFormatException;
import de.bsnsoft.esj.SemanticDocument;
import de.bsnsoft.esj.SemanticPath;
import de.bsnsoft.esj.SemanticValue;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The one place a value built from a Java value is written into a document builder
 * outside {@code esj-core}: every generated editor, every derivation and every authoring
 * policy writes through it.
 *
 * <p>A value is built on its own and knows no place, so a refusal of it names the problem
 * and not where it was to stand. This is where the place is known, and where it is added:
 * an {@link EsjFormatException} that leaves the factory leaves here naming the path, the
 * subject the specification, section 9.5 fixes for its code, and the original as its cause
 * ({@link EsjFormatException#at(SemanticPath)}). Nothing else is caught: a
 * {@link NullPointerException} is the caller's mistake, and a limit is no statement about
 * the value.
 */
public final class Writing {

    private Writing() {
        throw new AssertionError("no instances");
    }

    /**
     * Builds a value and writes it at a path, replacing the value the builder holds there.
     *
     * @param builder the builder to write into
     * @param path    the value path
     * @param value   what builds the value
     * @throws EsjFormatException   if the value cannot be built or cannot stand at the path;
     *                              the exception names the path
     * @throws NullPointerException if an argument is {@code null}, or the value is built
     *                              from one
     */
    public static void set(SemanticDocument.Builder builder,
                           SemanticPath path,
                           Supplier<SemanticValue> value) {
        Objects.requireNonNull(builder, "builder");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(value, "value");
        SemanticValue built;
        try {
            built = value.get();
        } catch (EsjFormatException refused) {
            throw refused.at(path);
        }
        builder.set(path, built);
    }
}

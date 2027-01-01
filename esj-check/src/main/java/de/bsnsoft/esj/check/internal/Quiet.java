package de.bsnsoft.esj.check.internal;

import java.util.Objects;
import java.util.Optional;

/**
 * The context of a check a library runs: its bounds, the streaming reader, no attachment
 * picked by hand and no environment. Notes go nowhere, because everything the result has to
 * say is in the result.
 */
public final class Quiet implements Context {

    private final Bounds bounds;

    /**
     * Makes the context.
     *
     * @param bounds the bounds of the check
     */
    public Quiet(Bounds bounds) {
        this.bounds = Objects.requireNonNull(bounds, "bounds");
    }

    @Override
    public Bounds bounds() {
        return bounds;
    }

    @Override
    public boolean strict() {
        return false;
    }

    @Override
    public boolean verbose() {
        return false;
    }

    @Override
    public Importer importer() {
        return Importer.DEFAULT;
    }

    @Override
    public String attachment() {
        return null;
    }

    @Override
    public Integer attachmentIndex() {
        return null;
    }

    @Override
    public Optional<String> environment(String name) {
        return Optional.empty();
    }

    @Override
    public void diagnostic(String text) {
        // Everything a library caller needs is in the result.
    }

    @Override
    public void warning(String text) {
        // Everything a library caller needs is in the result.
    }

    @Override
    public void information(String text) {
        // Everything a library caller needs is in the result.
    }

    @Override
    public void verbose(String text) {
        // Everything a library caller needs is in the result.
    }
}

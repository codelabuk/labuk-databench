package org.codelabuk.databench.spi;

/**
 * A mistake in a workload, reported before any load is sent, with where it is: e.g.
 * {@code operations[1].fetch: expected one of all, first, none - got 'some'}.
 */
public class InvalidWorkloadException extends RuntimeException {

    private final String path;

    public InvalidWorkloadException(String path, String message) {
        super(path == null || path.isEmpty() ? message : path + ": " + message);
        this.path = path;
    }

    private InvalidWorkloadException(String path, String fullMessage, Throwable cause) {
        super(fullMessage, cause);
        this.path = path;
    }

    /** The same mistake with the workload file in front: {@code scan.yaml: operations[1].fetch: ...}. */
    public InvalidWorkloadException inFile(String source) {
        return new InvalidWorkloadException(path, source + ": " + getMessage(), this);
    }

    /** Where in the workload, e.g. {@code operations[1].fetch}. */
    public String path() {
        return path;
    }
}

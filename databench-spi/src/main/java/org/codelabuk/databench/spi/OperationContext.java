package org.codelabuk.databench.spi;

/** What one {@link Operation#execute} call can see and report. */
public interface OperationContext {

    /** This worker's index (0-based) and the number of workers in the run. */
    WorkerContext worker();

    /** A sequence number of this execution on this worker - handy for keys and object names. */
    long sequence();

    /**
     * Records an intermediate moment of this operation, e.g. {@code first-batch} or {@code first-token}. The engine
     * keeps a separate latency histogram per mark name, measured from the same intended start as the operation.
     */
    void mark(String name);
}

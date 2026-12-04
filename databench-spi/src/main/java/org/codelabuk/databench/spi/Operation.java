package org.codelabuk.databench.spi;

/**
 * One kind of operation, prepared by an adapter, executed many times concurrently (each call on its own virtual
 * thread, so blocking clients are fine). Implementations must be thread-safe.
 */
@FunctionalInterface
public interface Operation {

    /**
     * Does the work once. Latency is measured by the engine from the operation's <em>intended</em> start time, so it
     * includes any time the operation waited to be started. Report units (rows, bytes, ...) in the result, and
     * intermediate moments (first batch, first token) with {@link OperationContext#mark}.
     *
     * <p>Return {@link Result#failed} for a failure the system reported (a bad status, a failed check); throwing is
     * also recorded as a failure, with the exception's message.
     */
    Result execute(OperationContext context) throws Exception;
}

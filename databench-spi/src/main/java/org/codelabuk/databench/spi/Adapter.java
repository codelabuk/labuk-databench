package org.codelabuk.databench.spi;

/**
 * One protocol adapter connected to one target (a Flight server, a Kafka cluster, an S3 endpoint ...).
 *
 * <p>Lifecycle on every worker: {@link #validate} for each operation (at load time) → {@link #setup} once →
 * {@link #prepare} for each operation → many {@link Operation#execute} calls, concurrently, on virtual threads →
 * {@link #close}. The engine measures latency and counts results; the adapter only does the work and reports units.
 */
public interface Adapter extends AutoCloseable {

    /**
     * Checks an operation's settings before anything runs, e.g. a missing {@code command} or an unknown option.
     *
     * @throws InvalidWorkloadException with the setting's path, e.g. {@code operations[1].fetch}
     */
    void validate(OperationSpec spec);

    /**
     * One-time preparation on this worker: open connections, create topics or tables, warm caches. Not measured.
     */
    default void setup(SetupContext context) throws Exception {}

    /** Turns one operation definition into something the engine can call many times concurrently. */
    Operation prepare(OperationSpec spec, WorkerContext worker) throws Exception;

    /** Gauges this adapter samples during the run (e.g. consumer lag); none by default. */
    default GaugeSource gauges() {
        return GaugeSource.NONE;
    }

    @Override
    default void close() throws Exception {}
}

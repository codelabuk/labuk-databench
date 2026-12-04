package org.codelabuk.databench.core.model;

import java.time.Duration;

import org.codelabuk.databench.spi.WorkerContext;

/** How hard to push: a rate of operations (open loop) or a number of concurrent clients (closed loop). */
public sealed interface LoadSpec {

    /** This worker's part of the load. */
    LoadSpec share(WorkerContext worker);

    /**
     * Open loop: operations are <em>scheduled</em> at this rate whether or not earlier ones finished, and latency
     * counts from the scheduled time - a slow system cannot hide its queueing delay. The right model for throughput.
     *
     * @param ratePerSecond total operations per second
     */
    record OpenLoop(double ratePerSecond) implements LoadSpec {
        public OpenLoop {
            if (!(ratePerSecond > 0)) throw new IllegalArgumentException("rate must be above 0");
        }

        @Override
        public LoadSpec share(WorkerContext worker) {
            return new OpenLoop(worker.share(ratePerSecond));
        }
    }

    /**
     * Closed loop: each client starts its next operation when the previous one finished (plus think time). The right
     * model for "how many concurrent queries can it serve".
     *
     * @param concurrency concurrent clients (a worker's share can be 0 when there are fewer clients than workers - it
     *                    then sends nothing; the workload loader requires a total of at least 1)
     * @param thinkTime   pause between a client's operations
     */
    record ClosedLoop(int concurrency, Duration thinkTime) implements LoadSpec {
        public ClosedLoop {
            if (concurrency < 0) throw new IllegalArgumentException("concurrency cannot be negative");
            if (thinkTime.isNegative()) throw new IllegalArgumentException("think time cannot be negative");
        }

        @Override
        public LoadSpec share(WorkerContext worker) {
            return new ClosedLoop((int) worker.share(concurrency), thinkTime);
        }
    }
}

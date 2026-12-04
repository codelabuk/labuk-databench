package org.codelabuk.databench.spi;

/**
 * Which worker this is.
 *
 * @param runId the benchmark run's id
 * @param index this worker's index, 0-based
 * @param count the number of workers in the run
 */
public record WorkerContext(String runId, int index, int count) {

    public WorkerContext {
        if (count < 1) throw new IllegalArgumentException("count must be at least 1");
        if (index < 0 || index >= count) throw new IllegalArgumentException("index must be in [0, " + count + ")");
    }

    /** This worker's share of an integer total; the remainder goes to the lowest indexes. */
    public long share(long total) {
        return total / count + (index < total % count ? 1 : 0);
    }

    /** This worker's share of a rate. */
    public double share(double rate) {
        return rate / count;
    }
}

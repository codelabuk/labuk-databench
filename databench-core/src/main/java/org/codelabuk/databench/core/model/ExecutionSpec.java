package org.codelabuk.databench.core.model;

import java.time.Duration;

/**
 * How the workload runs.
 *
 * @param workers  how many workers share the load (all load numbers are totals)
 * @param warmup   load before measuring starts - excluded from the results
 * @param duration how long the measured part lasts
 * @param load     open loop (a rate) or closed loop (a concurrency)
 */
public record ExecutionSpec(int workers, Duration warmup, Duration duration, LoadSpec load) {

    public ExecutionSpec {
        if (workers < 1) throw new IllegalArgumentException("workers must be at least 1");
        if (warmup.isNegative()) throw new IllegalArgumentException("warmup cannot be negative");
        if (duration.isZero() || duration.isNegative()) throw new IllegalArgumentException("duration must be above 0");
    }
}

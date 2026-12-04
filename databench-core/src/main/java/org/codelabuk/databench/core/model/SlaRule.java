package org.codelabuk.databench.core.model;

/**
 * A pass / fail rule, e.g. {@code op.scan-level.latency.p99 < 800ms} or {@code global.errors.percent < 0.1}.
 * Judged on the merged results of all workers, measured part only (no warm-up).
 *
 * @param operation the operation's name, or {@code null} for all operations together ({@code global})
 * @param metric    what is compared
 * @param op        how
 * @param threshold the limit, in the metric's unit: milliseconds for latency, percent, per second, or a count
 * @param text      the rule as written, for reports
 */
public record SlaRule(String operation, Metric metric, Comparison op, double threshold, String text) {

    public enum Metric {
        LATENCY_MIN, LATENCY_MEAN, LATENCY_P50, LATENCY_P75, LATENCY_P90, LATENCY_P95, LATENCY_P99, LATENCY_P999, LATENCY_MAX,
        ERRORS_PERCENT, ERRORS_COUNT,
        THROUGHPUT_OPS, THROUGHPUT_ROWS, THROUGHPUT_BYTES, THROUGHPUT_MESSAGES, THROUGHPUT_TOKENS;

        public boolean isLatency() {
            return name().startsWith("LATENCY_");
        }

        public boolean isThroughput() {
            return name().startsWith("THROUGHPUT_");
        }
    }

    public enum Comparison {
        LT("<"), LE("<="), GT(">"), GE(">="), EQ("==");

        public final String symbol;

        Comparison(String symbol) {
            this.symbol = symbol;
        }

        public boolean holds(double actual, double threshold) {
            return switch (this) {
                case LT -> actual < threshold;
                case LE -> actual <= threshold;
                case GT -> actual > threshold;
                case GE -> actual >= threshold;
                case EQ -> actual == threshold;
            };
        }
    }

    public boolean isGlobal() {
        return operation == null;
    }
}

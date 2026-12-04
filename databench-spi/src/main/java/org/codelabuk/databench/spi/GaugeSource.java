package org.codelabuk.databench.spi;

import java.util.Map;

/**
 * Values sampled once per interval and kept as time series in the results, e.g. consumer lag or queue depth.
 */
@FunctionalInterface
public interface GaugeSource {

    GaugeSource NONE = Map::of;

    /** Current values by name. Called from one thread; keep it fast. */
    Map<String, Double> sample() throws Exception;
}

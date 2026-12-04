package org.codelabuk.databench.core.model;

import java.util.Map;

/**
 * The system under test.
 *
 * @param adapter  which adapter talks to it, e.g. {@code flight}
 * @param settings the adapter's connection settings, e.g. {@code endpoint}
 */
public record TargetSpec(String adapter, Map<String, Object> settings) {

    public TargetSpec {
        settings = settings == null ? Map.of() : Map.copyOf(settings);
    }
}

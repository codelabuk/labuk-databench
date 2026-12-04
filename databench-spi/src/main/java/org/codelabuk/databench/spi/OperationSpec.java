package org.codelabuk.databench.spi;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One operation as written in the workload, after placeholders are resolved.
 *
 * @param name     the name in results and SLAs, e.g. {@code scan-level}
 * @param type     the adapter-specific kind, e.g. {@code query}, {@code put}, {@code produce}
 * @param settings everything else the workload gives for this operation (adapter-specific)
 * @param path     where it is in the workload, e.g. {@code operations[0]} - used in error messages
 */
public record OperationSpec(String name, String type, Map<String, Object> settings, String path) {

    public OperationSpec {
        settings = settings == null ? Map.of() : Map.copyOf(settings);
    }

    public boolean has(String key) {
        return settings.get(key) != null;
    }

    public Optional<Object> get(String key) {
        return Optional.ofNullable(settings.get(key));
    }

    /** A required setting. */
    public Object require(String key) {
        Object v = settings.get(key);
        if (v == null) throw new InvalidWorkloadException(path + "." + key, "is required for " + type + " operations");
        return v;
    }

    public Optional<String> string(String key) {
        return get(key).map(String::valueOf);
    }

    public Optional<Integer> integer(String key) {
        return get(key).map(v -> {
            if (v instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())) return n.intValue();
            try {
                return Integer.parseInt(String.valueOf(v).trim());
            } catch (NumberFormatException e) {
                throw new InvalidWorkloadException(path + "." + key, "expected a whole number, got '" + v + "'");
            }
        });
    }

    /** A nested map (e.g. a command written as YAML), or empty. */
    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> map(String key) {
        return get(key).map(v -> {
            if (v instanceof Map<?, ?> m) return (Map<String, Object>) m;
            throw new InvalidWorkloadException(path + "." + key, "expected a map");
        });
    }

    @SuppressWarnings("unchecked")
    public Optional<List<Object>> list(String key) {
        return get(key).map(v -> {
            if (v instanceof List<?> l) return (List<Object>) l;
            throw new InvalidWorkloadException(path + "." + key, "expected a list");
        });
    }

    /** Fails on settings this adapter does not know - catches typos such as {@code fecth}. */
    public void allowOnly(java.util.Set<String> known) {
        for (String key : settings.keySet())
            if (!known.contains(key))
                throw new InvalidWorkloadException(path + "." + key,
                        "unknown setting for " + type + " operations - allowed: " + String.join(", ", new java.util.TreeSet<>(known)));
    }
}

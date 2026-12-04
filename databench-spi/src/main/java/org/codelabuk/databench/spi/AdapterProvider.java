package org.codelabuk.databench.spi;

import java.util.Map;

/**
 * Entry point of a protocol adapter, found with {@link java.util.ServiceLoader}: an adapter module lists its provider
 * in {@code META-INF/services/org.codelabuk.databench.spi.AdapterProvider}, and workloads select it by {@link #type()}
 * ({@code target.adapter: flight}).
 */
public interface AdapterProvider {

    /** The name workloads use, e.g. {@code flight}, {@code kafka}, {@code s3}. */
    String type();

    /**
     * Creates the adapter for one target, e.g. {@code {endpoint: grpc://localhost:9443}}. Called once per worker;
     * the adapter is closed when the worker ends.
     *
     * @throws InvalidWorkloadException when the target settings are wrong - before any load is sent
     */
    Adapter create(Map<String, Object> target);
}

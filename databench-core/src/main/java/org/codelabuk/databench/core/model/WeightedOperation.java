package org.codelabuk.databench.core.model;

import org.codelabuk.databench.spi.OperationSpec;

/**
 * One operation of the mix.
 *
 * @param spec   the operation (name, type, adapter settings)
 * @param weight its share of the mix: it runs weight / total weight of the time
 */
public record WeightedOperation(OperationSpec spec, int weight) {

    public WeightedOperation {
        if (weight < 1) throw new IllegalArgumentException("weight must be at least 1");
    }
}

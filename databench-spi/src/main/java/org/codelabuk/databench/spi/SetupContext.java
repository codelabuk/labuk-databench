package org.codelabuk.databench.spi;

import java.util.List;

/**
 * What {@link Adapter#setup} gets: the worker and all operations of the workload for this target.
 */
public record SetupContext(WorkerContext worker, List<OperationSpec> operations) {

    public SetupContext {
        operations = List.copyOf(operations);
    }
}

package org.codelabuk.databench.core.model;

import java.util.List;

/**
 * A benchmark as the engine runs it: what to call, how hard, for how long, and what counts as passing.
 * Built by the workload loader (databench-workload) from YAML; immutable.
 *
 * @param name        the workload's name (results and comparisons group by it)
 * @param description free text, optional
 * @param target      the system under test and the adapter that talks to it
 * @param execution   workers, warm-up, duration and load
 * @param operations  the operation mix (at least one)
 * @param sla         pass / fail rules, judged on the merged results of all workers
 * @param source      where the workload came from (a file path), for messages and run metadata
 */
public record Workload(String name, String description, TargetSpec target, ExecutionSpec execution,
                       List<WeightedOperation> operations, List<SlaRule> sla, String source) {

    public Workload {
        operations = List.copyOf(operations);
        sla = List.copyOf(sla);
        if (operations.isEmpty()) throw new IllegalArgumentException("a workload needs at least one operation");
    }

    /** Sum of the operation weights - an operation runs weight / totalWeight of the time. */
    public int totalWeight() {
        return operations.stream().mapToInt(WeightedOperation::weight).sum();
    }
}

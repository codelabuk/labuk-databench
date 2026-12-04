package org.codelabuk.databench.spi;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class SpiTest {

    @Test
    void workerSharesAddUpAndDifferByAtMostOne() {
        long total = 0;
        for (int i = 0; i < 3; i++) total += new WorkerContext("r", i, 3).share(10);
        assertEquals(10, total);
        assertEquals(4, new WorkerContext("r", 0, 3).share(10));
        assertEquals(3, new WorkerContext("r", 2, 3).share(10));
        assertEquals(50.0, new WorkerContext("r", 1, 4).share(200.0));
        assertThrows(IllegalArgumentException.class, () -> new WorkerContext("r", 3, 3));
    }

    @Test
    void resultsCarryUnitsAndAFailureAlwaysHasAReason() {
        Result r = Result.success().withRows(10).withBytes(2048);
        assertTrue(r.ok());
        assertEquals(10, r.rows());
        assertEquals(2048, r.bytes());
        assertEquals("failed", new Result(false, " ", 0, 0, 0, 0).error());
        assertThrows(IllegalArgumentException.class, () -> Result.success().withRows(-1));
    }

    @Test
    void operationSpecReportsMistakesWithTheirPath() {
        OperationSpec spec = new OperationSpec("scan", "query", Map.of("fetch", "all", "fecth", "x", "parallel", "3"), "operations[0]");
        assertEquals(3, spec.integer("parallel").orElseThrow());
        InvalidWorkloadException missing = assertThrows(InvalidWorkloadException.class, () -> spec.require("command"));
        assertEquals("operations[0].command", missing.path());
        InvalidWorkloadException typo = assertThrows(InvalidWorkloadException.class, () -> spec.allowOnly(Set.of("fetch", "parallel")));
        assertTrue(typo.getMessage().startsWith("operations[0].fecth: unknown setting"), typo.getMessage());
        InvalidWorkloadException notANumber = assertThrows(InvalidWorkloadException.class,
                () -> new OperationSpec("x", "query", Map.of("parallel", "many"), "operations[1]").integer("parallel"));
        assertEquals("operations[1].parallel", notANumber.path());
    }
}

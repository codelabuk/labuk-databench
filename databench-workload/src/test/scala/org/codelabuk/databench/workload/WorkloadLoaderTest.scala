package org.codelabuk.databench.workload

import java.time.Duration

import scala.jdk.CollectionConverters.*

import org.codelabuk.databench.core.model.{LoadSpec, SlaRule}
import org.codelabuk.databench.spi.InvalidWorkloadException
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class WorkloadLoaderTest:

  private val Example =
    """workload: labukdb-scan
      |description: partition scans under load
      |target:
      |  adapter: flight
      |  endpoint: ${FLIGHT_URI:grpc://localhost:9443}
      |execution:
      |  workers: 4
      |  warmup: 30s
      |  duration: 5m
      |  load: { rate: 200/s }
      |operations:
      |  - name: scan-level
      |    type: query
      |    weight: 80
      |    command: { table: events, predicate: { column: level, op: EQ, literal: ERROR } }
      |    fetch: all
      |    parallel: 3
      |  - name: top-services
      |    type: query
      |    weight: 20
      |    command: { table: events, groupBy: [ service ] }
      |sla:
      |  - op.scan-level.latency.p99 < 800ms
      |  - global.errors.percent < 0.1
      |  - global.throughput.rows >= 50000/s
      |""".stripMargin

  private def parse(text: String, vars: Map[String, String] = Map.empty) =
    WorkloadLoader.parse(text, "w.yaml", vars.get)

  private def error(text: String): InvalidWorkloadException =
    assertThrows(classOf[InvalidWorkloadException], () => parse(text))

  @Test def aCompleteWorkload(): Unit =
    val w = parse(Example)
    assertEquals("labukdb-scan", w.name)
    assertEquals("flight", w.target.adapter)
    assertEquals("grpc://localhost:9443", w.target.settings.get("endpoint"))
    assertEquals(4, w.execution.workers)
    assertEquals(Duration.ofSeconds(30), w.execution.warmup)
    assertEquals(Duration.ofMinutes(5), w.execution.duration)
    assertEquals(LoadSpec.OpenLoop(200.0), w.execution.load)
    val ops = w.operations.asScala
    assertEquals(List("scan-level", "top-services"), ops.map(_.spec.name).toList)
    assertEquals(100, w.totalWeight)
    val scan = ops.head.spec
    assertEquals("query", scan.`type`)
    assertEquals("operations[0]", scan.path)
    assertEquals(3L, scan.settings.get("parallel"))                     // YAML numbers stay numbers
    val command = scan.map("command").get
    assertEquals("events", command.get("table"))
    assertEquals("ERROR", command.get("predicate").asInstanceOf[java.util.Map[?, ?]].get("literal"))
    val sla = w.sla.asScala
    assertEquals(SlaRule("scan-level", SlaRule.Metric.LATENCY_P99, SlaRule.Comparison.LT, 800.0, "op.scan-level.latency.p99 < 800ms"), sla.head)
    assertTrue(sla(1).isGlobal && sla(1).metric == SlaRule.Metric.ERRORS_PERCENT && sla(1).threshold == 0.1)
    assertEquals(50000.0, sla(2).threshold)

  @Test def placeholdersFromVariablesOrDefaults(): Unit =
    assertEquals("grpc://labukdb:9443", parse(Example, Map("FLIGHT_URI" -> "grpc://labukdb:9443")).target.settings.get("endpoint"))
    val e = error("workload: x\ntarget: { adapter: flight, endpoint: ${NO_SUCH_VAR} }")
    assertTrue(e.getMessage.contains("""w.yaml: variable "${NO_SUCH_VAR}" is not set"""), e.getMessage)

  @Test def closedLoopAndDefaults(): Unit =
    val w = parse("""workload: c
                    |target: { adapter: flight }
                    |execution: { duration: 1m, load: { concurrency: 16, thinkTime: 100ms } }
                    |operations: [ { name: q, type: query } ]""".stripMargin)
    assertEquals(1, w.execution.workers)
    assertEquals(Duration.ZERO, w.execution.warmup)
    assertEquals(LoadSpec.ClosedLoop(16, Duration.ofMillis(100)), w.execution.load)
    assertEquals(1, w.operations.get(0).weight)
    assertTrue(w.sla.isEmpty)

  @Test def theLoadSplitsAcrossWorkers(): Unit =
    val w = parse(Example)
    assertEquals(List.fill(4)(LoadSpec.OpenLoop(50.0)), WorkloadLoader.split(w).map(_._2))
    val closed = parse("""workload: c
                         |target: { adapter: flight }
                         |execution: { workers: 3, duration: 1m, load: { concurrency: 10 } }
                         |operations: [ { name: q, type: query } ]""".stripMargin)
    assertEquals(List(4, 3, 3), WorkloadLoader.split(closed).map(_._2.asInstanceOf[LoadSpec.ClosedLoop].concurrency))
    assertEquals(List(1, 1, 0, 0), WorkloadLoader.split(parse(
      """workload: c
        |target: { adapter: flight }
        |execution: { duration: 1m, load: { concurrency: 2 } }
        |operations: [ { name: q, type: query } ]""".stripMargin), 4).map(_._2.asInstanceOf[LoadSpec.ClosedLoop].concurrency))

  @Test def mistakesAreReportedWithFileAndPath(): Unit =
    def msg(text: String) = error(text).getMessage
    val base = "workload: w\ntarget: { adapter: flight }\n"
    val ops = "operations: [ { name: q, type: query } ]\n"
    assertEquals("w.yaml: execution.duraton: unknown key - allowed here: duration, load, warmup, workers",
      msg(base + "execution: { duraton: 1m, load: { rate: 1 } }\n" + ops))
    assertEquals("w.yaml: execution.duration: is required", msg(base + "execution: { load: { rate: 1 } }\n" + ops))
    assertTrue(msg(base + "execution: { duration: 10 minutes, load: { rate: 1 } }\n" + ops).startsWith("w.yaml: execution.duration: expected a duration"))
    assertTrue(msg(base + "execution: { duration: 1m, load: { rate: 1, concurrency: 2 } }\n" + ops).contains("not both"))
    assertTrue(msg(base + "execution: { duration: 1m, load: {} }\n" + ops).contains("needs rate"))
    assertTrue(msg(base + "execution: { duration: 1m, load: { rate: fast } }\n" + ops).startsWith("w.yaml: execution.load.rate: expected a rate"))
    assertEquals("w.yaml: target.adapter: is required", msg("workload: w\ntarget: { endpoint: x }\nexecution: { duration: 1m, load: { rate: 1 } }\n" + ops))
    val exec = "execution: { duration: 1m, load: { rate: 1 } }\n"
    assertTrue(msg(base + exec + "operations: [ { name: q, type: query }, { name: q, type: put } ]").startsWith("w.yaml: operations[1].name: operation 'q' is defined twice"))
    assertEquals("w.yaml: operations[0].type: is required", msg(base + exec + "operations: [ { name: q } ]"))
    assertEquals("w.yaml: operations: at least one operation is required", msg(base + exec + "operations: []"))
    assertEquals("w.yaml: operations[0].weight: must be at least 1", msg(base + exec + "operations: [ { name: q, type: query, weight: 0 } ]"))
    assertTrue(msg(base + exec + ops + "sla: [ op.nope.latency.p99 < 1s ]").startsWith("w.yaml: sla[0]: unknown operation 'nope'"))
    assertTrue(msg(base + exec + ops + "sla: [ global.latency.p42 < 1s ]").contains("unknown metric 'latency.p42'"))
    assertTrue(msg(base + exec + ops + "sla: [ fast please ]").contains("expected '<scope>.<metric> <op> <value>'"))
    assertTrue(msg(base + exec + ops + "dataset: { generator: events }").contains("phase 2"))
    assertTrue(msg(base + exec + ops + "sweep: { concurrency: [1, 2] }").contains("phase 3"))
    assertTrue(msg("workload: [unclosed").startsWith("w.yaml: not valid YAML"))
    assertTrue(msg(base + exec + ops + "extra: 1").startsWith("w.yaml: extra: unknown key"))

package org.codelabuk.databench.workload

import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}
import java.time.Duration

import scala.jdk.CollectionConverters.*

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper
import org.codelabuk.databench.core.model.*
import org.codelabuk.databench.core.model.SlaRule.{Comparison, Metric}
import org.codelabuk.databench.spi.{InvalidWorkloadException, OperationSpec, WorkerContext}

/**
 * Loads a workload YAML into the engine's model. Every mistake is reported with the file and its exact path, e.g.
 * `scan.yaml: execution.duraton: unknown key - allowed here: duration, load, warmup, workers`.
 *
 * {{{
 * workload: labukdb-scan
 * target: { adapter: flight, endpoint: ${FLIGHT_URI:grpc://localhost:9443} }
 * execution: { workers: 1, warmup: 10s, duration: 1m, load: { rate: 200/s } }   # or load: { concurrency: 16 }
 * operations:
 *   - { name: scan-level, type: query, weight: 80, command: { table: events } }
 * sla: [ "op.scan-level.latency.p99 < 800ms", "global.errors.percent < 0.1" ]
 * }}}
 */
object WorkloadLoader:

  private val yaml = YAMLMapper()
  private val NameText = """[A-Za-z0-9][A-Za-z0-9._\-]*"""

  def load(file: Path, variables: String => Option[String] = Placeholders.defaultVariables(Map.empty)): Workload =
    if !Files.isRegularFile(file) then throw InvalidWorkloadException("", s"workload file not found: $file")
    parse(String(Files.readAllBytes(file), StandardCharsets.UTF_8), file.toString, variables)

  def parse(text: String, source: String, variables: String => Option[String]): Workload =
    try parseResolved(Placeholders.resolve(text, variables), source)
    catch case e: InvalidWorkloadException => throw e.inFile(source)

  private def parseResolved(text: String, source: String): Workload =
    val root =
      try Node(yaml.readTree(text), "")
      catch case e: JsonProcessingException =>
        throw InvalidWorkloadException("", s"not valid YAML: ${e.getOriginalMessage} (line ${e.getLocation.getLineNr})")
    if !root.isObject then throw InvalidWorkloadException("", "a workload is a YAML map (workload:, target:, execution:, operations: ...)")

    // phase-2/3 features fail loudly instead of being ignored
    root.opt("dataset").foreach(_.fail("datasets are generated from phase 2 on - not available yet"))
    root.opt("sweep").foreach(_.fail("sweeps arrive in phase 3 - not available yet"))
    root.allowOnly("workload", "description", "target", "execution", "operations", "sla")

    val name = root.str("workload")
    if !name.matches(NameText) then root.get("workload").fail("letters, digits, '.', '_' and '-' only, starting with a letter or digit")

    val t = root.get("target")
    val adapter = t.str("adapter").trim
    if adapter.isEmpty then t.get("adapter").fail("is required")
    val target = TargetSpec(adapter, t.keys.filterNot(_ == "adapter").map(k => k -> t.get(k).toJava).toMap.asJava)

    val execution = parseExecution(root.get("execution"))
    val operations = parseOperations(root.get("operations"))
    val names = operations.map(_.spec.name).toSet
    val sla = root.opt("sla").map(_.list.map(n => parseSla(n, names))).getOrElse(Nil)

    Workload(name, root.optStr("description").orNull, target, execution, operations.asJava, sla.asJava, source)

  private def parseExecution(e: Node): ExecutionSpec =
    e.allowOnly("workers", "warmup", "duration", "load")
    val workers = e.opt("workers").map(_.int).getOrElse(1)
    if workers < 1 then e.get("workers").fail("must be at least 1")
    val warmup = e.opt("warmup").map(_.duration).getOrElse(Duration.ZERO)
    val duration = e.get("duration").duration
    if duration.isZero then e.get("duration").fail("must be above 0")
    val l = e.get("load")
    val load: LoadSpec = (l.has("rate"), l.has("concurrency")) match
      case (true, true)   => l.fail("use either rate (open loop) or concurrency (closed loop), not both")
      case (false, false) => l.fail("needs rate (open loop: operations per second, e.g. 200/s) or concurrency (closed loop: clients, e.g. 16)")
      case (true, false) =>
        l.allowOnly("rate")
        LoadSpec.OpenLoop(Quantities.ratePerSecond(l.str("rate")).fold(l.get("rate").fail, identity))
      case (false, true) =>
        l.allowOnly("concurrency", "thinkTime")
        val c = l.get("concurrency").int
        if c < 1 then l.get("concurrency").fail("must be at least 1")
        LoadSpec.ClosedLoop(c, l.opt("thinkTime").map(_.duration).getOrElse(Duration.ZERO))
    ExecutionSpec(workers, warmup, duration, load)

  private def parseOperations(ops: Node): List[WeightedOperation] =
    val list = ops.list
    if list.isEmpty then ops.fail("at least one operation is required")
    val parsed = list.map { o =>
      if !o.isObject then o.fail("an operation is a map: name, type, weight and its adapter's settings")
      val name = o.str("name")
      if !name.matches(NameText) then o.get("name").fail("letters, digits, '.', '_' and '-' only, starting with a letter or digit")
      val kind = o.str("type").trim
      if kind.isEmpty then o.get("type").fail("is required")
      val weight = o.opt("weight").map(_.int).getOrElse(1)
      if weight < 1 then o.get("weight").fail("must be at least 1")
      val settings = o.keys.filterNot(Set("name", "type", "weight")).map(k => k -> o.get(k).toJava).toMap
      WeightedOperation(OperationSpec(name, kind, settings.asJava, o.path), weight)
    }
    parsed.groupBy(_.spec.name).collectFirst { case (n, dup) if dup.size > 1 => n }.foreach { n =>
      list(parsed.lastIndexWhere(_.spec.name == n)).get("name").fail(s"operation '$n' is defined twice - names must be unique")
    }
    parsed

  // ---------------------------------------------------------------- SLAs

  private val SlaText = """^\s*(global|op\.([A-Za-z0-9][A-Za-z0-9._\-]*?))\.([a-z]+(?:\.[a-z0-9]+)?)\s*(<=|>=|==|<|>)\s*(.+?)\s*$""".r

  private val Metrics: Map[String, Metric] = Map(
    "latency.min" -> Metric.LATENCY_MIN, "latency.mean" -> Metric.LATENCY_MEAN, "latency.p50" -> Metric.LATENCY_P50,
    "latency.p75" -> Metric.LATENCY_P75, "latency.p90" -> Metric.LATENCY_P90, "latency.p95" -> Metric.LATENCY_P95,
    "latency.p99" -> Metric.LATENCY_P99, "latency.p999" -> Metric.LATENCY_P999, "latency.max" -> Metric.LATENCY_MAX,
    "errors.percent" -> Metric.ERRORS_PERCENT, "errors.count" -> Metric.ERRORS_COUNT,
    "throughput" -> Metric.THROUGHPUT_OPS, "throughput.ops" -> Metric.THROUGHPUT_OPS, "throughput.rows" -> Metric.THROUGHPUT_ROWS,
    "throughput.bytes" -> Metric.THROUGHPUT_BYTES, "throughput.messages" -> Metric.THROUGHPUT_MESSAGES,
    "throughput.tokens" -> Metric.THROUGHPUT_TOKENS)

  private val Comparisons = Map("<" -> Comparison.LT, "<=" -> Comparison.LE, ">" -> Comparison.GT, ">=" -> Comparison.GE, "==" -> Comparison.EQ)

  /** `op.<name>.<metric> <op> <value>` or `global.<metric> <op> <value>`. */
  def parseSla(n: Node, operations: Set[String]): SlaRule =
    val text = n.text
    text match
      case SlaText(scope, opName, metricName, cmp, value) =>
        val metric = Metrics.getOrElse(metricName,
          n.fail(s"unknown metric '$metricName' - use latency.{min,mean,p50,p75,p90,p95,p99,p999,max}, errors.{percent,count}, throughput[.{ops,rows,bytes,messages,tokens}]"))
        val operation = Option(opName)
        operation.foreach(o => if !operations(o) then n.fail(s"unknown operation '$o' - defined: ${operations.toList.sorted.mkString(", ")}"))
        val threshold =
          if metric.isLatency then Quantities.duration(value).fold(n.fail, d => d.toNanos / 1e6)
          else if metric.isThroughput then Quantities.ratePerSecond(value).fold(n.fail, identity)
          else value.stripSuffix("%").trim.toDoubleOption.getOrElse(n.fail(s"expected a number, got '$value'"))
        SlaRule(operation.orNull, metric, Comparisons(cmp), threshold, text.trim)
      case _ => n.fail("expected '<scope>.<metric> <op> <value>', e.g. op.scan.latency.p99 < 800ms or global.errors.percent < 0.1")

  // ---------------------------------------------------------------- split

  /** What each worker runs - shown by `databench validate --workers N` before a run. */
  def split(w: Workload, workers: Int = 0): List[(Int, LoadSpec)] =
    val n = if workers > 0 then workers else w.execution.workers
    (0 until n).toList.map(i => i -> w.execution.load.share(WorkerContext("validate", i, n)))

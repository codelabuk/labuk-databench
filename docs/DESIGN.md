# Labuk DataBench — design

*Draft 3 · 2026-12-04 · status: proposal (no code yet) · diagrams: [ARCHITECTURE.md](ARCHITECTURE.md)*

**A Kubernetes-native benchmark platform for data and AI systems — Kafka, Arrow Flight, object storage, SQL engines,
streaming pipelines, LLM inference and vector search — with reproducible workloads and results you can query.**

---

## 1. Purpose

Data and AI systems are judged by throughput, latency and freshness under realistic load, yet each system comes with
its own single-purpose benchmark tool (OpenMessaging Benchmark for messaging, warp for S3, ghz for gRPC, YCSB, TPC
suites, LLMPerf…): different configs, different output formats, different ways to run distributed, no shared place
to compare results.

DataBench is **one platform** for these workloads:

- **one workload format** for every system,
- **one way to run** — one machine or many workers on Kubernetes,
- **one results store** (Arrow / Parquet, queryable) with **run comparison and parameter sweeps**,
- **end-to-end pipeline benchmarks** that single-system tools cannot do — e.g. events produced to Kafka, processed by
  Flink / Spark into Iceberg, queried by a SQL engine: throughput, latency **and data freshness** together.

It does not try to beat the specialised tools at their own job; its value is integration, reproducibility and the
pipeline view.

### What makes it different

1. **The end-to-end pipeline benchmark** — Kafka → Flink / Spark → Iceberg on MinIO → query, measured as one system:
   ingest throughput, query latency *under ingestion*, and **data freshness**. Single-system tools measure one box;
   real data platforms fail between the boxes.
2. **One workload format, one way to run, one results store** for Kafka, Arrow Flight, object storage, SQL engines and
   (later) LLM / vector systems — one machine or many Kubernetes workers.
3. **Results are data** — Parquet with mergeable histograms: comparisons, regressions and sweeps are queries; every
   run is reproducible (frozen workload, dataset, versions).
4. **Arrow Flight as a first-class target** — rows/s, bytes/s, time to first batch; almost no tooling exists for it.
5. **Data and AI on one platform** (phase 6) — the data path and the inference / retrieval path of a RAG or agent
   system measured with the same workflow.

Not claimed: being faster or more detailed than OpenMessaging Benchmark at Kafka, warp at S3, ghz at gRPC or the TPC
suites at SQL engines — they remain the reference for a single system.

### Who it is for

| Audience | Use |
|---|---|
| The author's own systems (LabukDB first) | Regression and capacity benchmarks on every change; evidence for performance claims |
| Data platform engineers (Kubernetes, on-prem or cloud) | Size Kafka / object storage / Flink / Spark / query engines; compare configurations; capacity planning |
| Teams choosing between options | Same workload, comparable results: acks=1 vs all, MinIO vs another S3, Iceberg vs Delta, engine A vs B |
| AI infrastructure engineers (phase 6+) | Inference and retrieval capacity: tokens/s, time to first token, vector search latency vs recall |

**Not for:** functional / API testing of business applications, LLM answer-quality evaluation, building agents.

---

## 2. Decisions so far

| # | Decision |
|---|---|
| D1 | A **new, separate project and repository**. The Gatling-based performance-testing platform is a different product and stays as it is |
| D2 | **Gatling is not the core.** DataBench has its own small load engine (open and closed loop, HdrHistogram latency, data-unit counters, gauges) |
| D3 | **Protocol adapters** behind one interface; each adapter keeps its own semantics and metrics (rows, bytes, messages, tokens…) |
| D4 | **Results are data**: Arrow / Parquet files per run, mergeable histograms, queryable with any engine (LabukDB included, as a user) |
| D5 | **No HTTP / REST API adapter** at first (gRPC covers service RPC) |
| D6 | **Kafka: our own adapter** (not a wrapper around OpenMessaging Benchmark) |
| D7 | **Data platform first, then AI infrastructure.** Flagship: the **end-to-end pipeline benchmark** (Kafka → Flink / Spark → Iceberg → query) |
| D9 | **Spark and Flink are benchmarked, not built**: DataBench drives and observes jobs that run on their own operators (load in, metrics and freshness out) |
| D10 | **S3 / MinIO** is the results store (phase 1), the dataset and lakehouse storage (phases 2, 5) and a **benchmark target** of its own (adapter in phase 4) |
| D8 | Reusing any code or design from the earlier Gatling-based platform only after **ownership is confirmed in writing**; otherwise re-implement from this document |
| D11 | **The Arrow Flight adapter is part of phase 1**, so the first phase ends with a real benchmark (LabukDB) rather than a test adapter |
| D12 | **Dashboard: FastAPI + React** — a different, benchmark-centred view (workloads, benchmark runs, adapter-specific units, compare, sweeps, pipeline view), not the test-run view of the Gatling platform |
| D13 | **Operators:** we build one — `databench-operator` (`Benchmark` resource). Kafka (Strimzi), Flink and Spark run on their own open-source operators; ours only starts / attaches to their resources and reads their status |
| D14 | **Prometheus / Grafana are optional, not required.** Results of record are DataBench's own Parquet + histograms. Workers expose `/metrics` (phase 2); a Prometheus collector stores system-under-test metrics (CPU, memory, disk, network) with each run (phase 3); a Grafana dashboard JSON ships as an extra |

LabukDB is a **separate project** with its own roadmap (Flight SQL, authentication, an MCP server for agents); in
DataBench it is only a benchmark *target*.

---

## 3. Roadmap — target by phase

| Phase | Goal | Engine & core | Adapters / targets | Dashboard | Operations & infra | Done when (demo) |
|---|---|---|---|---|---|---|
| **1. Core + first target** | Trustworthy benchmark of a Flight server **from one machine** | Workload YAML + validation · engine: open / closed loop, warm-up, phases, virtual threads, intended-start latency · recorder: HdrHistogram, counters, gauges, self-monitor · Parquet results, `run.json`, `summary.json`, SLAs · CLI `validate`, `run` | **Arrow Flight** (DoGet all / first / none + parallel, DoPut; rows, bytes, time to first batch) → **LabukDB** · test adapter | — | Local only | `databench run labukdb-scan.yaml` → results folder; percentiles match a reference; a slowed server shows its real latency; a saturated generator is flagged |
| **2. Distributed + data + UI** | The same benchmark on **N workers on Kubernetes**, on generated data, visible in a UI | Per-worker split, common start time · **datagen**: seeded events / orders / logs at scale factors → Parquet / Iceberg / Delta | Flight on generated datasets | **v1 (FastAPI + React):** Runs, run detail (live panels), Workloads, results view, History, **local mode** | **databench-operator** (`Benchmark` CRD: validate / prepare / workers / finalize Jobs, spreading) · Helm charts · workers expose **`/metrics`** | 4 workers vs LabukDB on 10 GB generated data; merged results = sum of workers; the same run works locally |
| **3. Compare + sweeps** | Answer *"is it faster? where does it break?"* | Full run metadata (versions, dataset, cluster, config hash) · sweeps: workload × parameter matrix · regression thresholds · CLI `compare` for CI | — | **Compare** (deltas, regressions) · **Sweeps** (curves) | **Prometheus collector**: system-under-test CPU / memory / disk / network stored with each run · optional Grafana JSON | Concurrency sweep 8 → 64 curve; two LabukDB versions compared, regression flagged; MinIO / broker CPU next to results |
| **4. Kafka + object storage** | Benchmark the two core data-platform building blocks | Gauges over time (lag) · clock-skew handling for end-to-end latency | **Kafka:** produce, consume, **end-to-end latency**, **lag**, topic setup · **S3 / MinIO:** PUT / GET / LIST / DELETE / multipart by object size and concurrency | Panels: msg/s, lag, end-to-end p99; bytes/s by object size | **Strimzi** set-up guide for test clusters | acks=1 vs acks=all compared; MinIO throughput curve by object size |
| **5. Pipeline (flagship)** | Measure a **real pipeline end to end** | Pipeline workload type · **freshness probe** (marker events → visible in a query) | Kafka load → **Flink** (`FlinkDeployment`) **or Spark** (`SparkApplication`) → **Iceberg on MinIO** → query (LabukDB) · Flink / Spark REST metric collectors | **Pipeline view:** stages, freshness distribution, per-stage throughput, backpressure | Flink operator / Spark operator (existing) | 50k msg/s: freshness p50 / p99, query latency *under ingestion*, per-stage throughput in one report |
| **6. AI infrastructure** | The same workflow for **inference and retrieval** | Streaming sub-events (first token, inter-token) | **LLM** (OpenAI-compatible: vLLM, Ollama, hosted APIs) · **embeddings** · **vector search** (latency vs **recall@k**) | AI panels: tokens/s, time to first token, recall vs latency | — | Tokens/s curve by concurrency; vector-DB latency-vs-recall curve |
| **Later** | Wider coverage | — | JDBC, gRPC · Spark SQL / Flink SQL batch benchmarks (TPC-H / DS-style) · RAG end to end · agent / MCP tool-call load · agentic-analytics benchmark | Login / SSO, Datasets page | — | — |

Every phase: tests for each module, docs (README, design, diagrams) and results compatible with earlier phases. Each
phase ends with a complete, demonstrable result; the project can stop after any phase.

---

## 4. Architecture

The diagrams — system context, modules, run lifecycle, inside a worker, the pipeline benchmark, results and
deployment — are in **[ARCHITECTURE.md](ARCHITECTURE.md)**.

| Component | Responsibility |
|---|---|
| **Workload loader** | YAML → model; `${NAME}` placeholders; validation with exact file + path errors; per-worker split preview |
| **Engine** | Drives operations at a target rate (open loop) or concurrency (closed loop); phases (warm-up, steady, ramp); records latency from the **intended** start time (coordinated omission); stops on duration / count / error budget |
| **Adapters** | Protocol-specific: connect, generate operations, measure units; one module each (`adapter-flight`, `adapter-kafka`, …) |
| **Metrics** | HdrHistogram per operation per interval (1 s), counters (ops, errors, rows, bytes, messages, tokens), gauges (lag, queue depth) |
| **Results** | Each worker writes Parquet per interval; run metadata as JSON; merging = concatenating rows + adding histograms |
| **Control plane** | Kubernetes operator: `Benchmark` resource → validate → setup (datasets, topics) → N workers with a common start → finalize (summary). Local runner: the same phases as processes |
| **Dashboard** | Runs, live view, adapter-aware panels, compare, sweeps |

**Language and runtime (proposed):** Java 21 — virtual threads make blocking clients (JDBC, Flight, Kafka consumers)
simple and cheap; the Kafka, Arrow, gRPC and Kubernetes libraries are Java-first; same JVM as LabukDB. Dashboard:
Python (FastAPI or Flask) + React, as before. To confirm in §13.

---

## 5. Workload format

```yaml
workload: labukdb-scan
description: partition scans under rising concurrency
target:
  adapter: flight
  endpoint: ${FLIGHT_URI:grpc://localhost:9443}

dataset:                      # optional: generate before the run (phase 2)
  generator: events
  scale: 10GB
  format: delta
  location: s3://bench-data/events-10g
  partitionBy: [ level ]

execution:
  workers: 4
  warmup: 30s
  duration: 5m
  load:                       # open loop: operations per second (total, split across workers)
    rate: 200/s
    # or closed loop:  concurrency: 32
  sweep:                      # optional: one run per combination (phase 3)
    concurrency: [ 8, 16, 32, 64 ]

operations:                   # weighted mix
  - name: scan-level
    weight: 80
    type: query
    command: { table: events, predicate: { column: level, op: EQ, literal: "${level}" } }
    fetch: all
  - name: top-services
    weight: 20
    type: query
    command: { table: events, groupBy: [ service ], aggregates: [ { function: COUNT, column: id, outputName: n } ] }

sla:
  - op.scan-level.latency.p99 < 800ms
  - global.errors.percent < 0.1
```

Kafka example (phase 4):

```yaml
workload: orders-ingest
target: { adapter: kafka, bootstrap: ${KAFKA:localhost:9092} }
setup:
  topics: [ { name: orders, partitions: 24, replication: 3 } ]
execution: { workers: 6, warmup: 1m, duration: 10m }
operations:
  - name: produce
    type: produce
    topic: orders
    rate: 120000/s
    message: { size: 1KB, key: random, valueGenerator: json-order }
    producer: { acks: all, linger.ms: 5, compression.type: lz4, batch.size: 131072 }
  - name: consume
    type: consume
    topic: orders
    group: bench-consumers
    consumers: 12
    measure: [ endToEndLatency, lag ]
```

Pipeline example (phase 5):

```yaml
workload: orders-pipeline
pipeline:
  source:    { adapter: kafka, topic: orders, rate: 50000/s }
  job:       { engine: flink, deployment: orders-to-iceberg }     # an existing FlinkDeployment / SparkApplication
  sink:      { format: iceberg, table: lake.orders }
  query:     { adapter: flight, endpoint: grpc://labukdb:9443, operations: [ ... ], concurrency: 16 }
  freshness: { probeEvery: 1s, timeout: 5m }                      # marker events: produced -> visible in a query
execution: { duration: 15m, warmup: 2m }
```

---

## 6. Engine model

- **Open loop** (the default for throughput tests): operations are *scheduled* at the target rate; latency is
  measured from the scheduled time, so a slow system cannot hide queueing delay (**coordinated omission** handled).
  Rate shapes: constant, ramp, steps.
- **Closed loop:** N concurrent clients, each issuing the next operation when the previous one completes (optional
  think time) — the right model for "how many concurrent queries can it serve".
- **Phases:** warm-up (excluded from results), steady state, optional ramp; stop on duration, operation count or
  error budget.
- **Distribution:** totals are split across workers (rates divided; concurrency divided, remainder to the first
  workers); data keys / partitions sliced round-robin; all workers start at one timestamp.
- **Self-monitoring:** every worker reports its own CPU, memory and GC; results from a saturated load generator are
  flagged, not silently trusted.

---

## 7. Adapter interface (sketch)

```java
public interface Adapter {
    String type();                                          // "flight", "kafka", "llm", ...
    void validate(OperationSpec spec);                      // fail at load time with the YAML path
    void setup(SetupContext ctx) throws Exception;          // topics, datasets, connections (once per run or worker)
    Operation prepare(OperationSpec spec, WorkerContext w); // per operation definition
    void teardown() throws Exception;
}

public interface Operation {
    /** Runs one operation; called on a virtual thread. Latency is measured by the engine from the intended start. */
    Result execute(OperationContext ctx) throws Exception;
}

public record Result(boolean ok, String error, long rows, long bytes, long messages, long tokens) {}

public interface GaugeSource {                              // e.g. Kafka consumer lag, queue depth
    Map<String, Double> sample();
}
```

Streaming adapters (Kafka consumers, LLM token streams) report **timed sub-events** (first byte / first token) through
`OperationContext.mark(...)`, which become their own histograms (time to first token, inter-token latency).

---

## 8. Metrics and results

```
s3://bench-results/runs/<run-id>/
├── run.json                    workload, resolved config, dataset, versions, cluster, workers, start / end, status
├── workload/                   the exact workload files used (frozen at start)
├── metrics/worker-<i>.parquet  one row per worker × interval (1 s) × operation
├── gauges/worker-<i>.parquet   time series of gauges
└── summary.json                totals, percentiles, SLA verdict (for the dashboard)
```

`metrics` columns: `run_id, worker, ts, operation, ops, errors, rows, bytes, messages, tokens,
latency_hist (HdrHistogram, compressed), p50, p95, p99, max`. Histograms add exactly, so worker and interval results
merge without a log-merge step; percentiles of any window or group are exact.

Comparisons and sweeps are queries over these files (any engine — LabukDB, DuckDB, Spark).

---

## 9. Adapters in detail

### Arrow Flight (phase 2)
Operations: `query` (GetFlightInfo + DoGet on all / first / none endpoints, parallel endpoint fetch), `put` (DoPut
batches from generated rows), `schema`. Units: rows, bytes, batches; sub-events: plan time, time to first batch.
Target-specific command templates (LabukDB's JSON query shape first; Flight SQL when targets support it).

### Data generator (phase 2)
Deterministic (seeded) synthetic datasets — events / orders / logs shapes — at scale factors, written as Parquet,
Iceberg or Delta to object storage or disk, partitioned as requested; generated once and reused, described in
`run.json` so results stay comparable.

### Kafka (phase 4)
- **produce:** rate, message size / generator, keys, partitions, producer configs; units messages + bytes; latency =
  send → ack.
- **consume:** consumer groups, N consumers; throughput; **lag** gauge (AdminClient, per partition).
- **end-to-end latency:** producer stamps a header; consumers compute receive − produce. Across machines this needs
  synchronised clocks (chrony / NTP); the report states the clock-skew assumption, and a same-worker mode avoids it.

### S3 / object storage (phase 4)
PUT, GET, LIST, DELETE and multipart operations; object-size distributions (e.g. 4 KB … 1 GB); concurrency and
key-space patterns; units bytes and objects; latency per operation and size class. Works against MinIO and any
S3-compatible store (same SigV4 signing).

### Pipeline (phase 5) — Spark and Flink are benchmarked, not built
DataBench does not run or build the processing job's code; it orchestrates around it: starts or attaches to a
`FlinkDeployment` / `SparkApplication`, drives the Kafka source, runs query clients against the sink, and runs a
**freshness probe** — marker events with unique ids, polled through the query path until visible → the freshness
distribution. Per-stage metrics come from the engines' REST APIs (Flink: records in/out per second, backpressure,
checkpoint duration; Spark: batch / stage duration, input rate).

### AI infrastructure (phase 6)
- **LLM inference** (OpenAI-compatible endpoints: vLLM, Ollama, hosted APIs): streaming requests; time to first
  token, inter-token latency, tokens/s, request latency, concurrency limits; prompt datasets with length
  distributions; cost per 1k requests when prices are configured.
- **Embeddings:** documents/s and latency by batch size.
- **Vector search** (pgvector, Qdrant, Milvus …): ingest rate; query latency **vs recall@k** against brute-force
  ground truth; filtered search.

---

## 10. Dashboard

FastAPI (typed models, async endpoints for live metrics) + React. Same layout in Kubernetes mode and **local mode**
(runs as processes, results in a folder). v1 (phase 2): Runs, Run detail, Workloads, results view, History; Compare
and Sweeps in phase 3; Pipeline view in phase 5; AI panels in phase 6.

| Page | Content |
|---|---|
| Workloads | Saved workload suites (YAML editor, validation, per-worker split preview) |
| Runs | Active and recent runs; phases; workers |
| Run detail | Adapter-aware live panels (ops/s, rows/s, bytes/s, msg/s, tokens/s, lag, latency percentiles over time), per-operation table, worker health (CPU / saturation flags), logs |
| Compare | Two or more runs side by side: deltas, regressions highlighted |
| Sweeps | Curves: throughput vs concurrency, latency vs rate, recall vs latency |
| History | All runs; delete |
| Pipeline (phase 5) | One run across stages Kafka → job → table → query; freshness distribution; per-stage throughput and backpressure |

Vocabulary: *workload*, *benchmark run*, *operations*, *workers*, *clients* — no "virtual users", no test-tool
references.

---

## 11. Non-goals

- Functional / API testing of business applications (a separate product).
- LLM answer-quality evaluation, prompt management, agent frameworks.
- Replacing Prometheus / Grafana: DataBench measures workloads; it exposes `/metrics` and can pull system-under-test
  metrics from Prometheus into its results (D14), but monitoring stays with those tools.

---

## 12. Risks

| Risk | Mitigation |
|---|---|
| Scope creep (many adapters) | Phases end with complete deliverables; stop after any phase |
| Load generator becomes the bottleneck (Arrow decoding, serialization) | Self-monitoring and saturation flags; more workers; adapter-level batching |
| Benchmark credibility | Coordinated omission, warm-up, fixed seeded datasets, frozen config + versions in `run.json` |
| Cross-machine end-to-end latency | Clock sync requirement stated; same-worker mode |
| Test infrastructure cost (Kafka / Flink clusters) | Strimzi and the Flink operator on the existing Kubernetes cluster; small default sizes |
| Ownership of reused code | D8 — confirm in writing before reusing anything from the earlier platform |

---

## 13. Open questions

1. **Languages (proposed):** Java 21 for `databench-core` (engine, recorder, SPI), the adapters and the operator;
   Scala 3 at the edges — datagen, results analysis (compare, sweeps), the workload model and the CLI. Rule: Scala
   modules may depend on Java modules, never the reverse; one Maven build. *To confirm.*
2. **Name and license:** "Labuk DataBench", Apache 2.0?
3. **Pipeline engine first (before phase 5):** Flink (streaming-native, Nexmark heritage) or Spark Structured Streaming
   (already on the existing cluster)?
4. **Query side of the pipeline:** LabukDB only, or also an engine such as Trino for comparison?

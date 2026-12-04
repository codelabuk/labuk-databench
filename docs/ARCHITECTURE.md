# Labuk DataBench — architecture

How the pieces fit together. The why, the decisions and the roadmap are in [DESIGN.md](DESIGN.md).
Diagram sources are in [`architecture/`](architecture/): Mermaid (`.mmd`, rendered below by GitHub) and PlantUML
(`.puml`, same views, colour-coded with [`_theme.iuml`](architecture/_theme.iuml)).

---

## 1. System context

```mermaid
%% 1. System context: who uses Labuk DataBench, what runs where, what it measures
flowchart LR
    eng(["Data / platform engineer"])
    ci(["CI pipeline<br/>regression benchmarks"])

    subgraph ways["Ways in"]
        cli["databench CLI<br/>validate | run | submit | compare"]
        ui["Dashboard<br/>workloads, runs, live view,<br/>compare, sweeps"]
    end

    subgraph k8s["Kubernetes cluster"]
        direction TB
        subgraph ns["namespace: databench"]
            op["databench-operator<br/>Benchmark resource"]
            prep["prepare job<br/>datasets, topics, tables"]
            workers["workers x N<br/>engine + adapters<br/>live metrics"]
            fin["finalize job<br/>summary, SLAs"]
        end
        subgraph sut["Systems under test"]
            kafka[("Kafka<br/>(Strimzi)")]
            jobs["Flink / Spark jobs<br/>(their own operators)"]
            flight["Arrow Flight servers<br/>e.g. LabukDB"]
            ai["LLM inference,<br/>vector databases (phase 6)"]
        end
        minio[("MinIO / S3<br/>datasets · Iceberg tables · results")]
        prom["Prometheus / Grafana<br/>(optional)"]
    end
    qe["Any SQL engine<br/>LabukDB, DuckDB, Spark ...<br/>queries over results"]

    eng --> ui
    eng --> cli
    ci --> cli
    ui -->|"create / list / delete"| op
    cli -->|"Benchmark resource"| op
    cli -.->|"local mode: processes"| workers
    op -->|"creates Jobs"| prep & workers & fin
    prep -->|"generate datasets"| minio
    prep -->|"create topics"| kafka
    workers -->|"produce / consume"| kafka
    workers -->|"start / observe jobs"| jobs
    workers -->|"queries, DoGet / DoPut"| flight
    workers -->|"PUT / GET / LIST"| minio
    workers -->|"inference, search"| ai
    jobs -->|"read"| kafka
    jobs -->|"write Iceberg"| minio
    flight -->|"read tables"| minio
    workers -->|"metrics per interval (Parquet)"| minio
    fin -->|"summary"| minio
    ui -->|"live metrics"| workers
    ui -->|"results, comparisons"| minio
    prom -.->|"scrape"| workers
    fin -.->|"pull system-under-test metrics (phase 3)"| prom
    qe -.->|"SQL"| minio
```

<sub>Source: [`architecture/01-system-context.mmd`](architecture/01-system-context.mmd) · PlantUML: [`architecture/01-system-context.puml`](architecture/01-system-context.puml)</sub>

Engineers start benchmarks from the **dashboard** or the **CLI** (CI uses the CLI for regression runs). On Kubernetes a
`Benchmark` resource is created; the **operator** runs it as Jobs: *validate* → *prepare* (datasets, topics, tables)
→ *workers* (the load, N pods with one start time) → *finalize* (summary, SLAs). Workers talk to the **systems under
test** through adapters, and write their measurements to **MinIO / S3** as Parquet. Without Kubernetes, the CLI runs
the same phases as local processes. DataBench never builds the systems it measures: Kafka, Flink, Spark, LabukDB and
AI services run as they would in production, with their own operators.

## 2. Modules

```mermaid
%% 2. Modules of the repository and how they depend on each other
flowchart TB
    subgraph repo["labuk-databench repository"]
        direction TB
        subgraph core["databench-core - Java 21"]
            c_workload["workload<br/>YAML loader, placeholders,<br/>validation, per-worker split"]
            c_engine["engine<br/>open / closed loop scheduler,<br/>phases, virtual threads"]
            c_metrics["metrics<br/>HdrHistogram recorder,<br/>counters, gauges, self-monitor"]
            c_results["results<br/>Parquet writer, run.json,<br/>merge + summary, SLAs"]
            c_spi["spi<br/>Adapter, Operation,<br/>GaugeSource, Result"]
        end
        datagen["databench-datagen - Scala 3<br/>seeded generators -> Parquet / Iceberg / Delta"]
        subgraph adapters["adapters, one module each - Java 21"]
            a_flight["adapter-flight<br/>phase 1"]
            a_kafka["adapter-kafka<br/>phase 4"]
            a_s3["adapter-s3<br/>phase 4"]
            a_pipe["adapter-pipeline<br/>Flink, Spark, freshness probe<br/>phase 5"]
            a_ai["adapter-llm, adapter-vector<br/>phase 6"]
            a_more["adapter-jdbc, adapter-grpc<br/>later"]
        end
        cli["databench-cli - Scala 3<br/>validate, run (local), submit,<br/>status, compare"]
        operator["databench-operator - Java 21<br/>Benchmark CRD, reconciler, Jobs"]
        dash["databench-dashboard<br/>FastAPI + React"]
        analysis["databench-analysis - Scala 3<br/>compare, sweeps, regressions"]
        charts["Helm charts<br/>operator, dashboard"]
    end

    libs["Libraries: Arrow / Flight, kafka-clients,<br/>Iceberg, Parquet, HdrHistogram,<br/>Java Operator SDK, fabric8"]

    c_engine --> c_workload & c_metrics & c_spi
    c_results --> c_metrics
    a_flight & a_kafka & a_s3 & a_pipe & a_ai & a_more -.->|"implement"| c_spi
    a_pipe --> a_kafka
    cli --> c_engine & c_results & datagen
    cli -.->|"adapters on the classpath"| adapters
    operator -.->|"pods run the worker image (cli)"| cli
    analysis --> c_results
    cli --> analysis
    dash -.->|"reads"| c_results
    dash -.->|"Benchmark resources"| operator
    core & datagen & adapters --> libs
    charts -.-> operator & dash
```

<sub>Source: [`architecture/02-modules.mmd`](architecture/02-modules.mmd) · PlantUML: [`architecture/02-modules.puml`](architecture/02-modules.puml)</sub>

| Module | Contents |
|---|---|
| `databench-core` | `workload` (YAML, placeholders, validation, split), `engine` (scheduler, phases, virtual threads), `metrics` (HdrHistogram, counters, gauges, self-monitor), `results` (Parquet, run.json, summary, SLAs), `spi` (the adapter interface) |
| `databench-datagen` | Seeded, deterministic dataset generators → Parquet / Iceberg / Delta at scale factors |
| `adapter-*` | One module per protocol: Flight (phase 1), Kafka and S3 (phase 4), pipeline (phase 5), LLM and vector (phase 6), JDBC and gRPC (later) |
| `databench-cli` | `validate`, `run` (local), `submit`, `status`, `compare`; also the worker binary in pods |
| `databench-operator` | `Benchmark` CRD, reconciler, Jobs (Java Operator SDK) |
| `databench-dashboard` | FastAPI + React |

## 3. Lifecycle of a run

```mermaid
%% 3. Lifecycle of one benchmark run
sequenceDiagram
    autonumber
    actor E as Engineer
    participant UI as Dashboard / CLI
    participant K as Kubernetes API
    participant O as databench-operator
    participant P as prepare job
    participant W as workers (x N)
    participant S as Systems under test
    participant M as MinIO / S3
    participant F as finalize job

    E->>UI: start workload (parameters, workers, sweep)
    UI->>K: create Benchmark
    O->>K: reconcile
    O->>K: Job "validate" (workload + per-worker split)
    O->>K: Job "prepare"
    P->>M: generate dataset (if not there yet, seeded)
    P->>S: create topics / tables, warm caches
    O->>K: Indexed Job "workers" (START_AT = now + delay)
    W->>M: read frozen workload, dataset description
    W->>W: wait for START_AT
    rect rgba(46,139,87,0.08)
    Note over W,S: warm-up (excluded from results)
    W->>S: operations at the planned rate / concurrency
    end
    rect rgba(47,111,214,0.08)
    Note over W,S: steady state
    loop every interval (1 s)
        W->>S: operations (latency from the intended start time)
        W->>W: histograms + counters + gauges per operation
    end
    W->>M: metrics/worker-i.parquet, gauges/worker-i.parquet (flushed in batches)
    UI->>W: live metrics (every few seconds)
    end
    O->>K: Job "finalize" (all workers done)
    F->>M: read all intervals, add histograms
    F->>M: summary.json + SLA verdict
    F-->>O: result
    O->>K: status Completed, Passed / SLAFailed
    UI->>M: results, compare with earlier runs
    UI-->>E: curves, percentiles, regressions
```

<sub>Source: [`architecture/03-run-lifecycle.mmd`](architecture/03-run-lifecycle.mmd) · PlantUML: [`architecture/03-run-lifecycle.puml`](architecture/03-run-lifecycle.puml)</sub>

## 4. Inside a worker

```mermaid
%% 4. Inside one worker: from the workload to measured operations
flowchart LR
    subgraph input["Workload (frozen copy)"]
        wl["workload.yaml<br/>target, operations + weights,<br/>load, phases, SLAs"]
        share["this worker's share<br/>index i of N"]
    end

    subgraph engine["Engine"]
        sched["Scheduler<br/>open loop: intended start times at the rate<br/>closed loop: C clients"]
        mix["Operation mix<br/>weighted choice"]
        vt["Virtual threads<br/>one per in-flight operation"]
    end

    subgraph adapter["Adapter (e.g. Kafka, Flight, S3)"]
        prep["prepare(spec)"]
        exec["execute(ctx)<br/>-> ok, rows, bytes, messages, tokens"]
        marks["ctx.mark(first batch / first token)"]
        gauges["GaugeSource<br/>lag, queue depth"]
    end

    subgraph rec["Recorder"]
        lat["latency = end - intended start<br/>(coordinated omission handled)"]
        hist["HdrHistogram per operation<br/>+ per mark"]
        cnt["counters: ops, errors,<br/>rows, bytes, messages, tokens"]
        roll["interval roller (1 s)"]
        self["self-monitor<br/>CPU, GC, backlog -> saturation flag"]
    end

    out_p[("metrics/worker-i.parquet<br/>gauges/worker-i.parquet")]
    out_live["live metrics endpoint<br/>dashboard, Prometheus"]
    sut[("System under test")]

    wl & share --> sched
    sched --> mix --> vt
    wl --> prep
    vt --> exec
    exec --> sut
    exec --> marks
    exec --> lat --> hist
    exec --> cnt
    marks --> hist
    gauges --> roll
    hist & cnt --> roll
    self --> roll
    roll --> out_p
    roll --> out_live
```

<sub>Source: [`architecture/04-engine.mmd`](architecture/04-engine.mmd) · PlantUML: [`architecture/04-engine.puml`](architecture/04-engine.puml)</sub>

- **Open loop:** operations are scheduled at the target rate and latency is measured from the *intended* start, so a
  slow system cannot hide its queueing delay (coordinated omission).
- **Closed loop:** C clients, each issuing the next operation when the previous one completes.
- Every operation runs on a **virtual thread**: blocking clients (JDBC, Flight, Kafka) stay simple and cheap.
- The **self-monitor** flags a saturated load generator, so its results are never silently trusted.

## 5. The flagship: pipeline benchmark

```mermaid
%% 5. The flagship: an end-to-end pipeline benchmark (Kafka -> Flink / Spark -> Iceberg on MinIO -> query)
flowchart LR
    subgraph db["DataBench workers"]
        prod["producers<br/>adapter-kafka<br/>N msg/s, message shape"]
        probe["freshness probe<br/>marker events: id + produced-at"]
        qc["query clients<br/>adapter-flight (LabukDB)<br/>concurrency C"]
        col["engine metrics collector<br/>Flink / Spark REST, Kafka lag"]
    end

    subgraph pipe["Pipeline under test (not built by DataBench)"]
        topic[("Kafka topic")]
        job["Flink job (FlinkDeployment)<br/>or Spark Structured Streaming<br/>(SparkApplication)"]
        ice[("Iceberg table<br/>on MinIO")]
        qe["Query engine<br/>LabukDB (Flight)<br/>later also Trino"]
    end

    res[("Results<br/>throughput, latency,<br/>freshness, engine metrics")]

    prod -->|"events"| topic
    probe -->|"markers"| topic
    topic --> job
    job -->|"commits"| ice
    qe -->|"reads"| ice
    qc -->|"queries under ingestion"| qe
    probe -.->|"poll until marker visible"| qe
    col -.->|"records/s, backpressure,<br/>checkpoints, batch duration"| job
    col -.->|"consumer lag"| topic

    prod -->|"produce latency, msg/s"| res
    qc -->|"query latency, rows/s"| res
    probe -->|"freshness = visible - produced"| res
    col -->|"per-stage gauges"| res
```

<sub>Source: [`architecture/05-pipeline-benchmark.mmd`](architecture/05-pipeline-benchmark.mmd) · PlantUML: [`architecture/05-pipeline-benchmark.puml`](architecture/05-pipeline-benchmark.puml)</sub>

DataBench **does not build or run the pipeline's code**: the Flink job (`FlinkDeployment`) or the Spark Structured
Streaming job (`SparkApplication`) is the system under test. DataBench drives it (Kafka load), watches it (Flink /
Spark REST metrics, consumer lag), queries its output while it runs, and measures **freshness** with marker events:
the time from *produced to Kafka* to *visible in a query*.

## 6. Results

```mermaid
%% 6. Results: one folder per run, data that any engine can query
flowchart LR
    subgraph run["s3://bench-results/runs/RUN-ID/"]
        meta["run.json<br/>workload, resolved config, dataset,<br/>versions, cluster, workers, status"]
        frozen["workload/<br/>exact files used"]
        metrics[("metrics/worker-i.parquet<br/>run, worker, ts, operation, ops, errors,<br/>rows, bytes, messages, tokens,<br/>latency histogram, p50/p95/p99/max")]
        gauges[("gauges/worker-i.parquet<br/>run, worker, ts, name, value")]
        summary["summary.json<br/>totals, percentiles, SLA verdict"]
    end

    workers["workers"] -->|"every interval"| metrics
    workers --> gauges
    fin["finalize job"] -->|"add histograms (exact)"| summary
    metrics --> fin

    subgraph use["Using the results"]
        dash["Dashboard<br/>run detail, compare, sweeps"]
        sql["SQL over all runs<br/>LabukDB, DuckDB, Spark"]
    end
    summary --> dash
    meta --> dash
    metrics --> dash
    metrics & gauges & meta --> sql
    sql -->|"regressions, curves,<br/>throughput vs concurrency"| dash
```

<sub>Source: [`architecture/06-results.mmd`](architecture/06-results.mmd) · PlantUML: [`architecture/06-results.puml`](architecture/06-results.puml)</sub>

## 7. Deployment

```mermaid
%% 7. Deployment: images, charts and the systems DataBench benchmarks, on one Kubernetes cluster
flowchart TB
    subgraph build["Build (developer / CI)"]
        mvn["mvn install<br/>core, adapters, cli, operator, CRD"]
        img_w["databench-worker image<br/>(cli + adapters)"]
        img_o["databench-operator image"]
        img_d["databench-dashboard image"]
        mvn --> img_w & img_o
    end
    reg[("Container registry")]
    img_w & img_o & img_d --> reg

    subgraph cluster["Kubernetes cluster"]
        subgraph dbns["namespace: databench"]
            op["Deployment databench-operator<br/>+ CRD Benchmark, RBAC, Lease"]
            dash["Deployment databench-dashboard<br/>+ Service, Ingress"]
            runs["Jobs per Benchmark<br/>validate, prepare, workers, finalize"]
        end
        subgraph kns["namespace: kafka"]
            strimzi["Strimzi operator<br/>+ Kafka cluster"]
        end
        subgraph fns["namespace: flink / spark"]
            flinkop["Flink operator<br/>FlinkDeployments"]
            sparkop["Spark operator<br/>SparkApplications"]
        end
        subgraph lns["namespace: labukdb"]
            labuk["LabukDB Flight server"]
        end
        subgraph mns["namespace: minio"]
            minio[("MinIO<br/>bench-data, bench-results, lakehouse")]
        end
    end

    helm["helm: databench-operator, databench-dashboard"] --> op & dash
    reg -.-> op & dash & runs
    op --> runs
    runs -->|"load"| strimzi & labuk & minio
    runs -->|"start / observe"| flinkop & sparkop
    runs -->|"results"| minio
    dash --> minio
    flinkop & sparkop -->|"jobs read Kafka, write Iceberg"| minio
    labuk --> minio
```

<sub>Source: [`architecture/07-deployment.mmd`](architecture/07-deployment.mmd) · PlantUML: [`architecture/07-deployment.puml`](architecture/07-deployment.puml)</sub>

---

## Diagram sources

| View | Mermaid | PlantUML |
|---|---|---|
| System context | [01-system-context.mmd](architecture/01-system-context.mmd) | [01-system-context.puml](architecture/01-system-context.puml) |
| Modules | [02-modules.mmd](architecture/02-modules.mmd) | [02-modules.puml](architecture/02-modules.puml) |
| Run lifecycle | [03-run-lifecycle.mmd](architecture/03-run-lifecycle.mmd) | [03-run-lifecycle.puml](architecture/03-run-lifecycle.puml) |
| Inside a worker | [04-engine.mmd](architecture/04-engine.mmd) | [04-engine.puml](architecture/04-engine.puml) |
| Pipeline benchmark | [05-pipeline-benchmark.mmd](architecture/05-pipeline-benchmark.mmd) | [05-pipeline-benchmark.puml](architecture/05-pipeline-benchmark.puml) |
| Results | [06-results.mmd](architecture/06-results.mmd) | [06-results.puml](architecture/06-results.puml) |
| Deployment | [07-deployment.mmd](architecture/07-deployment.mmd) | [07-deployment.puml](architecture/07-deployment.puml) |

Render with GitHub (Mermaid), [mermaid.live](https://mermaid.live), an IDE plugin, or
`java -jar plantuml.jar -tsvg docs/architecture/*.puml` (keep `_theme.iuml` next to the `.puml` files).

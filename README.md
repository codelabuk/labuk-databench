# Labuk DataBench

**A Kubernetes-native benchmark platform for data and AI systems** — Kafka, Arrow Flight, object storage, SQL engines,
streaming pipelines, LLM inference and vector search — with reproducible workloads and results you can query.

> Status: **phase 1 in progress** (core engine + Arrow Flight adapter, one machine). Not usable yet.

- Why and what: [docs/DESIGN.md](docs/DESIGN.md) — purpose, decisions, roadmap by phase, workload format, adapters
- How it fits together: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — diagrams (Mermaid + PlantUML in
  [docs/architecture/](docs/architecture/))

## Modules

| Module | Language | What |
|---|---|---|
| `databench-spi` | Java 21 | The adapter interface (`AdapterProvider`, `Adapter`, `Operation`, `Result`, …) |
| `databench-core` | Java 21 | Engine (open / closed loop, virtual threads), recorder (HdrHistogram), results (Parquet) |
| `databench-adapter-flight` | Java 21 | Apache Arrow Flight: query (GetFlightInfo + DoGet), put (DoPut) |
| `databench-workload` | Scala 3 | Workload YAML: loading, placeholders, validation, per-worker split |
| `databench-cli` | Scala 3 | The `databench` command |

Java sits in the centre, Scala at the edges: Scala modules depend on Java modules, never the other way round.

## Build

Needs **JDK 21+** and Maven 3.9. The scripts run Maven with JDK 21 for this project only:

```bash
scripts/mvn21.sh install        # Linux / macOS / Git Bash   (DATABENCH_JAVA_HOME=<jdk-21> to choose a JDK)
scripts\mvn21.cmd install       # Windows
```

On an older JDK the build stops with a message saying so.

## License

Apache License 2.0 — see [LICENSE](LICENSE) and [NOTICE](NOTICE).

# Ordinary DAG planning benchmark

Run `gradlew.bat --offline --no-configuration-cache -I benchmarks/ordinary-dag/run.gradle ordinaryDagBenchmark` from the project root.

The same compiled three-recipe diamond requests 16 outputs. Both paths start with the same stock, rebuild their structural preparation and perform the numeric solve. Each scenario uses 100 warmup pairs and 100 measured pairs in a single JVM, alternating which path runs first. The probe compares statuses, exact withdrawals, missing amounts and pattern counts, validates the fast executable plans, and rejects a cycle and an alternate producer. Neither recipe discovery, result publication, UI latency nor server TPS is timed.

Local Windows / JDK 21 run, 2026-12-08. Times in microseconds; baseline is ECO deep planning without the ordinary-route shortcut.

| Stock | Baseline median / P95 | Shortcut median / P95 |
| --- | ---: | ---: |
| 32 raw | 397.8 / 775.4 | 140.2 / 441.9 |
| 10 raw | 363.2 / 794.7 | 72.8 / 195.8 |
| 32 raw and 8 left intermediates | 217.6 / 400.7 | 67.9 / 87.5 |

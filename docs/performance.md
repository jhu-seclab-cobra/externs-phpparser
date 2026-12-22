# externs-phpparser — performance checks

## Workload and method

Run the tagged microbenchmarks with `./gradlew performanceTest --rerun`. The default test task excludes them. Use independent JVM invocations and report their spread before attributing a difference to an implementation choice.

The tagged cases measure ZIP extraction, version regular expressions, cache key hashing, `PATH` splitting and command construction. The `PATH` cases check whether entries exist. Measure executable lookup and end-to-end parsing separately. The digest timing alone cannot establish how much of a parse invocation hashing takes.

## Resource constraints

The parser runs in an external process. End-to-end measurements include process startup and output I/O. The process timeout, cache identity and publication behavior are specified in [design](design.md); the JSON writer’s growth bounds are in [spec](spec.md#complexity).

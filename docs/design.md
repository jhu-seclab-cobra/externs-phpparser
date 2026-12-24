# externs-phpparser Design

## Design Overview

- **Classes**: `AbcBinary`, `BinPhpParser`, `BinaryResult`
- **Relationships**: `BinPhpParser` extends `AbcBinary`, `AbcBinary.execute()` returns `BinaryResult`
- **Abstract**: `AbcBinary` (implemented by `BinPhpParser`)
- **Exceptions**: `ExternalBinaryNotFoundException`, `ExternalBinaryInvalidException`, `ExternalBinaryArgumentMissException` — all extend `RuntimeException`
- **Dependency roles**: Data holders: `BinaryResult`, `BinPhpParser.DumpType`. Orchestrator: `BinPhpParser`. Helper: `AbcBinary` (process lifecycle framework, inputs by subclass override).
- **Modules and visibility** — The root build maps `:jhu-seclab-cobra-externs-phpparser` to `externs-phpparser/` and the module enables `explicitApi()`. The `binary` subpackage exports `AbcBinary` and `BinaryResult`. The root package `edu.jhu.cobra.externs.phpparser` exports `BinPhpParser`, the exceptions and public helpers. It keeps `readPhpVersion`, `publishFile` and `ByteArray.crc32ChecksumString` internal.
- **Named values** by source file
  - `AbcBinary.kt` defines the internal `EXECUTION_TIMEOUT_MILLIS` and `TERMINATION_GRACE_MILLIS`.
  - `PhpVersionValidation.kt` defines the internal `VERSION_PROBE_TIMEOUT_SECONDS`, private `VERSION_COMPONENT_COUNT` and private patterns `PHP_VERSION_OUTPUT_REGEX` for probe output and `VERSION_FORMAT_REGEX` for minimum versions.
  - `ArchiveExtraction.kt` sets the private `CRC_BUFFER_SIZE`.
  - `BinPhpParser.kt` exports `PARSER_VERSION` for graph cache consumers. Its private values include `MIN_PHP_VERSION`, `PHP_CLI_VERSION`, `OS_TOKEN_BY_NAME_FRAGMENT`, `ARCH_TOKEN_BY_NAME_FRAGMENT`, `BUNDLED_BINARY_CRC32`, `PARSER_MEMORY_LIMIT` and `DUMP_SCRIPT_RESOURCE`. The private `TARGET_ARGUMENT` supplies `"entryFile"` for the missing-target diagnostic.

`AbcBinary` defines the process execution framework: command array construction (abstract, assembled by the subclass from its own typed configuration), process spawning bounded by a fixed liveness backstop, and output caching. `BinPhpParser` extends it with PHP-specific binary resolution (bundled extraction with CRC32 or system PATH search), platform normalization, its typed per-run configuration, explicit parser CLI flag assembly and scoped execution. `BinaryResult` is a passive data holder pairing exit code with output file reference. Stateless top-level helpers are split by responsibility: `ExecutableSearch.kt` (binary lookup), `PhpVersionValidation.kt` (interpreter version probing and comparison), and `ArchiveExtraction.kt` (ZIP extraction, file publication, and CRC32 checksums).

Each concurrent run owns a distinct `BinPhpParser`: resolved binary files, working directory,
configuration and execution settings belong to that instance. A mutable parser instance is
not shared between runs. Executable lookup retains no result or mutable registry. File-level maps
describe immutable bundled resources and platforms; shared extracted resources are published by
[file publication](#archiveextractionkt). See [`AbcBinary.execute()`](#abcbinary) for output capture and cache reuse.

## Class / Type Specifications

### AbcBinary

**Responsibility**: Abstract framework for configuring, executing, and caching external binary processes. Public abstract class, `binary` subpackage. Code: `binary/AbcBinary.kt`.

**State/Fields**:
- `workTmpDir: Path` (public, mutable) — Working directory for process execution, output files, and cache files. Defaults to `{java.io.tmpdir}/cobra/binaries/{className}`.
- `executionTimeoutMillis: Long` (internal, open) — Liveness backstop before process destruction. Fixed at `EXECUTION_TIMEOUT_MILLIS` (1 minute); open only so test doubles can shorten waits. Not exposed as per-run configuration.
- `terminationGraceMillis: Long` (internal, open) — Grace period before forcible termination. Fixed at `TERMINATION_GRACE_MILLIS` (5 s); open only for test doubles.
- `doCacheOutput: Boolean` (public, mutable) — Whether to reuse cached output for identical commands. Defaults to false.

**Methods**:

`getCommandArray(): Array<String>` (abstract)
- **Behavior**: Constructs the full command-line array for the external process.
- **Input**: None (reads from internal state).
- **Output**: `Array<String>` — command and arguments.
- **Errors**: Implementation-specific.

`execute(): BinaryResult` (open)
- **Behavior** — Create the working directory if absent. Use SHA-1 over the NUL-separated command arguments as the cache key. Changing file contents at the same path leaves the key unchanged. With caching enabled, return code 0 and the existing cache file on a hit. Otherwise capture both streams in a new temporary file. If caching is enabled and the process exits with code 0, move the file to the cache path and return the cache file. In all other cases return the temporary file.
  - On timeout, request termination, wait for the grace period and force termination if necessary. Reap the process before appending the timeout note.
  - An interrupt during the initial wait starts the same cleanup. If cleanup completes, restore the interrupt flag and rethrow. An interrupt during cleanup can propagate before the process is reaped.
- **Input**: None (reads from subclass state).
- **Output**: `BinaryResult` — the process exit code on completion, -1 on backstop expiry.
- **Errors** — Directory creation, output file creation, process startup, timeout recording and cache publication can throw `IOException`. Waits can throw `InterruptedException`. Errors from `getCommandArray()` propagate.

### BinPhpParser

**Responsibility**: PHP-specific binary resolver and AST parser that configures and executes the php-parser binary. Public final class, root package. Code: `BinPhpParser.kt`.

**State/Fields**:
- `phpBinaryFile: File` (private) — Resolved PHP interpreter (caller-supplied, bundled, or system). Resolved eagerly on construction.
- `parserBinaryFile: File` (private) — Resolved php-parser PHAR. Resolved eagerly on construction.
- `dumpScriptFile: File` (private) — Published wrapper script (`php_parse.php` resource). Published eagerly on construction.
- `config: ParseConfig` (private) — Immutable data class holding the per-run settings: `target: File?` (unset until assigned), `dumpType: DumpType` (defaults to `S_EXPR`) and five Boolean flags that default to false. Each public property below reads it and a setter replaces it with a modified copy.
- `target: File` — Target PHP source file to parse. Required before `execute()`; reading it unset raises `ExternalBinaryArgumentMissException`.
- `dumpType: DumpType` — AST output format.
- `doPrettyPrint: Boolean` — CLI flag `--pretty-print`.
- `doResolveName: Boolean` — CLI flag `--resolve-names`; applies `NodeVisitor\NameResolver`.
- `doWithColInfo: Boolean` — CLI flag `--with-column-info`.
- `doWithPositions: Boolean` — CLI flag `--with-positions`.
- `doWithRecovery: Boolean` — CLI flag `--with-recovery`.
- Platform normalization and bundled checksums are file-level constants: `OS_TOKEN_BY_NAME_FRAGMENT` (`mac`→`macos`, `win`→`windows`, `nix`/`nux`/`aix`→`linux`), `ARCH_TOKEN_BY_NAME_FRAGMENT` (`aarch64`/`arm64`→`aarch64`, `x86_64`/`amd64`→`x86_64`), `BUNDLED_BINARY_CRC32` (known-good CRC32 per bundled binary).

**Inner Types**:

`DumpType` (public enum, data holder)
- `S_EXPR("--dump")`, `VAR("--var-dump")`, `JSON("--json-dump")`
- `opt: String` holds the CLI flag passed to the parser.

**Methods**:

`getCommandArray(): Array<String>` (override)
- **Behavior**: Builds the command array in one pass: PHP binary, `-d`, `memory_limit=1024M`, wrapper script, parser PHAR, each flag whose property is `true` in the order pretty-print, resolve-names, with-column-info, with-positions, with-recovery, dump type flag, target path. Every dump type runs through the wrapper script, so the command shape never depends on `dumpType`.
- **Memory limit**: `PARSER_MEMORY_LIMIT` replaces the interpreter's configured `memory_limit`, 128 MB by default, which large data files exceed. It is a cap and reserves nothing, and it keeps one file from taking the host's memory; a caller that runs n parsers at once can spend n × 1024 MB. PHP exits 255 when a file needs more, with `Allowed memory size of <bytes> bytes exhausted` in the output unless the interpreter's configuration neither displays nor logs errors. The measurements behind the value are in [performance](performance.md#resource-constraints).
- **Input**: Reads `phpBinaryFile`, `dumpScriptFile`, `parserBinaryFile` and one read of `config`.
- **Output**: `Array<String>`.
- **Errors**: `ExternalBinaryArgumentMissException` if `target` not set.

`executeWith(tmpConfig: BinPhpParser.() -> Unit): BinaryResult`
- **Responsibility**: Execute with temporary configuration, restoring the prior configuration afterward. The only scoped-execution API.
- **Behavior**: Saves the current `config` value, applies `tmpConfig` to this parser, calls `execute()`, and in a finally block assigns the saved value back. Because the saved value is the whole `config`, the target, dump type and every flag are restored; `workTmpDir` and `doCacheOutput` live in `AbcBinary`, so assignments to them in `tmpConfig` persist.
- **Input**: `tmpConfig` — configuration lambda with the parser as receiver.
- **Output**: `BinaryResult` from the temporary execution.
- **Errors**: Propagates any exception from `tmpConfig` or `execute()`, including `InterruptedException`. The configuration is restored on every path. One instance serves one run at a time (see Design Overview).

**Construction**:
- **PHP interpreter** — A supplied `phpBinary` must meet `MIN_PHP_VERSION` (7.4). When the caller omits `phpBinary`, discovery uses the bundled interpreter for the normalized platform and falls back to `PATH` for unknown platforms or missing bundles. Only the first executable match for `php` is probed. A missing or too-old match raises `ExternalBinaryNotFoundException`. A failed version probe or a supplied interpreter below the minimum raises `ExternalBinaryInvalidException`.
  - **Windows aarch64** — Static inspection of `resolveBundledPhp` shows a possible exception to the promised fallback. The checksum table lacks this platform. If the extracted file is absent, both checksums are null, so the reuse check can select the absent path before the resource or `PATH` lookup.
- **Parser PHAR** — Construction accepts a supplied `parserBinary` without validation. At execution, `Phar::loadPhar` must be able to load it and the archive must provide `vendor/autoload.php` and compatible PHP-Parser classes. Without an override, a CRC32 mismatch triggers extraction of the bundled PHAR. A missing required archive or entry raises `ExternalBinaryNotFoundException`.
- wrapper script publication: reads the `DUMP_SCRIPT_RESOURCE` classpath resource, computes its CRC32, and publishes it through [`publishFile`](#archiveextractionkt) as `workTmpDir/php_parse-<crc32>.php` unless a file of that name with that CRC32 exists. The checksum in the name makes a changed script a changed command line, so the output cache never returns output of an earlier script. Throws `ExternalBinaryNotFoundException` when the resource is absent.
- A pre-existing extraction under `workTmpDir` whose CRC32 matches `BUNDLED_BINARY_CRC32` is reused; extraction is skipped.
- An extracted interpreter that cannot be marked executable throws `ExternalBinaryInvalidException`.

### BinaryResult

**Responsibility**: Immutable data holder for an execution outcome. Public data class, `binary` subpackage. Code: `binary/BinaryResult.kt`.

**State/Fields**:
- `code: Int` holds the process exit code, 0 for cache reuse or −1 on timeout. Code 0 alone does not guarantee a dump.
- `output: File` — File containing captured stdout+stderr.

---

## Function Specifications

### ExecutableSearch.kt

**`searchBin(under: Path, vararg possibleNames: String): File?`** (public). Code: `ExecutableSearch.kt`.
- **Responsibility**: Look up an executable as a direct child of a directory.
- **Behavior**: Checks each candidate name as a direct child of `under`, returns the first that is an executable regular file.
- **Input**: `under` — directory; `possibleNames` — candidate file names.
- **Output**: First matching `File`, or null.
- **Errors**: None thrown; returns null on no match.

**`searchBin(name: String): File?`** (public)
- **Responsibility**: Search system PATH for an executable by name.
- **Behavior**: On Windows, a name without an `.exe`/`.bat` suffix is tried as `name.exe` then `name.bat`. Lazily iterates PATH entries, skips non-existent entries, delegates to `searchBin(Path, ...)`. Short-circuits on first match.
- **Input**: `name` — base executable name.
- **Output**: First matching `File`, or null.
- **Errors**: None thrown; returns null if PATH is unset or no match.

### PhpVersionValidation.kt

**`readPhpVersion(binary: File, probeTimeoutSeconds: Long): String`** (internal). Code: `PhpVersionValidation.kt`.
- **Responsibility**: Read the version reported by `php -v`.
- **Behavior**: Spawns `binary -v`, waits up to the probe backstop (`VERSION_PROBE_TIMEOUT_SECONDS`, 10 s), extracts `major.minor.patch` from the first output line via a precompiled regex. A hung probe is force-killed and reaped. Internal so tests can shorten the backstop; production callers use the default.
- **Input**: `binary` — PHP executable; `probeTimeoutSeconds` — liveness backstop, defaults to the constant.
- **Output**: Version string `major.minor.patch`.
- **Errors**: Throws `ExternalBinaryInvalidException` (with the `IOException` as cause when present) when the binary cannot run, the probe times out, or the output carries no version.

**`isPhpVersionValid(binary: File, minRequired: String, includeEqual: Boolean): Boolean`** (public)
- **Responsibility**: Check whether a PHP binary meets a minimum version requirement.
- **Behavior**: Validates `minRequired` format, reads the current version via `readPhpVersion`, compares up to `VERSION_COMPONENT_COUNT` (3) components numerically; missing components count as 0. Equal versions satisfy the check only when `includeEqual` is true.
- **Input**: `binary` — PHP executable; `minRequired` — dotted version string (1–3 numeric components); `includeEqual` — whether equality satisfies the check (default true).
- **Output**: `true` if current version meets requirement.
- **Errors**: Throws `ExternalBinaryInvalidException` if `minRequired` has invalid format or a component of either version exceeds the `Int` range, or propagated from `readPhpVersion`.

### ArchiveExtraction.kt

**`extractFileFromZip(zipInputStream: InputStream, toOutPath: Path, vararg fromZipPath: Path)`** (public). Code: `ArchiveExtraction.kt`.
- **Responsibility**: Extract a single target file from a ZIP archive.
- **Behavior**: Iterates ZIP entries with path normalization (backslash to forward slash) and publishes the first matching entry through `publishFile`. The input stream is closed on every exit path.
- **Input**: `zipInputStream` — ZIP stream; `toOutPath` — extraction destination; `fromZipPath` — candidate entry paths within ZIP.
- **Output**: None (Unit); the destination file exists on return.
- **Errors**: Throws `ExternalBinaryNotFoundException` when no entry matches. Propagates I/O exceptions from stream operations.

**`publishFile(inputStream: InputStream, toOutPath: Path)`** (internal)
- **Responsibility**: Publish a stream at the destination path.
- **Behavior**: Creates parent directories and copies the stream to a unique temporary file beside the destination. A successful `ATOMIC_MOVE` makes the complete file visible in one step. If the filesystem rejects atomic moves with `AtomicMoveNotSupportedException`, `REPLACE_EXISTING` replaces any existing destination on success. During this fallback, concurrent readers have no guarantee that the destination is present or complete. Cleanup attempts to delete the temporary file on every exit.
- **Input**: `inputStream` — content; `toOutPath` — destination.
- **Output**: None (Unit); the destination file exists on return.
- **Errors**: Propagates I/O exceptions.

**`ByteArray.crc32ChecksumString: String`** (internal extension property)
- **Responsibility**: CRC32 checksum of in-memory content, in the same 8-character lowercase hex form as the file checksum.

**`Path.crc32ChecksumString: String?`** (public extension property)
- **Responsibility**: Compute CRC32 checksum of a file for integrity verification.
- **Behavior**: Validates file existence, reads in `CRC_BUFFER_SIZE` (16 KB) chunks, returns 8-character lowercase hex string.
- **Input**: Receiver `Path`.
- **Output**: Hex checksum string, or null if the path does not exist or is not a regular file.
- **Errors**: Propagates I/O exceptions from file reading.

**`File.crc32ChecksumString: String?`** (public extension property)
- **Responsibility**: Convenience delegate to `Path.crc32ChecksumString`.

## Exception / Error Types

Code: `Exceptions.kt`

| Exception | Superclass | Raised When |
|-----------|-----------|-------------|
| `ExternalBinaryNotFoundException(name, under)` | `RuntimeException` | Binary resolution fails — not found in bundled resources or system PATH — during `BinPhpParser` construction; or `extractFileFromZip` finds no matching entry. |
| `ExternalBinaryInvalidException(name, reason, cause)` | `RuntimeException` | A binary exists but fails validation — caller-supplied interpreter below the minimum version, invalid version format, version component beyond `Int` range, unrunnable or hung version probe, unparsable version output, or an extracted interpreter that cannot be marked executable. |
| `ExternalBinaryArgumentMissException(argName)` | `RuntimeException` | The required `target` is read before being set, including by `getCommandArray()`. |

## Caller Examples

```kotlin
import edu.jhu.cobra.externs.phpparser.BinPhpParser
import java.io.File

val parser = BinPhpParser().apply {
    target = File("example.php").absoluteFile
    dumpType = BinPhpParser.DumpType.JSON
}
val result = parser.execute()
println(result.code)
println(result.output.readText())
```

A recovery parse can exit with code 0 after producing diagnostics but no AST. A caller expecting JSON checks for a payload after the diagnostic prefix before decoding; code 0 alone does not establish its presence. Failed parses and recovered diagnostics are part of the captured stdout/stderr contract.

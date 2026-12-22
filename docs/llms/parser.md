# Parser API

> Configure a PHP interpreter and parse a source file with [PHP-Parser](../impl.md#libraries).

## Quick Start

```kotlin
import edu.jhu.cobra.externs.phpparser.BinPhpParser
import java.io.File
val parser = BinPhpParser().apply {
    dumpType = BinPhpParser.DumpType.JSON
    doResolveName = true
}
parser.target = File("example.php").absoluteFile
val result = parser.execute()
println(result.code)
```

## API

The top-level constant **`PARSER_VERSION: String`** identifies the bundled PHP-Parser release.

### BinPhpParser

- **`BinPhpParser(phpBinary: File? = null, parserBinary: File? = null)`** — Supply an executable PHP CLI with Phar support and a readable, compatible parser PHAR or use [discovery](../design.md#binphpparser). Both explicit and `PATH` interpreters require PHP 7.4 or later. A failed version probe raises `ExternalBinaryInvalidException`. Missing required resources raise `ExternalBinaryNotFoundException`.
- **`target: File`** — PHP source file to parse. Required. Raises `ExternalBinaryArgumentMissException` if unset at `execute()`.
- **`dumpType: DumpType`** — Output format. Values: `S_EXPR` (default), `VAR`, `JSON`. `DumpType.opt` holds the CLI flag.
- **`doPrettyPrint: Boolean`** — Enable `--pretty-print`. Default `false`.
- **`doResolveName: Boolean`** — Enable `--resolve-names`. Default `false`.
- **`doWithColInfo: Boolean`** — Enable `--with-column-info`. Default `false`.
- **`doWithPositions: Boolean`** — Enable `--with-positions`. Default `false`.
- **`doWithRecovery: Boolean`** — Enable `--with-recovery`. Default `false`.
- **`executeWith(tmpConfig: BinPhpParser.() -> Unit): BinaryResult`** — Execute with temporary config. Restores `target`, `dumpType` and the five flags afterward; `workTmpDir` and `doCacheOutput` assigned inside persist.

### AbcBinary (superclass)

- **`getCommandArray(): Array<String>`** — Build the command. For `BinPhpParser`, an unset `target` raises `ExternalBinaryArgumentMissException`.
- **`execute(): BinaryResult`** — Reuse cached output or run the command. The fixed one-minute timeout returns `-1` after cleanup. I/O failures and interruptions propagate.
- **`doCacheOutput: Boolean`** — Cache output by command content hash. Default `false`.
- **`workTmpDir: Path`** — Working directory for output and cache files. Default `{java.io.tmpdir}/cobra/binaries/BinPhpParser`.

### BinaryResult

- **`BinaryResult(code: Int, output: File)`** — Execution outcome.
  - `code` is the exit code, `0` on cache reuse or `-1` on timeout. Check for the requested payload.
  - `output`: `File` containing stdout+stderr.

### Top-Level Functions

- **`searchBin(name: String): File?`** — Search system PATH for executable. Returns first match or `null`.
- **`searchBin(under: Path, vararg possibleNames: String): File?`** — Look up an executable as a direct child of a directory.
- **`isPhpVersionValid(binary: File, minRequired: String, includeEqual: Boolean = true): Boolean`** — Check PHP version. Raises `ExternalBinaryInvalidException` on invalid format or unrunnable binary.
- **`extractFileFromZip(zipInputStream: InputStream, toOutPath: Path, vararg fromZipPath: Path): Unit`** — Extract one ZIP entry to `toOutPath` with the documented [file publication guarantees](../design.md#archiveextractionkt). Raises `ExternalBinaryNotFoundException` when no entry matches.
- **`Path.crc32ChecksumString: String?`** — Return the CRC32 of a regular file as eight lowercase hexadecimal digits, or `null` for a missing or nonregular file.
- **`File.crc32ChecksumString: String?`** — Return the same checksum as `Path.crc32ChecksumString` for the corresponding path.

### Exceptions

- **`ExternalBinaryNotFoundException(name: String, under: String? = null)`** — Binary not found. Raised during construction.
- **`ExternalBinaryInvalidException(name: String, reason: String? = null, cause: Throwable? = null)`** — Binary exists but fails validation.
- **`ExternalBinaryArgumentMissException(argName: String)`** — Required argument (`target`) not set.

## Configuration

| Option | Property | CLI Flag | Effect |
|--------|----------|----------|--------|
| Dump S-expr | `DumpType.S_EXPR` | `--dump` | Human-readable indented dump (default) |
| JSON dump | `DumpType.JSON` | `--json-dump` | Compact JSON array of Stmt nodes with `nodeType` + `attributes` + subnodes, no nesting depth limit; each byte `XX` outside UTF-8 uses `\udcxx`, offsets index the unchanged file |
| Dump var | `DumpType.VAR` | `--var-dump` | PHP `var_dump()` output for exact structure inspection |
| Pretty print | `doPrettyPrint` | `--pretty-print` | Regenerate PHP source from AST (round-trip test) |
| Name resolution | `doResolveName` | `--resolve-names` | Resolve references using namespace and import declarations. See [remaining names](php-parser-guide.md#gotchas). |
| Column info | `doWithColInfo` | `--with-column-info` | Add column numbers to error messages |
| Positions | `doWithPositions` | `--with-positions` | Show available line and column ranges in `S_EXPR`. JSON byte positions are independent of this flag. |
| Recovery | `doWithRecovery` | `--with-recovery` | Request a partial AST. See [recovery outcomes](../impl.md#binphpparser). |

- Construction extracts resources under the initial `workTmpDir`; assigning the property afterward changes output and cache placement, not resolved binary paths.
- System property `java.io.tmpdir` sets the default `workTmpDir` root.
- Discovery falls back to the first executable `php` on `PATH` when no bundled build is available. It must be PHP 7.4 or later. On Windows aarch64, [static inspection of the checksum comparison](../design.md#binphpparser) shows that a missing file can bypass this fallback. Supply `phpBinary` explicitly on that platform.

## Gotchas

- Construction resolves binaries eagerly. Fails fast if no PHP available.
- Output caching keys on the command, not file content. Changing file content without changing its path does not invalidate the cache.
- Only code `0` results are cached; recovery can exit `0` with diagnostics and no AST, so validate the expected payload before decoding.
- Bundled PHP: macOS x86_64/aarch64, Linux x86_64/aarch64, Windows x86_64.
- See [names requiring caller lookup](php-parser-guide.md#gotchas).

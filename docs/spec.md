# externs-phpparser: JSON dump writer

The algorithm the wrapper script runs for `--json-dump` ([JSON dump](glossary/glossary-dump.md#json-dump)). It writes the same JSON text as `json_encode($stmts, JSON_THROW_ON_ERROR)` would with no depth limit for values it can encode. The wrapper also writes infinite floats and strings that contain bytes outside UTF-8. It walks the AST with an explicit stack, so the writer imposes no fixed nesting-depth limit; available PHP memory and the wrapper’s one-minute execution timeout still bound the invocation.

## Problem

- **Input:** the array of top-level statements returned by the parser, after the requested operations ran.
- **Output:** one compact JSON text (no whitespace between tokens) on success; on failure, no JSON, a message on stderr, and exit code 1.

## Value Kinds

Every value met during the walk is resolved to one of three kinds before it is written:

1. **Object implementing `JsonSerializable`** (every php-parser node and comment): replaced by the value its `jsonSerialize()` returns, and resolved again. `jsonSerialize()` returns one level only; the children stay unexpanded objects.
2. **Container:** a PHP array. It is a JSON array when its keys are exactly `0, 1, …, n-1` in order, the empty array included; otherwise a JSON object whose member names are the keys as strings. This is `json_encode`'s rule.
3. **Leaf:** `null`, a boolean, an integer, a float, or a string. It uses `json_encode`'s spelling. In a string containing bytes outside UTF-8, each valid run uses that same spelling and each other byte `XX` is written as `\udcxx`. Interpret those unpaired units as bytes when reading the dump. An infinite float is the exception: it is written as the JSON number `1e999`, or `-1e999` when negative, which a JSON reader decoding numbers as IEEE 754 doubles (PHP `json_decode` among them) reads back as the same infinity. A NaN float has no JSON number and is passed to `json_encode`, which rejects it.

Any other object fails the dump: php-parser emits none.

## Steps

1. Resolve the input; it is a container. Write its opening bracket and push a frame holding its keys, its values, whether it is a JSON array, and a cursor at 0.
2. While the stack is not empty, take the top frame.
   1. If its cursor is past its last value, write its closing bracket, pop it, and continue.
   2. If its cursor is not 0, write `,`. If it is a JSON object, write the key with the same string encoding as a leaf, followed by `:`.
   3. Resolve the value at the cursor and advance the cursor.
   4. A container: write its opening bracket and push its frame. A leaf: write it.
3. Print the complete text only after encoding succeeds. On an encoding error, report the diagnostic and exit with code 1 without printing a partial dump.

## Invariants

- Each open frame records the not-yet-written suffix of its container.
- Output before the current cursor is complete and is never rewritten.
- A value is serialized only after resolving its `JsonSerializable` representation.

## Termination

For finite, acyclic input, assume each node or comment conversion terminates and produces a finite, acyclic representation. Each iteration consumes one member or pops one frame. Each occurrence of a container pushes one frame, even when several members refer to the same container. Once all members have been consumed, the remaining frames close and the stack empties.

## Edge Cases

- For a concatenation of 5,001 integer literals, the writer emits 5,001 `Scalar_Int` nodes. See [recursive encoder limits](impl.md#apis).
- `[]` from a node with no statements: written as `[]`, as `json_encode` does.
- `<?php $x = 1e999;` yields a `Scalar_Float` with `"value":1e999`. The assignment prints nothing. A leading minus produces `Expr_UnaryMinus` around the positive literal.
- Raw FE and FF use distinct escapes `\udcfe` and `\udcff`. Genuine U+FFFD keeps its escape `\ufffd`.
- NaN: no PHP literal parses to a NaN `Scalar_Float`, so a source file never reaches the encoding failure through a float.

## Complexity

For N visited values and B output bytes, time is O(N + B) and additional storage, including encoded output and container frames, is O(N + B). N includes resolved node properties and array elements; B includes encoded member names and strings.

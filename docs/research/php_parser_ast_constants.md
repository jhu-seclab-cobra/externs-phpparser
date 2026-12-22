# PHP-Parser AST Constants

Integer constants that appear in `flags` and `type` subnodes of [nikic/php-parser](https://github.com/nikic/PHP-Parser) (v5.x) nodes. Node tables: [php_parser_ast_statements.md](php_parser_ast_statements.md), [php_parser_ast_expressions.md](php_parser_ast_expressions.md).

---

## Modifier Flags

| Constant | Value | Used by |
|----------|-------|---------|
| `MODIFIER_PUBLIC` | 1 | `Stmt_ClassMethod`, `Stmt_Property`, `Stmt_ClassConst`, promoted `Param` |
| `MODIFIER_PROTECTED` | 2 | `Stmt_ClassMethod`, `Stmt_Property`, `Stmt_ClassConst`, promoted `Param` |
| `MODIFIER_PRIVATE` | 4 | `Stmt_ClassMethod`, `Stmt_Property`, `Stmt_ClassConst`, promoted `Param` |
| `MODIFIER_STATIC` | 8 | `Stmt_ClassMethod`, `Stmt_Property` |
| `MODIFIER_ABSTRACT` | 16 | `Stmt_Class`, `Stmt_ClassMethod`, `Stmt_Property` |
| `MODIFIER_FINAL` | 32 | `Stmt_Class`, `Stmt_ClassMethod`, `Stmt_Property`, `Stmt_ClassConst`, promoted `Param`, `PropertyHook` |
| `MODIFIER_READONLY` | 64 | `Stmt_Class` (8.2+), `Stmt_Property` (8.1+), promoted `Param` |
| `Modifiers::PUBLIC_SET` | 128 | `Stmt_Property`, promoted `Param` |
| `Modifiers::PROTECTED_SET` | 256 | `Stmt_Property`, promoted `Param` |
| `Modifiers::PRIVATE_SET` | 512 | `Stmt_Property`, promoted `Param` |

See [Closures](php_parser_ast_expressions.md#closures) for the Boolean `static` subnode of `Expr_Closure` and `Expr_ArrowFunction`.

## Include Types

| Constant | Value | Statement |
|----------|-------|-----------|
| `TYPE_INCLUDE` | 1 | `include` |
| `TYPE_INCLUDE_ONCE` | 2 | `include_once` |
| `TYPE_REQUIRE` | 3 | `require` |
| `TYPE_REQUIRE_ONCE` | 4 | `require_once` |

## Use Types

| Constant | Value | Statement |
|----------|-------|-----------|
| `TYPE_UNKNOWN` | 0 | The import type comes from the enclosing statement or the individual item. Mixed group imports specify it per item. |
| `TYPE_NORMAL` | 1 | `use Foo\Bar` |
| `TYPE_FUNCTION` | 2 | `use function foo` |
| `TYPE_CONSTANT` | 3 | `use const FOO` |

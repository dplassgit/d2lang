# d2lang Source Code Style Guide

This style guide is derived from analyzing `.d` files across this repository.
Categories follow established conventions from [**PEP 8**][pep8] (Python), the
[**Google Java Style Guide**][java], and the [**Linux Kernel C Coding
Style**][cstyle].

[pep8]: https://peps.python.org/pep-0008/
[java]: https://google.github.io/styleguide/javaguide.html
[cstyle]: https://www.kernel.org/doc/html/latest/process/coding-style.html

## 1. Source File Basics

- **File Extension**: Use `.d` for all d2lang source files.
- **File Naming**: Use `lowercase` (`primes.d`, `lexer.d`) or `kebab-case`
  (`all-ops-locals.d`, `short-circuits.d`) for standalone programs, and
  `lowercase` for compiler/library modules. Never use spaces in filenames.
- **Maximum Line Length**: Lines **must not exceed 100 characters**.

## 2. Indentation & Whitespace

- **Spaces Only**: Use **spaces**, never tabs.
- **Indent Width**: Use **2 spaces** per indentation level.
- **Continuation Lines**: Indent continuation lines by **4 spaces** (a
  hanging indent).
- **Trailing Whitespace**: No trailing spaces at the end of lines.
- **Blank Lines**:
  - Separate top-level `proc` and `record` definitions with **1 blank
    line**.
  - Use single blank lines sparingly inside procedures to separate logical
    groups of statements.

## 3. Braces & Block Formatting

- **K&R ("One True Brace") Style**: Always place the opening `{` at the
  end of the header line, preceded by a single space:

  ```d
  if x > 0 {
    println x
  }
  ```

- **Closing Braces & `else`/`elif`**: Place `else` and `elif` on the same
  line as the preceding `}`:

  ```d
  if x < 0 {
    return -1
  } elif x == 0 {
    return 0
  } else {
    return 1
  }
  ```

- **Empty Blocks**: Use `{}` on the same line as the header:

  ```d
  while head.next != null do head = head.next {}
  ```

- **Braces on Single-Line `if`/`while`**: Short one-line blocks may be
  written inline when concise, e.g. `if x < y { return x }`.


## 4. Statements & Control Flow

- **One Statement Per Line**: Write one statement per line.
- **No Outer Parentheses on Conditions**: Omit outer parentheses around
  `if`, `elif`, and `while` conditions:

  ```d
  // Preferred
  if parser.token.type != expectedTokenType {
    ...
  }
  while it != null do it = it.next {
    ...
  }
  ```

- **`while ... do` Loops**: Keep the `do <step>` clause on the same line
  as `while <cond>` before `{`.


## 5. Operator & Punctuation Spacing

- **Binary Operators**: Surround binary operators with a space on each side.
- **Unary Operators**: Attach unary `-`, `!`, `++`, `--` directly to
  their operand (`-1`, `!flag`, `i++`).
- **Assignment (`=`)**:
  - **Inside procedures**: Always surround `=` with spaces (`x = y + 1`).
  - **Top-level scalar constants/flags**: Compact `=` without spaces
    (`TOKEN_EOF=0`, `debug=false`, `VERSION='v5'`) is the prevailing
    convention in `src/bootstrap/`, while complex initializers (records,
    arrays, proc calls) use spaces (`parser = initParser()`,
    `ROM_LOCS_100 = [...]`).
- **Colons (`:`)**: No space before `:`, **one space after `:`** in
  declarations, parameters, record fields, and return types:
  - `name: proc(a: int, b: string): bool {`
  - `value: int`
  - `ship_type: int[6]`
- **Commas (`,`)**: No space before `,`, **one space after `,`**
  (`append(list, 1)`).
- **Parentheses & Brackets**:
  - No inner padding inside `(...)` or `[...]` (`foo(a, b)`, `arr[i]`).
  - No space between `proc` and `(` (`proc(x: int)`).
  - Omit `()` when defining a procedure with no parameters (e.g.,
    `f: proc {}`, not `f: proc(): void {}`).
  - No space between a procedure/array name and `(` or `[`.


## 6. String Literals (Quotes)

- Use **double quotes (`"..."`)** for general and multi-character strings.
- **Single quotes (`'...'`)** are commonly used for single-character
  literals (`'0'`, `'\n'`, `' '`) and short internal tokens.


## 7. Comments

- **Comment Syntax**: Use `//` for comments.
- **Comment Spacing**: Put **one space** after `//` (`// comment`). For
  inline comments, separate `//` from code by at least one space (often
  two).


## 8. Naming Conventions

| Construct | Convention | Examples |
| :--- | :--- | :--- |
| **Constants** | `UPPER_SNAKE_CASE` | `TOKEN_EOF`, `STACK_START` |
| **Records** | `PascalCase` | `Parser`, `Register`, `Outpost` |
| **Procedures** | `camelCase` | `advanceParser`, `isPrime` |
| **Variables & Parameters** | `camelCase` | `lastToken`, `n`, `head` |
| **Record Fields** | `camelCase` | `labelId`, `value` |
| **Files** | `lowercase` or `kebab-case` | `lexer.d`, `binary-sort.d` |

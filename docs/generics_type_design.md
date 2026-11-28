# D2 Generics: Type Variable Design & Representation

## 1. Executive Summary

During the investigation and resolution of test failures in `StaticCheckerTest`
(`procDecl_bound_generic` and `procDecl_generic`), the representation of
generic type parameters and record references was examined.

Key findings and architectural decisions:
* Generic code in D2 uses a **boxed universal representation** (all generic
  values/slots occupy 8-byte pointer-sized words).
* Procedure type parameters like `U` in `proc<U>(rec: r<U>): U` are
  conceptually **unbound type variables** prior to call-time invocation, making
  the current split between `UnboundType` (records) and `BoundType`
  (procedures) an artificial distinction.
* Phase 1 fixes have restored passing tests across the parser and type checker
  by correctly propagating `formalTypeMaker` and enforcing value-based equality
  in `SimpleType.compatibleWith`.
* This document details the **current working state** as well as the **target
  architecture** to streamline the type system.

## 2. Current State (Phase 1 Implemented)

The following changes are implemented and verified in the active working tree:

### 2.1 Parser Propagation of Type Variable Factories (`Parser.java`)
* **Problem:** In `f: proc<U>(rec: r<U>): U`, `parseVarType` applied
  `MAKE_BOUND_TYPE` to simple return types (`: U`), but called
  `parseRecordReference("r", ...)` without passing the factory.
  `commaSeparatedTypes` hardcoded `new UnboundType(...)`.
* **Consequence:** `r<U>` stored `U` in `formalTypes` rather than
  `actualTypes`. When `StaticChecker.validatePossibleRecordType` checked
  `recordReferenceType.actualTypes()`, it saw 0 arguments instead of 1,
  emitting:

  ```text
  Wrong number of formal types in NEW RECORD r; saw 0, expected 1
  ```

  This left `r<U>` unregistered and broke field access `rec.s` with `Unknown
  RECORD type 'r<U>'`.

* **Fix Implemented:**
  * Added `MAKE_UNBOUND_TYPE` (`name -> new UnboundType(name)`).
  * Parameterized `parseRecordReference` and `commaSeparatedTypes` with
    `Function<String, VarType> formalTypeMaker`.
  * Record declarations pass `MAKE_UNBOUND_TYPE`; procedure declarations pass
    `MAKE_BOUND_TYPE`.
  * `rec: r<U>` now correctly sets `actualTypes = [BoundType("U")]` and
    `formalTypes = []`.
  * In `ParserTest.java`, updated `genericProcWithGenericRecord` to assert
    `paramType.actualTypes().hasSize(1)` with `BoundType`, resolving the
    longstanding `// BROKEN` comment.

### 2.2 Value-Based Compatibility (`SimpleType.java`)
* **Problem:** `VarType.compatibleWith(VarType that)` defaults to reference
  identity (`that == this`). For singletons (`INT`, `STRING`), reference
  equality holds, but dynamically created types (`BoundType`, `UnboundType`)
  have distinct instances at different AST locations. For example, `: U`
  (instance A) and `rec.s` (instance B) were rejected by `compatibleWith`
  despite having the same name.
* **Fix Implemented:**
  * Overrode `compatibleWith(VarType that)` in `SimpleType` to return
    `equals(that)`.
  * Both `BoundType` and `UnboundType` inherit this, ensuring strict equality
    (`BoundType("U")` is compatible only with `BoundType("U")`, and never with
    `UnboundType` or other types).

### 2.3 Static Checker Generic Record Validation (`StaticChecker.java`)
* `validatePossibleRecordType` correctly validates `r<U>` since `actualTypes`
  contains `BoundType("U")` (1 argument expected, 1 found).
* `bindings` maps `T -> BoundType("U")` and registers `r<U>` in the symbol
  table with a fallback for `getOwner(symbol) == null`.
* Corrected `procDecl_bound_generic` test assertion to expect `"rec: RECORD
  r<INT>"`.

### 2.4 Test Verification Status
All 66 test suites across the repository now pass:
* `//test/...`: **100% PASSED (66 of 66 targets)**
* Includes `ParserTest`, all 4 `type` test targets, and `RuntimeChecksGeneratorTest`.

## 3. Decided Architectural Direction (Target State)

### 3.1 Codegen Strategy: Boxed Universal Representation (8 Bytes)
* **Decision:** Generic procedures and records use **boxed universal
  representation** (8-byte pointer-sized values).
* **Implications:**
  1. **No Monomorphization:** Generic procedures are compiled once into machine
  code; no code duplication for `f<int>` vs `f<string>`.
  2. **Uniform Record Layout:** In `record<T> { s: T }`, field `s` always takes
  8 bytes regardless of the type argument.
  3. **Bound Record Symbols for Field Resolution:** When generic records are
  referenced (e.g., `r<int>` or `r<U>`), `RecordSymbol.bind(...)` generates a
  bound `RecordSymbol` stored in the symbol table. This allows field access
  (`rec.s`), field mutation, and codegen to look up field types and offsets
  directly via `symbolTable.getRecursive(fqName)`.

### 3.2 Unifying Type Variables (`UnboundType` vs `BoundType`)
* Conceptually, inside `proc<U>`, `U` is an **unbound** type parameter just
  like `T` in `record<T>`.
* The distinction between `UnboundType` (record) and `BoundType` (proc) was an
  artificial split.
* **Target:** Unify them into a single type variable concept (`TypeVariable` or
  `UnboundType`), representing any generic parameter of size 8.

### 3.3 Collapsing `RecordReferenceType` Lists
* `RecordReferenceType` currently maintains two lists:
  ```java
  private final ImmutableList<UnboundType> formalTypes; // for list<T>
  private final ImmutableList<VarType> actualTypes;     // for list<int>
  ```

* Both `list<T>` and `list<U>` are simply record references parameterized by a
  type variable.
* **Target:** Replace both lists with a single `ImmutableList<VarType>
  typeArguments`:
  * `list<T>` &rarr; `typeArguments = [TypeVariable("T")]`
  * `list<U>` &rarr; `typeArguments = [TypeVariable("U")]`
  * `list<int>` &rarr; `typeArguments = [VarType.INT]`
  * `isGeneric()`: `typeArguments.stream().anyMatch(VarType::isTypeVariable)`

### 3.4 Generic Procedure Invocations & Type Inference
* Generic procedures (`f: proc<T>(x: T): T`) can be declared, but call-time
  invocation requires binding formal type variables to actual types.
* Invocations can provide explicit type arguments (`f<int>(3)`) or omit them
  (`f(3)`), requiring type inference from call arguments.
* In `StaticChecker.visit(CallNode)`:
  1. Determine type arguments (explicit from `CallNode.actualTypes()` or
     inferred from argument expressions).
  2. Map `proc.formalTypeVariables()` to the actual types.
  3. Validate argument types against the bound formal parameter types.
  4. Substitute type variables in `proc.returnType()` so `CallNode` has a
     concrete return type.

## 4. Target Architecture

```mermaid
classDiagram
    VarType <|.. SimpleType
    SimpleType <|-- PointerType
    PointerType <|-- RecordReferenceType
    SimpleType <|-- TypeVariable

    class VarType {
        <<interface>>
        +name() String
        +size() int
        +compatibleWith(VarType) boolean
        +isTypeVariable() boolean
    }
    class SimpleType {
        +equals(Object) boolean
        +compatibleWith(VarType) boolean
    }
    class TypeVariable {
        +name() String
        +size() 8
    }
    class RecordReferenceType {
        +baseName() String
        +fqName() String
        +typeArguments() ImmutableList~VarType~
        +isGeneric() boolean
    }
```

## 5. Implementation Roadmap

- [x] **Phase 1: Working Fixes (Completed)**
  - [x] Propagate `formalTypeMaker` in `Parser.java` (`MAKE_UNBOUND_TYPE` for records, `MAKE_BOUND_TYPE` for procs).
  - [x] Add value-based `compatibleWith(VarType)` in `SimpleType.java`.
  - [x] Fix `ParserTest` and `StaticCheckerTest` assertions; all tests passing.
- [x] **Phase 2: `RecordReferenceType` Argument List Consolidation (Completed)**
  - [x] Replace `formalTypes` and `actualTypes` with a single `typeArguments` list.
  - [x] Simplify `fqName` generation and remove dual-list branching.
- [x] **Phase 3: Type Variable Unification (Completed)**
  - [x] Consolidate `BoundType` and `UnboundType` into a single `TypeVariable` (size 8).
  - [x] Remove `formalTypeMaker` branching in `Parser.java` in favor of a single `TypeVariable` factory.
  - [x] Add comprehensive static checker test coverage for type variable scoping and assignments.
- [x] **Phase 4: Refine `StaticChecker` Record Symbol Binding & Error Handling (Completed)**
  - [x] Clean up `validatePossibleRecordType` error messaging (resolving `// DBP THIS IS WRONG`).
  - [x] Add tests for declaration arity mismatches and field mutations on generic records.
- [x] **Phase 5: Generic Procedure Invocations & Type Checking (Completed)**
  - [x] **5.1 Explicit Type Arguments (Completed):**
    - Support explicit type arguments in calls (e.g. `f<int>(x)`).
    - Validate type argument count against formal type variables.
    - Substitute parameter types for compatibility checking.
    - Substitute return type so `CallNode` has a concrete type.
  - [x] **5.2 Type Inference (Completed):**
    - Infer type arguments when omitted (e.g. `f(3)` inferring `T = INT`).
    - Support inference across direct type variables, generic records, and arrays (`T[]`).
    - Report errors on inconsistent or uninferrable type parameters.
  - [x] Comprehensive test coverage for calling generic procedures and using their return values.
- [x] **Phase 6: Codegen for Boxed Universal Generics (Completed)**
  - [x] Leverage uniform 8-byte representation in `ILCodeGenerator` and `RecordCodeGenerator` without requiring monomorphized record symbols.
  - [x] Codegen for generic procedure definitions and call sites (including `DOUBLE` `XMM`/`GP64` boxing, sub-32-bit `movzx` boxing, and `RAX` return handling in `CallCodeGenerator`).

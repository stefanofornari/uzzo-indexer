# Coding Standard

## Purpose

This standard applies to all production and test code in Uzzo Indexer.

## General Principles

- Prefer clear, readable, and maintainable code.
- Keep components small and focused.
- Favour composition over duplication.
- Write code that is easy to test.
- Never fabricate data: an unknown value is represented explicitly (empty, absent, or a failure), never invented.
- Keep the indexer logic independent from the LangChain4j tool wrappers so it can be tested without an agent.

## Java Conventions

- Follow standard Java naming conventions for packages, classes, methods, fields, and constants.
- Use `final` for classes that are not designed for extension and for fields that are not reassigned.
- Use records for small immutable value types (for example `SymbolUnit`, `SpecSection`, `Snippet`, `SearchHit`).
- Use modern accessor naming (`field()`) for record components.
- Keep methods short and single-purpose.
- Declare parameters and fields with explicit types when it improves readability.
- Use `Closeable`/`AutoCloseable` and try-with-resources for index writers, searchers, and watchers.
- Write class and public-method Javadoc explaining behavior and non-obvious decisions.
- Avoid static mutable state.

## Testing Conventions

- Use JUnit 5 (JUnit Jupiter).
- Test method names use camelCase and describe behavior, e.g. `aFileChangeTriggersAReindexOfItsRoot`.
- Prefer real Lucene indexes over mocks; use `ByteBuffersDirectory` for in-memory test indexes and `@TempDir` for on-disk tests.
- Test seams are small interfaces (`SummaryGenerator`, `SummaryCache`, `SymbolSource`, `SpecSource`, `Reindexable`); substitute counting or recording fakes where a test needs to prove that work did or did not happen.
- Every acceptance criterion in a story must map to a test.

## Documentation Conventions

- Knowledge base articles live under `uzz/` and follow the Uzzo KB structure.
- Keep `uzz/project/` and `uzz/stories/` aligned with implementation decisions.
- Document public component behavior and configuration expectations.

### Keywords
- coding-standard
- conventions
- style
- quality
- testing
- java

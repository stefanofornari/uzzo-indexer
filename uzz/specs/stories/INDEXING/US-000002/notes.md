# Notes — INDEXING/US-000002

- Verified against JavaParser 3.16.3 (the only version available in the sandbox); the pom targets 3.26.4, which was **not** tested. Note 3.16.3 predates Java 16+ syntax, so 3.26.4 is the right choice for a Java 21 codebase. Only long-stable API is used (`StaticJavaParser.parse`, `getJavadoc`, `getRange`, `getDeclarationAsString`), but re-run the tests on your build.
- `extract(root, file)` takes the repo root so IDs use a root-relative path (`sym:<relPath>#<fqn>(<paramTypes>)`), avoiding collisions between same-named files in different directories. `SpecSectionSplitter` (US-000003) now uses the same root-relative scheme (`spec:<relPath>#<slug/path>`), so both ID families are consistent.
- Only trivial *getters* are skipped (no javadoc, no params, single `return field;` / `return this.field;`), matching the story. Trivial setters are still indexed; add if they prove to be noise.
- Fields, enum constants and initializers are not indexed — only types, methods and constructors. Nested types are handled recursively but have no dedicated test.
- The source body is intentionally not carried in `SymbolUnit`; consumers slice the file by `startLine`/`endLine`. The line range starts at the declaration (annotations/modifiers), not at its javadoc.

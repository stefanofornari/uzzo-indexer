# Project Name: Uzzo Indexer
**Version:** 0.0.0-SNAPSHOT

## Overall Description

Uzzo Indexer is a Lucene-backed index over a codebase and its specifications: a
library that lets a consumer search, read, trace calls in and summarize a
repository without reading every file.

The LangChain4j tools that expose these capabilities to an LLM are not part of
this project: they belong to [Uzzo LLM](https://github.com/stefanofornari/uzzo-llm)
(`uzz/stories/indexer/scope.md`).

Functional domains:
- **indexing**: classify repository files, extract symbol and spec units, analyze and rank them, record and embed summaries, and keep stable IDs. Domain scope: `indexing/scope.md`.
- **query**: search, snippets, outlines, call neighbors and the repository map. Domain scope: `query/scope.md`.
- **runtime**: on-disk persistence, file watching and single-file indexing. Domain scope: `runtime/scope.md`.

**Embedding applications: index folder and activity reporting (decisions).** The library does not choose where the index lives: the application passes any path to `IndexDirectories.open(path)`, and `.uzzo-index` inside the repository is only the example of the README. Two needs come from applications that keep the index inside the repository they index (first the UzzoMCP server, `uzzo-mcp/uzz/stories/indexer/scope.md`):
- *Excluded paths.* The application tells the library which paths to leave alone, normally the index folder: `RepositoryIndexer` neither walks, classifies nor indexes them, `indexFile` reports `IGNORED` for a file under them (and removes it if it was indexed), and `RepositoryWatcher` neither watches them nor reacts to events in them. Without it, every commit of the index fires watcher events that trigger a new `reindex`, in a loop. The exclusion is explicit and optional: existing constructors keep their behaviour (nothing excluded beyond today's `.git`, `target`, `build`, `node_modules`, `.idea` for the watcher and `.gitignore` for the indexer), a new way to give a set of paths is added to both classes, paths may be absolute or relative to the root, links that resolve into an excluded path do not escape it, and a path that does not exist is not an error. No name, `.uzzo-index` included, is hardcoded.
- *Activity listener.* Errors are already reported through `onFileError` (indexer) and `errorHandler` (watcher); what is missing is the normal activity. The library gets an optional `IndexingListener` (no logging dependency: the application decides what to log and at which level) told about: the start and the end of a `reindex` pass with the counts of files indexed, unchanged, removed, ignored and failed and the elapsed time; each file indexed, removed or failed (path and, for failures, the reason); each pass the watcher triggers. `reindex` keeps returning `void`. The listener is optional, never required; a listener that throws never aborts a pass or stops the watcher (the exception is reported to the error callbacks). Calls come from the thread running the pass, so a listener must be quick and thread-safe. Nothing passed to the listener contains file contents.

## In-Scope Capabilities

* **indexing** (details in `indexing/scope.md`):
  - [x] Incremental indexing of code and specs, with stable IDs, summaries and embeddings
* **query** (details in `query/scope.md`):
  - [x] Hybrid search, source snippets, file outlines, call neighbors, repository map
* **runtime** (details in `runtime/scope.md`):
  - [x] Persistent index, file watcher, single-file indexing
  - [x] Exclusion of chosen paths from indexing and watching, optional activity listener

## Out-of-Scope / Future Enhancements

* LangChain4j tools (Uzzo LLM).
* Repo-wide call resolution: call edges are currently resolved within the same file only.
* Spec-to-code cross-referencing (`trace()` style): needs a concept-dictionary/ID-matching mechanism that does not exist yet.
* A bootstrap/`Main` class that assembles the indexer; wiring is left to the consumer application.
* Automatic summarization during `reindex()`; summaries are written on demand through `DocumentSummaryWriter`.
* Logging by the library itself (`System.Logger` or any logging framework): the listener leaves it to the application.
* Exclusion patterns (globs, regular expressions) and reading exclusions from a file; only explicit paths.
* Metrics or progress percentages in the listener.
* Move detection for files relocated within the repository; moves are handled as delete plus add.

## Technical Context & Infrastructure

* **Development Toolchain**: Java 21, Maven, JUnit 5 (JUnit Jupiter 6.1.3), TDD workflow.
* **Frameworks / Libraries**: Apache Lucene 10.5.1 (core, analysis-common, queryparser), JavaParser 3.28.2, LangChain4j 1.20.2-beta30 (including the in-process all-MiniLM-L6-v2 ONNX embedding model).
* **Target Systems/Platforms**: JVM library embedded by a consumer application; no network or API key required for embeddings.
* **Project Reference Docs**:
  - Project Overview: `uzz/project/overview.md`
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
- scope
- requirements
- boundaries
- in-scope
- out-of-scope
- uzzo-indexer
- lucene
- langchain4j

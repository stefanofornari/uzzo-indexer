# Project Name: Uzzo Indexer
**Version:** 0.0.0-SNAPSHOT

## Overall Description

Uzzo Indexer is a Lucene-backed index over a codebase and its specifications,
plus a set of LangChain4j tools that let an LLM agent navigate and understand a
repository — search, read, trace calls, summarize — without reading every file
into context.

Functional domains:
- **Indexing**: classify repository files, extract symbol and spec units, analyze and rank them, embed summaries, and keep the index incrementally up to date with stable IDs.
- **Tools**: the LangChain4j `@Tool` surface exposed to the agent (`Search`, `FetchSnippet`, `Outline`, `Neighbors`, `AddSummary`, `RepoMap`, `IndexFile`).
- **Runtime**: on-disk persistence of the index and automatic synchronization through a file watcher.

## In-Scope Capabilities

* **Indexing**:
  - [x] Classify files as code, spec, documentation, or ignore, respecting `.gitignore`.
  - [x] Extract class-, interface-, method-, and constructor-level symbol units with signatures, javadoc, and line ranges.
  - [x] Split specification documents into heading-scoped sections carrying their full heading path.
  - [x] Apply code-aware and prose-aware analyzers per field.
  - [x] Generate and cache file summaries keyed by content hash and prompt version.
  - [x] Store normalized summary embeddings on file, spec, and class-level documents.
  - [x] Tune BM25 scoring separately for code and prose fields.
  - [x] Re-index incrementally: skip unchanged files, replace changed ones, purge deleted ones.
  - [x] Record outbound call edges on method-level symbol units.
  - [x] Assign stable, deterministic IDs to every indexed document.

* **Tools**:
  - [x] `Search` returns ranked hits without full document bodies using hybrid BM25 + vector retrieval.
  - [x] `FetchSnippet` returns capped, exact source text for an id.
  - [x] `Outline` returns a file's signatures and first javadoc line without method bodies.
  - [x] `Neighbors` traces call edges in both directions.
  - [x] `AddSummary` records an LLM-written summary and triggers its embedding.
  - [x] `RepoMap` shows the repository tree and is honest about missing summaries.
  - [x] `IndexFile` makes a single added, edited, or deleted file searchable immediately.

* **Runtime**:
  - [x] The index persists on disk across process restarts.
  - [x] A file watcher keeps the index up to date automatically.

## Out-of-Scope / Future Enhancements

* Repo-wide call resolution: call edges are currently resolved within the same file only.
* Spec-to-code cross-referencing (`trace()` style): needs a concept-dictionary/ID-matching mechanism that does not exist yet.
* A bootstrap/`Main` class that assembles the tools and hands them to LangChain4j; wiring is left to the embedding application.
* Automatic summarization during `reindex()`; summaries are written on demand through `AddSummary`.
* Move detection for files relocated within the repository; moves are handled as delete plus add.

## Technical Context & Infrastructure

* **Development Toolchain**: Java 21, Maven, JUnit 5 (JUnit Jupiter 6.1.3), TDD workflow.
* **Frameworks / Libraries**: Apache Lucene 10.5.1 (core, analysis-common, queryparser), JavaParser 3.28.2, LangChain4j 1.20.2-beta30 (including the in-process all-MiniLM-L6-v2 ONNX embedding model).
* **Target Systems/Platforms**: JVM library embedded in an LLM agent application; no network or API key required for embeddings.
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

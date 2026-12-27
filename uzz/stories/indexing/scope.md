# Project Name: Uzzo Indexer — domain "indexing"
**Version:** 0.0.0-SNAPSHOT

## Overall Description
The indexing domain turns a repository into searchable documents: files are classified, code is split into symbols and knowledge base (md) documents into sections, each document gets a stable id, and only what changed is re-indexed. Summaries written by the consumer are recorded on documents and embedded.

## In-Scope Capabilities
* **Indexing**:
  - [x] Classify files as code, knowledge base (md), documentation, or ignore, respecting `.gitignore`
  - [x] Extract class-, interface-, method-, and constructor-level symbol units with signatures, javadoc, and line ranges
  - [x] Split knowledge base (md) documents into heading-scoped sections carrying their full heading path
  - [x] Apply code-aware and prose-aware analyzers per field
  - [x] Generate and cache file summaries keyed by content hash and prompt version
  - [x] Store normalized summary embeddings on file, kb section, and class-level documents
  - [x] Tune BM25 scoring separately for code and prose fields
  - [x] Re-index incrementally: skip unchanged files, replace changed ones, purge deleted ones
  - [x] Record outbound call edges on method-level symbol units
  - [x] Assign stable, deterministic IDs to every indexed document
  - [x] Record a summary written by the consumer on a document and embed it (`DocumentSummaryWriter`)

## Out-of-Scope / Future Enhancements
* Automatic summarization during `reindex()`
* Repo-wide call resolution: call edges are resolved within the same file only
* Move detection; moves are handled as delete plus add

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21, Maven, JUnit 5
* **Target Systems/Platforms**: JVM library embedded by a consumer application
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* indexing
* classification
* symbols
* specs
* embeddings
* summaries

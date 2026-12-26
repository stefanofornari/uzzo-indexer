# Project Overview

## Identity

- **Name**: Uzzo Indexer
- **Version**: 0.0.0-SNAPSHOT (`pom.xml`; groupId `ste.ai`, artifactId `uzzo-indexer`)
- **Summary**: A Lucene-backed index over a codebase and its specifications, plus a set of LangChain4j tools that let an LLM agent search, read, trace calls, and summarize a repository without loading every file into context. The index is built incrementally and persists on disk.

## Team & Roles

| Person | Role | Responsibilities |
|--------|------|------------------|
| Stefano Fornari | Author/Maintainer | Project maintenance and evolution |

## Timeline

- **Start**: Not specified in the repository.
- **Milestones**:
  - Initial submission — indexing, tools, and runtime stories delivered.

## Repositories

- [uzzo-indexer](https://stefanofornari.github.io/uzzo-indexer) — Source repository for the indexer and its tools.

## Architecture

- **`ste.uzzo.kb.indexer`** — classification (`RepositoryClassifier`, `FileClassifier`, `GitIgnoreMatcher`) and the incremental pipeline (`RepositoryIndexer`, `RepositoryWatcher`, `IndexFileService`, `IndexDirectories`), the optional `ExcludedPaths` (paths skipped by both indexer and watcher) and `IndexingListener` (logging-free hook reporting rescans, files and watcher passes).
- **`ste.uzzo.kb.indexer.symbol` / `.spec`** — extraction of class/method units (`SymbolUnit`) and heading-scoped spec sections (`SpecSection`).
- **`ste.uzzo.kb.indexer.analysis` / `.similarity`** — per-field analyzers (`IndexAnalyzers`) and BM25 similarity tuning (`IndexSimilarities`).
- **`ste.uzzo.kb.indexer.search`** — hybrid BM25 + KNN retrieval merged by reciprocal rank fusion (`HybridSearcher`).
- **`ste.uzzo.kb.indexer.snippet` / `.outline` / `.neighbors` / `.repomap` / `.summary`** — the backing logic for the agent tools.
- **`ste.uzzo.kb.tools`** — thin `@Tool`-annotated LangChain4j wrappers around the indexer classes above.
- **Data flow**: repository files are classified, parsed into documents with stable IDs, and written through `IndexWriter.updateDocument`. Reads go through the indexer-owned `SearcherManager`. Summaries and embeddings are added on demand by the `AddSummary` tool.
- **Design principle**: search never returns document bodies; the result type (`SearchHit`) has no field that could hold one. Fetching source text is a separate, explicit step (`FetchSnippet`).

### Keywords
- project
- overview
- team
- repositories
- architecture
- lucene
- langchain4j

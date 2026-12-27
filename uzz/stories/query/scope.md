# Project Name: Uzzo Indexer — domain "query"
**Version:** 0.0.0-SNAPSHOT

## Overall Description
The query domain reads the index: hybrid search, source snippets, file outlines, call neighbors and a repository map. It never returns more than asked for and never invents what is not in the index. The LangChain4j tools exposing these to an LLM are provided by [Uzzo LLM](https://github.com/stefanofornari/uzzo-llm).

## In-Scope Capabilities
* **Query**:
  - [x] Ranked hits without document bodies, by hybrid BM25 + vector retrieval (`HybridSearcher`)
  - [x] Exact source text for an id, capped in size and marked when truncated (`SnippetFetcher`)
  - [x] A file's signatures and first javadoc line, without method bodies (`FileOutliner`)
  - [x] The whole file and the heading sections of a markdown file, with ids and line ranges (`FileOutliner`)
  - [x] Call edges in both directions (`NeighborFinder`)
  - [x] Repository tree with summary lines, honest about missing summaries (`RepoMapBuilder`)

## Out-of-Scope / Future Enhancements
* LangChain4j tools (Uzzo LLM)
* Spec-to-code cross-referencing (`trace()` style): needs a concept-dictionary/ID-matching mechanism that does not exist yet

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21, Maven, JUnit 5
* **Target Systems/Platforms**: JVM library embedded by a consumer application
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* query
* search
* snippet
* outline
* neighbors
* repomap

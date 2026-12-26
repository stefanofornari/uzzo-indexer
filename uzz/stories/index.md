# User Stories Index

## indexing
| ID | Title | Status |
|----|-------|--------|
| indexing/US-000001 | Classify repository files before indexing | DONE |
| indexing/US-000002 | Extract class- and method-level symbol units from source code | DONE |
| indexing/US-000003 | Split specification documents into heading-scoped sections | DONE |
| indexing/US-000004 | Apply different analyzers to identifier fields and prose fields | DONE |
| indexing/US-000005 | Generate and cache a summary for each file, keyed by content hash | DONE |
| indexing/US-000006 | Store summary embeddings on file, spec, and class-level documents | DONE |
| indexing/US-000007 | Tune BM25 scoring separately for code and prose fields | DONE |
| indexing/US-000008 | Incrementally re-index only changed or deleted files | DONE |
| indexing/US-000009 | Record outbound call edges on method-level symbol units | DONE |
| indexing/US-000010 | Assign stable, deterministic IDs to every indexed document | DONE |

## tools
| ID | Title | Status |
|----|-------|--------|
| tools/US-000011 | `Search` returns ranked hits without full document bodies | DONE |
| tools/US-000012 | `FetchSnippet` returns capped, exact source text | DONE |
| tools/US-000013 | `Outline` returns a file's shape without method bodies | DONE |
| tools/US-000014 | `Neighbors` traces call edges in both directions | DONE |
| tools/US-000015 | `AddSummary` records a summary and triggers its embedding | DONE |
| tools/US-000016 | `RepoMap` shows the repository tree, honest about missing summaries | DONE |
| tools/US-000019 | `IndexFile` makes one file searchable right now | DONE |

## runtime
| ID | Title | Status |
|----|-------|--------|
| runtime/US-000017 | The index persists on disk across process restarts | DONE |
| runtime/US-000018 | A file watcher keeps the index up to date automatically | DONE |
| runtime/US-000020 | Exclude chosen paths, such as the index folder, from indexing and watching | DONE |
| runtime/US-000021 | An optional listener reports indexing and watcher activity | DONE |

---

**Total Stories:** 21

### Keywords
- stories
- index
- backlog
- indexing
- tools
- runtime

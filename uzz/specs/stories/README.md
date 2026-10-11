# User Story Backlog

## Indexing

| id | title | status |
|---|---|---|
| US-000001 | Classify repository files before indexing | DONE |
| US-000002 | Extract class- and method-level symbol units from source code | DONE |
| US-000003 | Split specification documents into heading-scoped sections | DONE |
| US-000004 | Apply different analyzers to identifier fields and prose fields | DONE |
| US-000005 | Generate and cache a summary for each file, keyed by content hash | DONE |
| US-000006 | Store summary embeddings on file, spec, and class-level documents | DONE |
| US-000007 | Tune BM25 scoring separately for code and prose fields | DONE |
| US-000008 | Incrementally re-index only changed or deleted files | DONE |
| US-000009 | Record outbound call edges on method-level symbol units | DONE |
| US-000010 | Assign stable, deterministic IDs to every indexed document | DONE |

## Tools

| id | title | status |
|---|---|---|
| US-000011 | `Search` returns ranked hits without full document bodies | DONE |
| US-000012 | `FetchSnippet` returns capped, exact source text | DONE |
| US-000013 | `Outline` returns a file's shape without method bodies | DONE |
| US-000014 | `Neighbors` traces call edges in both directions | DONE |
| US-000015 | `AddSummary` records a summary and triggers its embedding | DONE |
| US-000016 | `RepoMap` shows the repository tree, honest about missing summaries | DONE |
| US-000019 | `IndexFile` makes one file searchable right now | DONE |

## Runtime

| id | title | status |
|---|---|---|
| US-000017 | The index persists on disk across process restarts | DONE |
| US-000018 | A file watcher keeps the index up to date automatically | DONE |

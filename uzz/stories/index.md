# Stories Index

> One `##` section per domain. Inside each section, a table with
> `id | title | status`, where status is one of `TODO`, `WIP`, `DONE`, `CLOSED`.
> New stories default to `TODO`; preserve existing statuses.

## indexing
Domain scope: `indexing/scope.md`

| id | title | status |
|----|-------|--------|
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
| US-000015 | A summary written by the consumer is recorded and embedded | DONE |
| US-000022 | Parse current Java syntax when extracting symbols | DONE |

## query
Domain scope: `query/scope.md`

| id | title | status |
|----|-------|--------|
| US-000011 | Search returns ranked hits without full document bodies | DONE |
| US-000012 | Snippets return capped, exact source text | DONE |
| US-000013 | An outline returns a file's shape without method bodies | DONE |
| US-000014 | Neighbors trace call edges in both directions | DONE |
| US-000016 | The repository map shows the tree, honest about missing summaries | DONE |
| US-000023 | An outline lists the sections of knowledge base files | DONE |

## runtime
Domain scope: `runtime/scope.md`

| id | title | status |
|----|-------|--------|
| US-000017 | The index persists on disk across process restarts | DONE |
| US-000018 | A file watcher keeps the index up to date automatically | DONE |
| US-000019 | One file can be made searchable right now | DONE |
| US-000020 | Exclude chosen paths, such as the index folder, from indexing and watching | DONE |
| US-000021 | An optional listener reports indexing and watcher activity | DONE |


### Keywords
- stories
- index
- backlog

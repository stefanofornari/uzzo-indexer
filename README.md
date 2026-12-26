# uzz-kb-indexer

A Lucene-backed index over a codebase and its specs, the base for letting an LLM
agent navigate and understand a repository — search, read, trace calls,
summarize — **without reading every file into context**.

The LangChain4j tools built on this library are part of
[Uzzo LLM](https://github.com/stefanofornari/uzzo-llm) (`IndexerTools`). Their last
implementation here is commit `507e317`.

## Goal & context

LLM agents working in a codebase default to one of two bad options: read
everything (burns tokens fast, doesn't scale past a small repo) or read
nothing and guess. This project exists to give an agent a third option: a
searchable, incrementally-maintained index of the repository's code and
specs, so the agent reads only what it actually decided it needed.

The design rests on three principles, each enforced structurally, not just
by convention:

- **Never return full document bodies from search.** A hit (`SearchHit`) carries
  id, path, names and score, and has no field that could hold a body. Getting
  the source is a deliberate, separate step (`SnippetFetcher`).
- **Hybrid retrieval, not keyword-only.** A query is matched both by BM25
  (exact vocabulary) and by vector similarity over summary embeddings
  (concept match), merged by reciprocal rank fusion — so a query like
  "where do we handle timeouts" can still find a method named
  `expireSession`.
- **Never fabricate.** A file with no summary yet is shown as explicitly
  unsummarized (`RepoMapBuilder`), not skipped and not guessed at. A method with
  no javadoc gets an empty description (`FileOutliner`), never an invented one. An
  unresolved call is simply omitted (`NeighborFinder`), not silently assumed.

The index is built incrementally (unchanged files are never re-parsed;
changed files are replaced; deleted files are purged) and persists on disk,
so a running agent session — or a fresh one — never pays the cost of
rebuilding understanding it already had.

Full requirements and acceptance criteria for every piece of this live in
[`uzz/stories/`](uzz/stories/index.md), organized by domain
(`indexing`, `query`, `runtime`). This README is the orientation layer; that
backlog is the source of truth for exact behavior.

## Query classes

All logic lives in `ste.uzzo.kb.indexer.*`, testable without any agent framework.

| Class | What it does |
|---|---|
| `search.HybridSearcher` | Hybrid (BM25 + vector) query, ranked hits with no body content |
| `snippet.SnippetFetcher` | Exact, capped source text for an id, clearly marked if truncated |
| `outline.FileOutliner` | A file's signatures and first javadoc line, in source order, no bodies |
| `neighbors.NeighborFinder` | Call-graph edges in either direction for a method id |
| `summary.DocumentSummaryWriter` | Attaches a summary (+ keywords, responsibilities) to a document, then embeds it |
| `repomap.RepoMapBuilder` | Nested file-tree view, each file showing its summary line if it has one |
| `pipeline.IndexFileService` | Makes one added/edited/deleted file searchable immediately |

The query classes and `DocumentSummaryWriter` work on the `IndexSearcher` they are
constructed with: acquire a fresh one to see later changes.

## Indexer service: how to use it

### Building and updating the index

```java
import ste.uzzo.kb.indexer.pipeline.*;
import ste.uzzo.kb.indexer.analysis.IndexAnalyzers;
import ste.uzzo.kb.indexer.similarity.IndexSimilarities;
import ste.uzzo.kb.indexer.symbol.SymbolExtractor;
import ste.uzzo.kb.indexer.spec.SpecSectionSplitter;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.store.Directory;
import java.nio.file.Path;

Path repoRoot = Path.of("/path/to/your/repo");
Path indexPath = Path.of("/path/to/your/repo/.uzz-index"); // pick any location

Directory dir = IndexDirectories.open(indexPath); // persistent, on-disk

IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
config.setSimilarity(IndexSimilarities.perField());

try (IndexWriter writer = new IndexWriter(dir, config);
     RepositoryIndexer indexer = new RepositoryIndexer(writer, new SymbolExtractor(), new SpecSectionSplitter())) {

    indexer.reindex(repoRoot); // first run: indexes everything
    // ... later, any time: ...
    indexer.reindex(repoRoot); // only changed/new/deleted files are touched
}
```

`reindex()` is safe to call repeatedly and often: it hashes each file's
content, skips anything unchanged (no re-parsing, no rewrite), replaces
documents for anything changed, and purges documents for anything deleted
from disk — all without a full rebuild. See
[`indexing/US-000008`](uzz/stories/indexing/US-000008/US-000008.md) for the
exact behavior this guarantees.

### Keeping the index current while files change

`reindex()` is always available (call it when the IDE starts, or on demand).
On top of that, `RepositoryWatcher` watches a list of root directories you
provide and triggers a reindex of the affected root when something changes:

```java
try (RepositoryWatcher watcher = new RepositoryWatcher(
        indexer,                         // any Reindexable; RepositoryIndexer is one
        List.of(repoRoot, otherRoot),    // the roots to watch, recursively
        Duration.ofMillis(500),          // quiet period before a root is reindexed
        error -> log.warn("reindex failed", error))) { // optional
    indexer.reindex(repoRoot);           // startup refresh
    indexer.reindex(otherRoot);
    watcher.start();                     // from here on, changes are picked up automatically
    // ... run the agent ...
}
```

Behaviour worth knowing: a burst of changes (a build, a `git checkout`) costs one
pass per root, not one per file; a new subdirectory is watched as soon as it
appears; passes are serialized, so a manual `reindex()` and a watcher-triggered one
never overlap; a file that cannot be indexed (half-typed Java, non-UTF-8 bytes) is
reported to the `RepositoryIndexer` error handler (4-argument constructor), skipped,
and retried on the next pass; `close()` lets a running pass finish before stopping.

### Indexing one file on demand

`IndexFileService` brings the index in line with a
single file and returns only once a search can see the change. It works with or
without a running watcher, and for any file under one of the roots you give it:

```java
IndexFileService service = new IndexFileService(indexer, List.of(repoRoot, otherRoot));
IndexFileResult result = service.indexFile("src/main/java/Foo.java");
```

The path may be absolute or relative to a root; `../` cannot be used to leave a root.
A deleted file is purged, an ignored file is reported as `IGNORED` (and purged if it was
indexed before), and a file that cannot be indexed comes back as `FAILED: reason` with its
previous documents left in place. It shares the lock with `reindex()`, so it simply waits
if a pass is running. It does not write a summary; that is `DocumentSummaryWriter`.

### Reading the index

Queries need an `IndexSearcher`. `RepositoryIndexer` owns a `SearcherManager`
internally, so reads should go through it rather than opening a second,
unmanaged reader:

```java
IndexSearcher searcher = indexer.acquireSearcher();
try {
    var hybrid = new ste.uzzo.kb.indexer.search.HybridSearcher(
        searcher, IndexAnalyzers.perField(), embeddingGenerator);
    var hits = hybrid.search("where do we handle timeouts", 10);
} finally {
    indexer.releaseSearcher(searcher);
}
```

### What actually gets indexed

A file is classified as `CODE`, `SPEC`, `DOC`, or `IGNORE` before anything
else happens (`.gitignore`-aware). `CODE` files are parsed into one document
per class/method/constructor (`SymbolUnit`); `SPEC` files (Markdown/AsciiDoc)
are split into heading-scoped sections, each carrying its full heading path.
Every document — file, symbol, or spec section — gets a stable,
deterministic id (`file:`, `sym:`, `spec:` prefixes), so re-indexing updates
a document in place rather than duplicating it.

Summaries and embeddings are **not** generated automatically during
`reindex()`. They're written on demand, by `DocumentSummaryWriter`, when an agent has
actually read and understood something — this is a deliberate choice over a
batch/local-LLM summarization pass (see
[`indexing/US-000015`](uzz/stories/indexing/US-000015/notes.md) for the
reasoning). A freshly indexed repository is fully searchable by keyword
immediately; concept search and repository map summary lines fill in gradually
as summaries are added.

## Building and running

```bash
mvn test
```

Requires **Java 21**. Dependencies: Lucene `10.5.1`, JavaParser `3.28.2`,
LangChain4j `1.20.2-beta30` (`langchain4j-embeddings-all-minilm-l6-v2-q`, an
in-process ONNX embedding model — no network call, no API key), JUnit Jupiter
`6.1.3` for tests.

## Known limitations

- **Call resolution is same-file only.** `NeighborFinder`/`SymbolUnit.calls()`
  only resolves calls to methods declared in the same file being parsed —
  a call to a method in another file is never captured, even if that method
  is indexed elsewhere. See
  [`indexing/US-000009`](uzz/stories/indexing/US-000009/US-000009.md).
- **No spec ↔ code cross-referencing.** A `trace()`-style query (which
  requirement does this class implement?) was deliberately scoped out when
  the query capabilities were defined — it needs a concept-dictionary/ID-matching
  mechanism that doesn't exist yet.
- **The watcher is only as good as the OS notifications.** `RepositoryWatcher`
  ([`runtime/US-000018`](uzz/stories/runtime/US-000018/US-000018.md)) coalesces
  bursts and treats an `OVERFLOW` as "anything
  may have changed", but a watched root on a network share may deliver no events
  at all. That is why `reindex()` stays independently callable: call it at startup
  and whenever you want certainty.
- **Some directories are never watched:** `.git`, `target`, `build`,
  `node_modules`, `.idea`. (The indexer's own classifier decides what is
  *indexed*; this list only keeps the noise out of the watcher.)
- **`CachingSummaryService`/`SummaryGenerator`/`FileSummary`** (package
  `indexer.summary`) implement a batch, LLM-call-based summarization path
  that predates the `DocumentSummaryWriter` design and is **not** currently wired into
  `RepositoryIndexer` or used elsewhere. They remain in the codebase as a
  working, tested alternative, not dead code, but `DocumentSummaryWriter` is the
  active path.

For the full, authoritative status of every piece of this (what's done,
what's still open, and the reasoning behind every non-obvious decision),
see [`uzz/stories/index.md`](uzz/stories/index.md) and each
story's own `notes.md`.

## License

Apache License 2.0, see [LICENSE](LICENSE).

# Notes: runtime/US-000021

- `IndexingListener` has empty default methods: `rescanStarted`, `fileProcessed(root, relativePath, IndexFileResult)`, `rescanEnded(root, RescanSummary)`, `watcherPassTriggered`. `RescanSummary.failure` is `null` when the pass completed.
- Counts: files classified `IGNORE` (including `.gitignore` itself) count as ignored; files known to the index but no longer on disk (or now excluded) count as removed.
- Fault isolation: a throwing listener is caught per call; in the indexer the exception goes to `onFileError(root, e)`, in the watcher to `errorHandler`. A throwing pass reports `rescanEnded` from a `finally`, then rethrows.
- Lock: passes stay serialized by the indexer monitor, so listener calls during a pass run under it (another `reindex` waits for the pass anyway). `close()` is not synchronized, and the watcher calls its listener outside any lock, so neither blocks `close()`.
- `indexFile` reports one `fileProcessed` and no rescan events.
- Combined constructors take `(…, ExcludedPaths, IndexingListener)`; the older constructors delegate with `ExcludedPaths.none()` and a no-op listener.

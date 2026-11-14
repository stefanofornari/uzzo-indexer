# Notes: runtime/US-000018

- Earlier I called OS file watching unreliable and proposed a scanner. That claim was wrong as a reason to rule it out; the design follows the request: `WatchService` over caller-provided roots, `reindex()` kept as a separate entry point.
- Because every pass is hash-incremental and idempotent, the watcher stays simple: any event only marks a root dirty.
- Hardening found while testing against a real indexer: a reindex racing with `close()` threw `AlreadyClosedException` from the watcher thread. Fixes: `close()` stops the loop and joins the thread (never interrupts a running pass) before closing the `WatchService`; a throwing reindex goes to the error handler instead of killing the thread.
- `RepositoryIndexer.reindex` is now `synchronized`, extracts before it writes (so a failure leaves old documents and the old hash in place and the file is retried next pass), tolerates unparsable and non-UTF-8 files, and reports them via an optional `BiConsumer<Path, Exception>`.
- `.git`, `target`, `build`, `node_modules`, `.idea` are not registered with the watcher.
- Known limits: network filesystems may emit no events; every pass still reads every file to hash it, which is fine for repo-sized trees but is the cost to watch if roots get very large.
- Verified in the sandbox on Lucene 9.10 with stubbed LangChain4j classes: 87 pass; the 3 `IndexDirectoriesTest` failures are the known sandbox-only jar packaging issue (see US-000017 notes).

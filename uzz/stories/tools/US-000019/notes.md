# Notes: tools/US-000019

- The watcher already covers new files under watched roots; `IndexFile` adds a guarantee (searchable when the call returns), works with no watcher running, and lets the LLM refresh a file by name.
- One code path: the per-file body of `reindex` became `indexClassified`, shared with the new `RepositoryIndexer.indexFile`. Both run under the same lock.
- Layers: `RepositoryIndexer.indexFile(root, file)` (per-file logic, returns `IndexFileResult`), `IndexFileService` (resolves and vets the path against the configured roots), `IndexFileTool` (thin `@Tool` wrapper returning `STATUS` or `FAILED: reason`).
- Path rules: relative paths resolve against the first root where the file exists, otherwise the first root it would lie under (so a just-deleted file can still be purged). Paths are normalized, so `../` cannot escape a root. Symlinks are not resolved, so a symlink inside a root pointing outside it is accepted.
- An ignored file is purged if it had been indexed, matching what `reindex` does. A deleted file that was never indexed reports `FAILED: file not found`.
- Pre-existing bug found and fixed (with its own test): a bare `.gitignore` pattern such as `Secret.java` did not match files at the repository root, because Java's `**/name` glob needs at least one directory. `GitIgnoreMatcher` now adds the bare form as well. This also affected `reindex`.
- Verified in the sandbox on a Lucene 10 jar with stub `@Tool`/`@P` annotations: 110 tests pass (including the 3 `IndexDirectoriesTest` that failed here before).
- Not done: the tool is not registered anywhere, because there is no bootstrap class yet; the caller adds `new IndexFileTool(service)` to the agent.

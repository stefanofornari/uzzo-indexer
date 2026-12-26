# Notes: runtime/US-000020

- New `ExcludedPaths` (pipeline package) is the single value passed to both `RepositoryIndexer` and `RepositoryWatcher`; `ExcludedPaths.none()` is what the old constructors use.
- Comparison resolves links as far as a path exists and only normalizes the missing tail, so an excluded path that does not exist yet (watcher scenario) still matches once created.
- `RepositoryClassifier` now walks with `walkFileTree` and takes an optional predicate, so an excluded directory is skipped with `SKIP_SUBTREE`. Directory links are not followed (as before with `Files.walk`); file links are checked by their real path.
- Purging an already-indexed file that became excluded needs no extra code: it is simply never seen, so the existing "known but not seen" step deletes it.
- Watcher: an excluded directory is not registered (also checked when created later); events for excluded paths return before marking the root dirty; `OVERFLOW` has no path and still marks it. The existing quirk that a newly created `target`/`build` directory is registered (only the walk's children are skipped) is untouched.

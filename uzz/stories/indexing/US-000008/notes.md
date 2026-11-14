# Notes — indexing/US-000008

- Implemented together with US-000010 (see its notes.md for the ID scheme) since delete-by-path + re-add *is* the mechanism the stable-ID scheme exists to make safe.
- `SymbolExtractor` and `SpecSectionSplitter` now implement small `SymbolSource`/`SpecSource` seam interfaces (same pattern as `SummaryGenerator` in US-000005) purely so tests can inject counting fakes and prove "not re-extracted" directly, rather than inferring it indirectly.
- Verified with mutation testing, not just a green run: removing the skip-if-unchanged check broke 3 of the 6 new tests; removing the purge-on-delete loop broke 2 of them. No test passed vacuously.
- `RepositoryClassifier`/`FileClassifier` are re-instantiated per `reindex(root)` call (to rebuild `.gitignore` matching against that root) rather than cached on the indexer — fine at current scale; revisit if `reindex` is ever called at high frequency.
- DOC-classified files (US-000001's fourth category) are currently indexed only as a `file:` document (for hash tracking) — no dedicated unit type exists for plain documentation, unlike CODE (symbols) and SPEC (sections). Not tested, since no story has asked for one yet.

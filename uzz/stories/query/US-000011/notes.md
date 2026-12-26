# Notes — query/US-000011

- RRF constant `k = 60` is the conventional default from the original architecture design; not independently tuned or justified beyond "this is the standard starting point."
- Keyword fields searched: `fqnText`, `signature`, `headingPath`, `text`, `summary` — covers every free-text field any document type currently writes, including `summary`, which only starts existing once `DocumentSummaryWriter` (US-000015) is used on a document.
- A genuinely uncertain case that turned out fine: I wasn't sure whether `KnnFloatVectorQuery` against an `embedding` field that literally no document has would throw. It doesn't — Lucene returns zero hits gracefully — confirmed by `searchWorksBeforeAnyDocumentHasAnEmbedding`, which is the realistic cold-start state before any summary has been added on anything.
- Invalid Lucene query syntax (unbalanced quotes, stray special characters) is caught and treated as "no keyword matches" rather than propagated — the concept half of the search can still return something. No escaping of special characters is attempted; not tested, since no acceptance scenario exercises it.
- `toHit()` does a second, separate term lookup per fused id to fetch stored fields, rather than carrying doc IDs through from the ranking pass. Simpler, and correct since ids are unique (US-000010) and both ranking passes share one `IndexSearcher`/reader — a few extra cheap exact-term lookups, not worth avoiding pre-emptively.
- `trace()`-style spec↔code cross-referencing is still explicitly out of scope, as decided when this domain was scoped.

# Notes — indexing/US-000005

- No new dependency needed: content hashing uses `java.security.MessageDigest` (built into the JDK), so this story sidesteps the Maven Central question entirely.
- `SummaryGenerator` is deliberately just an interface — no LLM client is implemented here. Wiring it to a real LLM call is a separate decision (which SDK, sync vs. batch, retry/error handling) that shouldn't be made implicitly as a side effect of this story. Tests substitute a counting fake; a real implementation plugs into `CachingSummaryService` unchanged.
- `SummaryCache` is also an interface, with only an in-memory (`ConcurrentHashMap`) implementation for now. The design doc mentioned a durable, index-backed cache — deferred until there's an actual index to back it with (relevant once US-000004/US-000008 land).
- Cache key is `(contentHash, promptVersion)` exactly as specified; a version bump invalidates every entry implicitly (no cache-clearing step needed) since old keys simply stop matching.

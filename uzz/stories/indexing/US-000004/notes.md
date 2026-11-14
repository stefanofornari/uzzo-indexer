# Notes — indexing/US-000004

- Verified against Lucene 9.10 (sandbox); the pom is pinned to the same 9.10.0. Note the sandbox's Debian Lucene jar ships no `META-INF/services`, so codecs had to be registered manually on the test classpath — a sandbox artifact, not needed with the Maven Central jars.
- `ProseAnalyzer` uses the default English stopword list **minus "no" and "not"**: with the stock list, "SHALL NOT" loses its negation and becomes indistinguishable from "SHALL". This is the one non-obvious behaviour worth keeping; covered by its own test.
- The "session expiry" scenario passes through OR semantics: KStem does not conflate "expiry" with "expire", so the document matches on "session" alone. Fine for the acceptance criteria, but don't expect stem-level equivalence between those words.
- Deviation from the original design: `FlattenGraphFilter` is applied in `CodeAnalyzer` for both indexing and query parsing (a single analyzer instance), rather than index-time only. Simpler, and exact-identifier queries still work (tested); revisit only if query-side graph handling causes odd phrase matching.
- `IndexAnalyzers.perField()` routes `name`, `fqnText`, `signature`, `body`, `pathText` to the code analyzer and everything else to prose. Those field names are the design's schema; no indexing code writes them yet (arrives with US-000008/US-000010).

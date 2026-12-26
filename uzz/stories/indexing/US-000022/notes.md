# Notes — indexing/US-000022

- `SymbolExtractor.extract` now creates a local `JavaParser` with a `ParserConfiguration` set to `LanguageLevel.BLEEDING_EDGE` (Java 26 in JavaParser 3.28.2). `StaticJavaParser` is left untouched because its configuration is shared by the whole JVM, including the server that embeds the indexer.
- `JavaParser.parse` returns a `ParseResult`; when it is not successful we throw `ParseProblemException(result.getProblems())`, preserving the failure path and the `(line N,col M)` position in the exception message that `uzzo-mcp` (`IndexerLog`) relies on to log parse failures at DEBUG.
- A non-UTF-8 file fails with a lexical `ParseProblemException` (the bad byte becomes U+FFFD) both before and after this change, so the test records that existing failure rather than expecting an `IOException`.
- Trade-off: the newest language level rejects some very old code, such as `_` used as a variable name.
- JavaParser 3.29.0 is tagged on GitHub but its Maven Central availability was not checked; upgrading is not needed for this fix.

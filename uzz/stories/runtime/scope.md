# Project Name: Uzzo Indexer — domain "runtime"
**Version:** 0.0.0-SNAPSHOT

## Overall Description
The runtime domain keeps the index alive: it persists on disk, follows file changes through a watcher, and can be brought up to date for a single file on demand.

## In-Scope Capabilities
* **Runtime**:
  - [x] The index persists on disk across process restarts
  - [x] A file watcher keeps the index up to date automatically
  - [x] A single added, edited, or deleted file can be made searchable immediately (`IndexFileService`)
  - [x] Chosen paths (for example the index folder) can be excluded from indexing and watching (`ExcludedPaths`)
  - [x] An optional `IndexingListener` reports rescans, per-file outcomes and watcher-triggered passes

## Out-of-Scope / Future Enhancements
* A bootstrap/`Main` class assembling the indexer; wiring is left to the consumer application

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21, Maven, JUnit 5
* **Target Systems/Platforms**: JVM library embedded by a consumer application
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* runtime
* persistence
* watcher
* index-file

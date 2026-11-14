# Development Framework

## Purpose

This document describes how Uzzo Indexer is built, tested, and run.

## Technology Stack

- **Language / Runtime**: Java 21 (`maven.compiler.release=21`)
- **Frameworks / Libraries**: Apache Lucene 10.5.1 (`lucene-core`, `lucene-analysis-common`, `lucene-queryparser`), JavaParser 3.28.2, LangChain4j 1.20.2-beta30 (including `langchain4j-embeddings-all-minilm-l6-v2-q`, an in-process ONNX embedding model with no network call or API key)
- **Build Tool**: Maven
- **Test Tools**: JUnit 5 (JUnit Jupiter 6.1.3), Maven Surefire 3.5.2

## Development Workflow

- Follow a TDD workflow:
  1. Write a failing test and confirm it fails for the intended reason.
  2. Write the minimal production code to make it pass.
  3. Refactor with the suite green.
  4. Re-check the story's acceptance criteria and iterate.
- Keep indexer logic in `ste.uzzo.kb.indexer.*` and tool wrappers in `ste.uzzo.kb.tools`, so behavior is testable without a live LangChain4j agent.
- Verify stories against their acceptance criteria in `uzz/stories/`.
- Never regenerate summaries or embeddings during `reindex()`; they are written on demand through `AddSummary`.

## Build and Execution

- **Build**: `mvn compile`
- **Test**: `mvn test`
- **Run**: No bootstrap/`Main` class exists yet; the embedding application constructs the indexer and tools.

### Keywords
- development-framework
- toolchain
- build
- testing
- workflow
- tdd
- maven

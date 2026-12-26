/*
 * Copyright 2026 the original author or authors from the Uzzo and Uzzo Indexer project
 * (https://stefanofornari.github.io/uzzo-indexer).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ste.uzzo.kb.indexer.pipeline;

import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ste.uzzo.kb.indexer.analysis.IndexAnalyzers;
import ste.uzzo.kb.indexer.similarity.IndexSimilarities;
import ste.uzzo.kb.indexer.spec.SpecSectionSplitter;
import ste.uzzo.kb.indexer.symbol.SymbolExtractor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryIndexerListenerTest {

    @Test
    void aRescanIsReportedWithItsCountsAndEachFileWithItsOutcome(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Unchanged.java"), clazz("Unchanged"));
        Files.writeString(repo.resolve("Changed.java"), clazz("Changed"));
        Files.writeString(repo.resolve("Deleted.java"), clazz("Deleted"));
        Files.writeString(repo.resolve(".gitignore"), "Ignored.java\n");
        Files.writeString(repo.resolve("Ignored.java"), clazz("Ignored"));
        Recorder recorder = new Recorder();

        try (RepositoryIndexer indexer = newIndexer(recorder, (p, e) -> { })) {
            indexer.reindex(repo);
            recorder.events.clear();
            recorder.files.clear();
            recorder.fileCalls = 0;
            Files.writeString(repo.resolve("Changed.java"), clazz("Changed") + "// v2\n");
            Files.writeString(repo.resolve("New.java"), clazz("New"));
            Files.delete(repo.resolve("Deleted.java"));
            indexer.reindex(repo);
        }

        assertEquals("started", recorder.events.get(0));
        IndexingListener.RescanSummary summary = recorder.summary;
        assertEquals(2, summary.indexed());
        assertEquals(1, summary.unchanged());
        assertEquals(1, summary.removed());
        assertEquals(2, summary.ignored()); // Ignored.java and .gitignore itself
        assertEquals(0, summary.failed());
        assertNull(summary.failure());
        assertFalse(summary.elapsed().isNegative());
        assertEquals(IndexFileResult.Status.INDEXED, recorder.files.get("Changed.java"));
        assertEquals(IndexFileResult.Status.INDEXED, recorder.files.get("New.java"));
        assertEquals(IndexFileResult.Status.UNCHANGED, recorder.files.get("Unchanged.java"));
        assertEquals(IndexFileResult.Status.REMOVED, recorder.files.get("Deleted.java"));
        assertEquals(IndexFileResult.Status.IGNORED, recorder.files.get("Ignored.java"));
        assertEquals(summary.indexed() + summary.unchanged() + summary.removed() + summary.ignored(),
                recorder.fileCalls);
    }

    @Test
    void aFailureCarriesItsReasonAndIsCounted(@TempDir Path repo) throws IOException {
        Files.write(repo.resolve("Latin.java"), new byte[]{'/', '/', ' ', (byte) 0xE9, (byte) 0xFF, (byte) 0xFE});
        Recorder recorder = new Recorder();
        List<Path> errors = new ArrayList<>();

        try (RepositoryIndexer indexer = newIndexer(recorder, (p, e) -> errors.add(p))) {
            indexer.reindex(repo);
        }

        assertEquals(1, recorder.summary.failed());
        assertEquals(IndexFileResult.Status.FAILED, recorder.files.get("Latin.java"));
        assertFalse(recorder.reasons.get("Latin.java").isBlank());
        assertEquals(List.of(repo.resolve("Latin.java")), errors);
        assertNull(recorder.summary.failure());
    }

    @Test
    void indexFileReportsItsOutcome(@TempDir Path repo) throws IOException {
        Path a = repo.resolve("A.java");
        Files.writeString(a, clazz("A"));
        Recorder recorder = new Recorder();

        try (RepositoryIndexer indexer = newIndexer(recorder, (p, e) -> { })) {
            indexer.indexFile(repo, a);
            assertEquals(IndexFileResult.Status.INDEXED, recorder.files.get("A.java"));
            indexer.indexFile(repo, a);
            assertEquals(IndexFileResult.Status.UNCHANGED, recorder.files.get("A.java"));
            Files.delete(a);
            indexer.indexFile(repo, a);
            assertEquals(IndexFileResult.Status.REMOVED, recorder.files.get("A.java"));
        }
        assertTrue(recorder.events.isEmpty(), "indexFile is not a rescan");
    }

    @Test
    void aPassThatThrowsStillEnds(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("A.java"), clazz("A"));
        Recorder recorder = new Recorder();
        RepositoryIndexer indexer = newIndexer(recorder, (p, e) -> { });
        indexer.close();

        assertThrows(RuntimeException.class, () -> indexer.reindex(repo));

        assertEquals(List.of("started", "ended"), recorder.events);
        assertNotNull(recorder.summary.failure());
    }

    @Test
    void aListenerThatThrowsDoesNotAbortARescan(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("A.java"), clazz("A"));
        Files.writeString(repo.resolve("B.java"), clazz("B"));
        List<Exception> errors = new CopyOnWriteArrayList<>();
        IndexingListener broken = new IndexingListener() {
            @Override public void rescanStarted(Path root) { throw new IllegalStateException("boom"); }
            @Override public void fileProcessed(Path root, String p, IndexFileResult r) { throw new IllegalStateException("boom"); }
            @Override public void rescanEnded(Path root, RescanSummary s) { throw new IllegalStateException("boom"); }
        };

        try (RepositoryIndexer indexer = newIndexer(broken, (p, e) -> errors.add(e))) {
            indexer.reindex(repo);

            assertTrue(count(indexer, "A.java") > 0);
            assertTrue(count(indexer, "B.java") > 0);
        }
        assertEquals(4, errors.size());
        errors.forEach(e -> assertInstanceOf(IllegalStateException.class, e));
    }

    private static String clazz(String name) {
        return "package com.acme;\npublic class " + name + " {\n    public void run() { }\n}\n";
    }

    private static RepositoryIndexer newIndexer(IndexingListener listener,
                                                java.util.function.BiConsumer<Path, Exception> onError) throws IOException {
        IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
        config.setSimilarity(IndexSimilarities.perField());
        return new RepositoryIndexer(new IndexWriter(new ByteBuffersDirectory(), config), new SymbolExtractor(),
                new SpecSectionSplitter(), onError, ExcludedPaths.none(), listener);
    }

    private static int count(RepositoryIndexer indexer, String path) throws IOException {
        IndexSearcher searcher = indexer.acquireSearcher();
        try {
            return searcher.count(new TermQuery(new Term("path", path)));
        } finally {
            indexer.releaseSearcher(searcher);
        }
    }

    private static final class Recorder implements IndexingListener {
        final List<String> events = new CopyOnWriteArrayList<>();
        final Map<String, IndexFileResult.Status> files = new java.util.concurrent.ConcurrentHashMap<>();
        final Map<String, String> reasons = new java.util.concurrent.ConcurrentHashMap<>();
        volatile int fileCalls;
        volatile RescanSummary summary;

        @Override public void rescanStarted(Path root) { events.add("started"); }

        @Override public void fileProcessed(Path root, String relativePath, IndexFileResult result) {
            fileCalls++;
            files.put(relativePath, result.status());
            reasons.put(relativePath, result.reason());
        }

        @Override public void rescanEnded(Path root, RescanSummary summary) {
            events.add("ended");
            this.summary = summary;
        }
    }
}

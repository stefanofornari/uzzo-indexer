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
package ste.ai.uzz.kb.indexer.pipeline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryWatcherTest {

    private static final Duration DEBOUNCE = Duration.ofMillis(100);

    @Test
    void aFileChangeTriggersAReindexOfItsRoot(@TempDir Path root) throws Exception {
        RecordingReindexable recorder = new RecordingReindexable();
        try (RepositoryWatcher watcher = new RepositoryWatcher(recorder, List.of(root), DEBOUNCE)) {
            watcher.start();

            Files.writeString(root.resolve("Foo.java"), "class Foo {}");

            waitUntil(() -> recorder.roots.contains(root));
        }
    }

    @Test
    void afterCloseNothingIsReindexed(@TempDir Path root) throws Exception {
        RecordingReindexable recorder = new RecordingReindexable();
        RepositoryWatcher watcher = new RepositoryWatcher(recorder, List.of(root), DEBOUNCE);
        watcher.start();
        watcher.close();

        Files.writeString(root.resolve("Foo.java"), "class Foo {}");
        Thread.sleep(400);

        assertTrue(recorder.roots.isEmpty());
    }

    @Test
    void aDirectoryCreatedLaterIsWatchedToo(@TempDir Path root) throws Exception {
        RecordingReindexable recorder = new RecordingReindexable();
        try (RepositoryWatcher watcher = new RepositoryWatcher(recorder, List.of(root), DEBOUNCE)) {
            watcher.start();
            Path sub = Files.createDirectories(root.resolve("src/pkg"));
            waitUntil(() -> !recorder.roots.isEmpty());
            recorder.roots.clear();
            Thread.sleep(300); // let the directory-creation pass settle

            Files.writeString(sub.resolve("Late.java"), "class Late {}");

            waitUntil(() -> recorder.roots.contains(root));
        }
    }

    @Test
    void onlyTheRootThatChangedIsReindexed(@TempDir Path a, @TempDir Path b) throws Exception {
        RecordingReindexable recorder = new RecordingReindexable();
        try (RepositoryWatcher watcher = new RepositoryWatcher(recorder, List.of(a, b), DEBOUNCE)) {
            watcher.start();

            Files.writeString(b.resolve("Foo.java"), "class Foo {}");

            waitUntil(() -> recorder.roots.contains(b));
            Thread.sleep(300);
            assertFalse(recorder.roots.contains(a), "the untouched root must not be reindexed");
        }
    }

    @Test
    void aBurstOfChangesCoalescesIntoOneReindex(@TempDir Path root) throws Exception {
        RecordingReindexable recorder = new RecordingReindexable();
        try (RepositoryWatcher watcher = new RepositoryWatcher(recorder, List.of(root), Duration.ofMillis(300))) {
            watcher.start();

            for (int i = 0; i < 10; i++) {
                Files.writeString(root.resolve("F" + i + ".java"), "class F" + i + " {}");
            }

            waitUntil(() -> !recorder.roots.isEmpty());
            Thread.sleep(600);
            assertEquals(1, recorder.roots.size(), "ten quick writes should cost one pass, not ten");
        }
    }

    @Test
    void closeWaitsForAReindexThatIsAlreadyRunning(@TempDir Path root) throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean();
        AtomicBoolean finished = new AtomicBoolean();
        Reindexable slow = r -> {
            started.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                interrupted.set(true);
            }
            finished.set(true);
        };
        RepositoryWatcher watcher = new RepositoryWatcher(slow, List.of(root), DEBOUNCE);
        watcher.start();
        Files.writeString(root.resolve("Foo.java"), "class Foo {}");
        assertTrue(started.await(5, TimeUnit.SECONDS));

        CountDownLatch closed = new CountDownLatch(1);
        Thread closer = new Thread(() -> {
            try {
                watcher.close();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            closed.countDown();
        });
        closer.start();

        assertFalse(closed.await(300, TimeUnit.MILLISECONDS), "close() must wait for the running pass");
        release.countDown();
        assertTrue(closed.await(5, TimeUnit.SECONDS));
        assertTrue(finished.get());
        assertFalse(interrupted.get(), "the running pass must not be interrupted halfway");
    }

    @Test
    void aFailingReindexIsReportedAndTheWatcherKeepsWorking(@TempDir Path root) throws Exception {
        List<Exception> errors = new CopyOnWriteArrayList<>();
        RecordingReindexable recorder = new RecordingReindexable();
        AtomicBoolean first = new AtomicBoolean(true);
        Reindexable flaky = r -> {
            if (first.getAndSet(false)) {
                throw new IOException("disk hiccup");
            }
            recorder.reindex(r);
        };
        try (RepositoryWatcher watcher = new RepositoryWatcher(flaky, List.of(root), DEBOUNCE, errors::add)) {
            watcher.start();

            Files.writeString(root.resolve("One.java"), "class One {}");
            waitUntil(() -> errors.size() == 1);

            Files.writeString(root.resolve("Two.java"), "class Two {}");
            waitUntil(() -> recorder.roots.contains(root));
        }
    }

    @Test
    void anOverflowMeansAnythingMayHaveChanged(@TempDir Path root) throws Exception {
        RecordingReindexable recorder = new RecordingReindexable();
        try (RepositoryWatcher watcher = new RepositoryWatcher(recorder, List.of(root), DEBOUNCE)) {
            watcher.start();

            watcher.onEvent(root, StandardWatchEventKinds.OVERFLOW, null);

            waitUntil(() -> recorder.roots.contains(root));
        }
    }

    @Test
    void aWatchedRepositoryBecomesSearchableWithoutAnyManualReindex(@TempDir Path root) throws Exception {
        org.apache.lucene.index.IndexWriterConfig config =
                new org.apache.lucene.index.IndexWriterConfig(ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers.perField());
        config.setSimilarity(ste.ai.uzz.kb.indexer.similarity.IndexSimilarities.perField());
        org.apache.lucene.index.IndexWriter writer =
                new org.apache.lucene.index.IndexWriter(new org.apache.lucene.store.ByteBuffersDirectory(), config);
        try (RepositoryIndexer indexer = new RepositoryIndexer(writer,
                new ste.ai.uzz.kb.indexer.symbol.SymbolExtractor(),
                new ste.ai.uzz.kb.indexer.spec.SpecSectionSplitter());
             RepositoryWatcher watcher = new RepositoryWatcher(indexer, List.of(root), DEBOUNCE)) {
            watcher.start();

            Files.writeString(root.resolve("Foo.java"), "package com.acme;\npublic class Foo { public void run() { } }\n");

            waitUntil(() -> count(indexer, "path", "Foo.java") > 0);
        }
    }

    private static int count(RepositoryIndexer indexer, String field, String value) throws IOException {
        org.apache.lucene.search.IndexSearcher searcher = indexer.acquireSearcher();
        try {
            return searcher.count(new org.apache.lucene.search.TermQuery(new org.apache.lucene.index.Term(field, value)));
        } finally {
            indexer.releaseSearcher(searcher);
        }
    }

    // ---- helpers

    private interface Condition {
        boolean holds() throws Exception;
    }

    private static void waitUntil(Condition condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (condition.holds()) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("condition not reached within 10s");
    }

    private static final class RecordingReindexable implements Reindexable {
        final List<Path> roots = new CopyOnWriteArrayList<>();

        @Override
        public void reindex(Path root) {
            roots.add(root);
        }
    }
}

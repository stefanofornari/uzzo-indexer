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
import org.apache.lucene.store.FSDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ste.uzzo.kb.indexer.analysis.IndexAnalyzers;
import ste.uzzo.kb.indexer.section.KbSectionSplitter;
import ste.uzzo.kb.indexer.symbol.SymbolExtractor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryWatcherExclusionListenerTest {

    private static final Duration DEBOUNCE = Duration.ofMillis(100);

    @Test
    void changesInAnExcludedDirectoryDoNotTriggerAReindexButOthersDo(@TempDir Path root) throws Exception {
        Path skip = Files.createDirectories(root.resolve("skip"));
        Files.createDirectories(root.resolve("src"));
        List<Path> reindexed = new CopyOnWriteArrayList<>();

        try (RepositoryWatcher watcher = watcher(root, reindexed::add, new IndexingListener() { }, List.of(skip))) {
            watcher.start();

            Files.writeString(skip.resolve("A.txt"), "x");
            Thread.sleep(500);
            assertTrue(reindexed.isEmpty(), "excluded changes must not trigger a pass");

            Files.writeString(root.resolve("src/B.java"), "class B {}");
            waitUntil(() -> reindexed.contains(root));
        }
    }

    @Test
    void anExcludedDirectoryCreatedAfterStartIsNotWatched(@TempDir Path root) throws Exception {
        Path skip = root.resolve("late");
        List<Path> reindexed = new CopyOnWriteArrayList<>();

        try (RepositoryWatcher watcher = watcher(root, reindexed::add, new IndexingListener() { }, List.of(Path.of("late")))) {
            watcher.start();

            Files.createDirectories(skip);
            Files.writeString(skip.resolve("A.txt"), "x");
            Thread.sleep(600);

            assertTrue(reindexed.isEmpty());
        }
    }

    @Test
    void anOverflowStillMarksTheRootDirty(@TempDir Path root) throws Exception {
        List<Path> reindexed = new CopyOnWriteArrayList<>();

        try (RepositoryWatcher watcher = watcher(root, reindexed::add, new IndexingListener() { }, List.of(root.resolve("skip")))) {
            watcher.start();
            watcher.onEvent(root, StandardWatchEventKinds.OVERFLOW, null);

            waitUntil(() -> reindexed.contains(root));
        }
    }

    @Test
    void anIndexCommittedInsideTheRepositoryDoesNotLoop(@TempDir Path root) throws Exception {
        Path indexDir = root.resolve(".uzzo-index");
        Files.writeString(root.resolve("A.java"), "package p;\npublic class A { }\n");
        AtomicInteger passes = new AtomicInteger();
        IndexingListener counting = new IndexingListener() {
            @Override public void rescanStarted(Path r) { passes.incrementAndGet(); }
        };
        ExcludedPaths excluded = new ExcludedPaths(List.of(indexDir));
        IndexWriter writer = new IndexWriter(FSDirectory.open(indexDir), new IndexWriterConfig(IndexAnalyzers.perField()));

        try (RepositoryIndexer indexer = new RepositoryIndexer(writer, new SymbolExtractor(), new KbSectionSplitter(),
                     (p, e) -> { }, excluded, counting);
             RepositoryWatcher watcher = new RepositoryWatcher(indexer, List.of(root), DEBOUNCE, e -> { }, excluded, counting)) {
            indexer.reindex(root);
            writer.commit();
            watcher.start();
            passes.set(0);

            Files.writeString(root.resolve("A.java"), "package p;\npublic class A { void run() { } }\n");
            waitUntil(() -> passes.get() == 1);
            writer.commit();
            Thread.sleep(800);

            assertEquals(1, passes.get(), "committing the index must not wake the watcher again");
        } finally {
            writer.close();
        }
    }

    @Test
    void aTriggeredPassIsReportedBeforeTheRescanAndABurstIsOnePass(@TempDir Path root) throws Exception {
        List<String> events = new CopyOnWriteArrayList<>();
        IndexingListener listener = new IndexingListener() {
            @Override public void watcherPassTriggered(Path r) { events.add("triggered"); }
        };

        try (RepositoryWatcher watcher = watcher(root, r -> events.add("reindex"), listener, List.of())) {
            watcher.start();
            for (int i = 0; i < 10; i++) {
                Files.writeString(root.resolve("F" + i + ".java"), "class F" + i + " {}");
            }

            waitUntil(() -> events.size() >= 2);
            Thread.sleep(500);
            assertEquals(List.of("triggered", "reindex"), events);
        }
    }

    @Test
    void aListenerThatThrowsDoesNotStopTheWatcher(@TempDir Path root) throws Exception {
        List<Path> reindexed = new CopyOnWriteArrayList<>();
        List<Exception> errors = new CopyOnWriteArrayList<>();
        IndexingListener broken = new IndexingListener() {
            @Override public void watcherPassTriggered(Path r) { throw new IllegalStateException("boom"); }
        };

        try (RepositoryWatcher watcher = new RepositoryWatcher(reindexed::add, List.of(root), DEBOUNCE, errors::add,
                ExcludedPaths.none(), broken)) {
            watcher.start();

            Files.writeString(root.resolve("A.java"), "class A {}");
            waitUntil(() -> reindexed.size() == 1);
            Files.writeString(root.resolve("B.java"), "class B {}");
            waitUntil(() -> reindexed.size() == 2);
        }
        assertEquals(2, errors.size());
    }

    @Test
    void closingBetweenPassesIsNotBlockedByASlowListener(@TempDir Path root) throws Exception {
        List<Path> reindexed = new CopyOnWriteArrayList<>();
        IndexingListener slow = new IndexingListener() {
            @Override public void watcherPassTriggered(Path r) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        RepositoryWatcher watcher = watcher(root, reindexed::add, slow, List.of());
        watcher.start();
        Files.writeString(root.resolve("A.java"), "class A {}");
        waitUntil(() -> !reindexed.isEmpty());

        long begin = System.nanoTime();
        watcher.close();

        assertTrue(Duration.ofNanos(System.nanoTime() - begin).toMillis() < 1000);
    }

    private static RepositoryWatcher watcher(Path root, Reindexable reindexable, IndexingListener listener,
                                             List<Path> excluded) throws Exception {
        return new RepositoryWatcher(reindexable, List.of(root), DEBOUNCE, e -> { }, new ExcludedPaths(excluded), listener);
    }

    private static void waitUntil(java.util.concurrent.Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (condition.call()) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("condition not reached within 10s");
    }
}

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

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Keeps an index up to date automatically by watching a set of root directories
 * (recursively) and asking a {@link Reindexable} to reindex a root whenever
 * something under it changes.
 *
 * <p>This is an <em>additional</em> trigger: {@link Reindexable#reindex} stays
 * callable on its own (at IDE startup, on demand), and the watcher relies on it
 * being idempotent and hash-incremental. Because of that, the watcher does not
 * need to interpret events precisely: any event, including {@code OVERFLOW},
 * just marks the root dirty, and the pass itself works out what really changed.
 *
 * <p>Bursts of events (a build, a git checkout, a "save all") are coalesced:
 * a root is reindexed once no new event has arrived for the debounce period.
 * Directories named {@code .git}, {@code target}, {@code build}, {@code node_modules}
 * and {@code .idea} are not watched; they hold no sources and generate most of the noise.
 *
 * <p>A reindex that throws is reported to the error handler and the watcher
 * carries on. {@link #close()} lets a pass that is already running finish
 * (it is never interrupted halfway) and then stops the watcher.
 */
public final class RepositoryWatcher implements Closeable {

    private static final Set<String> NOT_WATCHED = Set.of(".git", "target", "build", "node_modules", ".idea");
    private static final long POLL_MILLIS = 25;

    private final Reindexable reindexable;
    private final List<Path> roots;
    private final long debounceNanos;
    private final Consumer<Exception> errorHandler;
    private final ExcludedPaths excluded;
    private final IndexingListener listener;
    private final WatchService watchService;
    private final Map<WatchKey, WatchedDir> watched = new ConcurrentHashMap<>();
    /** root -> nanoTime of its most recent event */
    private final Map<Path, Long> dirty = new ConcurrentHashMap<>();
    private volatile boolean running;
    private Thread thread;

    private record WatchedDir(Path directory, Path root) { }

    public RepositoryWatcher(Reindexable reindexable, List<Path> roots, Duration debounce) throws IOException {
        this(reindexable, roots, debounce, error -> { });
    }

    public RepositoryWatcher(Reindexable reindexable, List<Path> roots, Duration debounce,
                             Consumer<Exception> errorHandler) throws IOException {
        this(reindexable, roots, debounce, errorHandler, ExcludedPaths.none(), new IndexingListener() { });
    }

    /**
     * @param excluded paths that are not watched; events for them never mark a root dirty
     * @param listener told when a pass is triggered; a listener that throws is reported to
     *                 {@code errorHandler} and never stops the watcher
     */
    public RepositoryWatcher(Reindexable reindexable, List<Path> roots, Duration debounce,
                             Consumer<Exception> errorHandler, ExcludedPaths excluded,
                             IndexingListener listener) throws IOException {
        this.excluded = excluded;
        this.listener = listener;
        this.reindexable = reindexable;
        this.roots = roots.stream().map(r -> r.toAbsolutePath().normalize()).toList();
        this.debounceNanos = debounce.toNanos();
        this.errorHandler = errorHandler;
        this.watchService = FileSystems.getDefault().newWatchService();
    }

    public synchronized void start() throws IOException {
        if (thread != null) {
            return;
        }
        for (Path root : roots) {
            register(root, root);
        }
        running = true;
        thread = new Thread(this::run, "repository-watcher");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void close() throws IOException {
        Thread toJoin;
        synchronized (this) {
            running = false;
            toJoin = thread;
        }
        if (toJoin != null && toJoin != Thread.currentThread()) {
            try {
                toJoin.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        watchService.close();
    }

    /** Package-visible so tests can inject events (an OVERFLOW cannot be produced on demand). */
    void onEvent(Path root, WatchEvent.Kind<?> kind, Path changed) {
        if (changed != null && excluded.isExcluded(root, changed)) {
            return;
        }
        dirty.put(root, System.nanoTime());
        if (kind == StandardWatchEventKinds.ENTRY_CREATE && changed != null && Files.isDirectory(changed)) {
            try {
                register(changed, root);
            } catch (IOException e) {
                errorHandler.accept(e);
            }
        }
    }

    private void run() {
        while (running) {
            try {
                WatchKey key = watchService.poll(POLL_MILLIS, TimeUnit.MILLISECONDS);
                if (key != null) {
                    handle(key);
                }
                flushQuietRoots();
            } catch (InterruptedException | ClosedWatchServiceException e) {
                return;
            } catch (RuntimeException e) {
                errorHandler.accept(e);
            }
        }
    }

    private void handle(WatchKey key) {
        WatchedDir dir = watched.get(key);
        if (dir != null) {
            for (WatchEvent<?> event : key.pollEvents()) {
                Path changed = event.kind() == StandardWatchEventKinds.OVERFLOW
                        ? null
                        : dir.directory().resolve((Path) event.context());
                onEvent(dir.root(), event.kind(), changed);
            }
        }
        if (!key.reset()) {
            watched.remove(key); // the directory itself is gone
        }
    }

    private void flushQuietRoots() {
        long now = System.nanoTime();
        for (Path root : roots) {
            Long last = dirty.get(root);
            if (last != null && now - last >= debounceNanos && dirty.remove(root, last)) {
                try {
                    listener.watcherPassTriggered(root);
                } catch (RuntimeException e) {
                    errorHandler.accept(e);
                }
                try {
                    reindexable.reindex(root);
                } catch (IOException | RuntimeException e) {
                    errorHandler.accept(e);
                }
            }
        }
    }

    private void register(Path start, Path root) throws IOException {
        Files.walkFileTree(start, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if ((!dir.equals(start) && NOT_WATCHED.contains(dir.getFileName().toString()))
                        || (!dir.equals(root) && excluded.isExcluded(root, dir))) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                WatchKey key = dir.register(watchService,
                        StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_MODIFY,
                        StandardWatchEventKinds.ENTRY_DELETE);
                watched.put(key, new WatchedDir(dir, root));
                return FileVisitResult.CONTINUE;
            }
        });
    }
}

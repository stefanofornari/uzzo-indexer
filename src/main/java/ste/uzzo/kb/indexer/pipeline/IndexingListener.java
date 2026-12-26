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

import java.nio.file.Path;
import java.time.Duration;

/**
 * Optional observer of indexing and watcher activity, so an application can log what the indexer does
 * without the library depending on a logging framework. Every method has an empty default.
 *
 * <p>Calls come from the thread that runs the pass, one per file on a large first rescan: implementations
 * must be quick and thread-safe. Nothing passed here contains file contents. A listener that throws is
 * caught by the caller; the exception goes to the error callbacks and the work carries on.
 */
public interface IndexingListener {

    /**
     * Counts and timing of a finished rescan. {@code failure} is the exception that ended the pass early,
     * or {@code null} if the pass completed.
     */
    record RescanSummary(int indexed, int unchanged, int removed, int ignored, int failed,
                         Duration elapsed, Exception failure) { }

    default void rescanStarted(Path root) { }

    /** @param relativePath the path of the file relative to {@code root}, with {@code /} separators */
    default void fileProcessed(Path root, String relativePath, IndexFileResult result) { }

    default void rescanEnded(Path root, RescanSummary summary) { }

    /** The watcher's quiet period elapsed for {@code root}; a rescan follows. */
    default void watcherPassTriggered(Path root) { }
}

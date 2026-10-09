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

import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Opens a persistent, on-disk Lucene {@link Directory} at a given path —
 * everything already indexed survives a process restart, unlike the
 * in-memory {@code ByteBuffersDirectory} used throughout this project's own
 * tests. Lucene's own single-writer lock (the default {@code
 * NativeFSLockFactory} that {@link FSDirectory#open} applies) is relied on
 * as-is: a second {@code IndexWriter} on the same path fails with a clear
 * {@code LockObtainFailedException} rather than being allowed to corrupt
 * the index.
 */
public final class IndexDirectories {

    private IndexDirectories() {
    }

    public static Directory open(Path path) throws IOException {
        Files.createDirectories(path);
        return FSDirectory.open(path);
    }
}

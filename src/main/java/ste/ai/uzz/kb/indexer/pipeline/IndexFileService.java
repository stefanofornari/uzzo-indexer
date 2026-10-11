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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;

/**
 * Brings the index in line with one file named by a caller (typically the LLM), after checking
 * that the file lies under one of the roots the indexer is responsible for. All indexing
 * logic stays in {@link RepositoryIndexer#indexFile}; this class only resolves and vets the path.
 *
 * <p>A relative path is resolved against the first root where that file exists; if it exists
 * nowhere (for instance because it was just deleted) against the first root it would lie under.
 * Paths are normalized, so {@code ../} cannot be used to leave a root.
 */
public final class IndexFileService {

    private final RepositoryIndexer indexer;
    private final List<Path> roots;

    public IndexFileService(RepositoryIndexer indexer, List<Path> roots) {
        this.indexer = indexer;
        this.roots = roots.stream().map(r -> r.toAbsolutePath().normalize()).toList();
    }

    public IndexFileResult indexFile(String path) throws IOException {
        if (path == null || path.isBlank()) {
            return IndexFileResult.failed("no path given");
        }
        Path requested;
        try {
            requested = Path.of(path.strip());
        } catch (InvalidPathException e) {
            return IndexFileResult.failed("invalid path");
        }

        Path chosenRoot = null;
        Path chosenFile = null;
        for (Path root : roots) {
            Path candidate = requested.isAbsolute() ? requested.normalize() : root.resolve(requested).normalize();
            if (!candidate.startsWith(root)) {
                continue;
            }
            if (chosenRoot == null) {
                chosenRoot = root;
                chosenFile = candidate;
            }
            if (Files.exists(candidate)) {
                chosenRoot = root;
                chosenFile = candidate;
                break;
            }
        }
        if (chosenRoot == null) {
            return IndexFileResult.failed("outside the indexed roots");
        }
        return indexer.indexFile(chosenRoot, chosenFile);
    }
}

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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;

/**
 * A set of paths the indexer and the watcher leave alone, for instance an index stored inside the
 * repository. Paths may be absolute or relative to the root they are checked against. Comparison is done on
 * normalized, link-resolved paths, so a link leading into an excluded path does not escape the exclusion.
 * An excluded directory excludes everything under it; a path that does not exist is not an error.
 */
public final class ExcludedPaths {

    private static final ExcludedPaths NONE = new ExcludedPaths(List.of());

    private final List<Path> paths;

    public ExcludedPaths(Collection<Path> paths) {
        this.paths = List.copyOf(paths);
    }

    public static ExcludedPaths none() {
        return NONE;
    }

    public boolean isEmpty() {
        return paths.isEmpty();
    }

    /** @return true if {@code candidate} is one of the excluded paths or lies under one of them */
    public boolean isExcluded(Path root, Path candidate) {
        if (paths.isEmpty()) {
            return false;
        }
        Path resolved = resolve(root.resolve(candidate));
        for (Path excluded : paths) {
            if (resolved.startsWith(resolve(root.resolve(excluded)))) {
                return true;
            }
        }
        return false;
    }

    /** Resolves links as far as the path exists; the part that does not exist yet is only normalized. */
    private static Path resolve(Path path) {
        Path absolute = path.toAbsolutePath().normalize();
        Path existing = absolute;
        while (existing != null && !Files.exists(existing)) {
            existing = existing.getParent();
        }
        if (existing == null) {
            return absolute;
        }
        try {
            return existing.toRealPath().resolve(existing.relativize(absolute)).normalize();
        } catch (IOException e) {
            return absolute;
        }
    }
}

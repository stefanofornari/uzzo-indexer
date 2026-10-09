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
package ste.ai.uzz.kb.indexer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Walks a repository directory and classifies every regular file it finds.
 * This is the entry point every other indexing stage consumes: it decides
 * which files get parsed as code, which as specs, and which are skipped
 * entirely, before any parsing work happens.
 */
public final class RepositoryClassifier {

    private final FileClassifier fileClassifier;

    public RepositoryClassifier(FileClassifier fileClassifier) {
        this.fileClassifier = fileClassifier;
    }

    public List<ClassifiedFile> classify(Path root) throws IOException {
        try (Stream<Path> paths = Files.walk(root)) {
            return paths
                    .filter(Files::isRegularFile)
                    .map(path -> new ClassifiedFile(path, fileClassifier.classify(path)))
                    .toList();
        }
    }
}

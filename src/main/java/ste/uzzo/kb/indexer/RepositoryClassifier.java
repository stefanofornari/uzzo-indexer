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
package ste.uzzo.kb.indexer;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Walks a repository directory and classifies every regular file it finds.
 * This is the entry point every other indexing stage consumes: it decides
 * which files get parsed as code, which as knowledge base documents, and which are skipped
 * entirely, before any parsing work happens.
 *
 * <p>An optional exclusion predicate is applied while walking: an excluded directory is not traversed
 * and an excluded file is neither read nor classified.
 */
public final class RepositoryClassifier {

    private final FileClassifier fileClassifier;
    private final Predicate<Path> excluded;

    public RepositoryClassifier(FileClassifier fileClassifier) {
        this(fileClassifier, path -> false);
    }

    public RepositoryClassifier(FileClassifier fileClassifier, Predicate<Path> excluded) {
        this.fileClassifier = fileClassifier;
        this.excluded = excluded;
    }

    public List<ClassifiedFile> classify(Path root) throws IOException {
        List<ClassifiedFile> result = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                return !dir.equals(root) && excluded.test(dir) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (Files.isRegularFile(file) && !excluded.test(file)) {
                    result.add(new ClassifiedFile(file, fileClassifier.classify(file)));
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) throws IOException {
                throw e;
            }
        });
        return result;
    }
}

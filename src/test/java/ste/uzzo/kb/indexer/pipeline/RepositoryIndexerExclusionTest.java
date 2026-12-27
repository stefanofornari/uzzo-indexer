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
import ste.uzzo.kb.indexer.section.KbSectionSplitter;
import ste.uzzo.kb.indexer.symbol.SymbolExtractor;
import ste.uzzo.kb.indexer.symbol.SymbolUnit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryIndexerExclusionTest {

    @Test
    void anExcludedDirectoryIsNotIndexed(@TempDir Path repo) throws IOException {
        writeClass(repo.resolve("kept/A.java"), "A");
        writeClass(repo.resolve(".uzzo-index/B.java"), "B");

        try (RepositoryIndexer indexer = newIndexer(repo, List.of(repo.resolve(".uzzo-index")), new SymbolExtractor())) {
            indexer.reindex(repo);

            assertTrue(count(indexer, "kept/A.java") > 0);
            assertEquals(0, count(indexer, ".uzzo-index/B.java"));
        }
    }

    @Test
    void anExcludedDirectoryIsNotTraversed(@TempDir Path repo) throws IOException {
        writeClass(repo.resolve("kept/A.java"), "A");
        for (int i = 0; i < 5; i++) {
            writeClass(repo.resolve("skip/F" + i + ".java"), "F" + i);
        }
        List<Path> read = new CopyOnWriteArrayList<>();
        SymbolExtractor delegate = new SymbolExtractor();

        try (RepositoryIndexer indexer = newIndexer(repo, List.of(repo.resolve("skip")), (root, file) -> {
            read.add(file);
            return delegate.extract(root, file);
        })) {
            indexer.reindex(repo);
        }

        assertEquals(List.of(repo.resolve("kept/A.java")), read);
    }

    @Test
    void aRelativeExcludedPathIsResolvedAgainstTheRoot(@TempDir Path repo) throws IOException {
        writeClass(repo.resolve("skip/B.java"), "B");
        writeClass(repo.resolve("A.java"), "A");

        try (RepositoryIndexer indexer = newIndexer(repo, List.of(Path.of("skip")), new SymbolExtractor())) {
            indexer.reindex(repo);

            assertEquals(0, count(indexer, "skip/B.java"));
            assertTrue(count(indexer, "A.java") > 0);
        }
    }

    @Test
    void aLinkIntoAnExcludedPathDoesNotEscapeTheExclusion(@TempDir Path repo) throws IOException {
        writeClass(repo.resolve("skip/B.java"), "B");
        Files.createSymbolicLink(repo.resolve("Link.java"), repo.resolve("skip/B.java"));

        try (RepositoryIndexer indexer = newIndexer(repo, List.of(repo.resolve("skip")), new SymbolExtractor())) {
            indexer.reindex(repo);

            assertEquals(0, count(indexer, "Link.java"));
            assertEquals(0, count(indexer, "skip/B.java"));
        }
    }

    @Test
    void indexingASingleExcludedFileIsIgnored(@TempDir Path repo) throws IOException {
        writeClass(repo.resolve("skip/B.java"), "B");

        try (RepositoryIndexer indexer = newIndexer(repo, List.of(repo.resolve("skip")), new SymbolExtractor())) {
            IndexFileResult result = indexer.indexFile(repo, repo.resolve("skip/B.java"));

            assertEquals(IndexFileResult.Status.IGNORED, result.status());
            assertEquals(0, count(indexer, "skip/B.java"));
        }
    }

    @Test
    void aFileIndexedBeforeItWasExcludedIsPurged(@TempDir Path repo) throws IOException {
        writeClass(repo.resolve("skip/B.java"), "B");
        IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
        IndexWriter writer = new IndexWriter(new ByteBuffersDirectory(), config);

        try (RepositoryIndexer first = newIndexer(writer, List.of(), new SymbolExtractor())) {
            first.reindex(repo);
            assertTrue(count(first, "skip/B.java") > 0);
        }
        try (RepositoryIndexer second = newIndexer(writer, List.of(repo.resolve("skip")), new SymbolExtractor())) {
            second.reindex(repo);
            assertEquals(0, count(second, "skip/B.java"));
        }
    }

    @Test
    void aMissingExcludedPathIsNotAnError(@TempDir Path repo) throws IOException {
        writeClass(repo.resolve("A.java"), "A");

        try (RepositoryIndexer indexer = newIndexer(repo, List.of(repo.resolve("nope/deeper")), new SymbolExtractor())) {
            indexer.reindex(repo);

            assertTrue(count(indexer, "A.java") > 0);
        }
    }

    private static void writeClass(Path file, String name) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, "package com.acme;\npublic class " + name + " {\n    public void run() { }\n}\n");
    }

    private static RepositoryIndexer newIndexer(Path repo, List<Path> excluded, SymbolSource source) throws IOException {
        IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
        config.setSimilarity(IndexSimilarities.perField());
        return newIndexer(new IndexWriter(new ByteBuffersDirectory(), config), excluded, source);
    }

    private static RepositoryIndexer newIndexer(IndexWriter writer, List<Path> excluded, SymbolSource source)
            throws IOException {
        return new RepositoryIndexer(writer, source, new KbSectionSplitter(),
                (path, error) -> { }, new ExcludedPaths(excluded), new IndexingListener() { });
    }

    private static int count(RepositoryIndexer indexer, String path) throws IOException {
        IndexSearcher searcher = indexer.acquireSearcher();
        try {
            return searcher.count(new TermQuery(new Term("path", path)));
        } finally {
            indexer.releaseSearcher(searcher);
        }
    }
}

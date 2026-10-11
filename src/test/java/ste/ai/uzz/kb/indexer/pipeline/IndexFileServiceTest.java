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

import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers;
import ste.ai.uzz.kb.indexer.similarity.IndexSimilarities;
import ste.ai.uzz.kb.indexer.spec.SpecSectionSplitter;
import ste.ai.uzz.kb.indexer.symbol.SymbolExtractor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndexFileServiceTest {

    @Test
    void indexesAnAbsolutePathUnderAConfiguredRoot(@TempDir Path root) throws IOException {
        Files.writeString(root.resolve("Foo.java"), java("Foo"));

        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileService service = new IndexFileService(indexer, List.of(root));

            IndexFileResult result = service.indexFile(root.resolve("Foo.java").toString());

            assertEquals(IndexFileResult.Status.INDEXED, result.status());
            assertTrue(count(indexer, "path", "Foo.java") > 0);
        }
    }

    @Test
    void indexesAPathGivenRelativeToTheRootThatContainsIt(@TempDir Path first, @TempDir Path second) throws IOException {
        Files.writeString(second.resolve("Bar.java"), java("Bar"));

        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileService service = new IndexFileService(indexer, List.of(first, second));

            IndexFileResult result = service.indexFile("Bar.java");

            assertEquals(IndexFileResult.Status.INDEXED, result.status());
            assertTrue(count(indexer, "path", "Bar.java") > 0);
        }
    }

    @Test
    void indexesAnAbsolutePathUnderTheSecondRootRelativeToThatRoot(@TempDir Path first, @TempDir Path second) throws IOException {
        Files.writeString(second.resolve("Bar.java"), java("Bar"));

        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileService service = new IndexFileService(indexer, List.of(first, second));

            assertEquals(IndexFileResult.Status.INDEXED, service.indexFile(second.resolve("Bar.java").toString()).status());
            assertTrue(count(indexer, "path", "Bar.java") > 0);
        }
    }

    @Test
    void rejectsAnAbsolutePathOutsideEveryRootAndLeavesTheIndexUnchanged(@TempDir Path root, @TempDir Path elsewhere) throws IOException {
        Files.writeString(elsewhere.resolve("Evil.java"), java("Evil"));

        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileService service = new IndexFileService(indexer, List.of(root));

            IndexFileResult result = service.indexFile(elsewhere.resolve("Evil.java").toString());

            assertEquals(IndexFileResult.Status.FAILED, result.status());
            assertEquals("outside the indexed roots", result.reason());
            assertEquals(0, count(indexer, "path", "Evil.java"));
        }
    }

    @Test
    void rejectsARelativePathThatEscapesTheRootThroughDotDot(@TempDir Path parent) throws IOException {
        Path root = Files.createDirectories(parent.resolve("repo"));
        Files.writeString(parent.resolve("Evil.java"), java("Evil"));

        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileService service = new IndexFileService(indexer, List.of(root));

            IndexFileResult result = service.indexFile("../Evil.java");

            assertEquals(IndexFileResult.Status.FAILED, result.status());
            assertEquals("outside the indexed roots", result.reason());
            assertEquals(0, count(indexer, "path", "../Evil.java"));
        }
    }

    @Test
    void aBlankPathFailsWithAClearReason(@TempDir Path root) throws IOException {
        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileResult result = new IndexFileService(indexer, List.of(root)).indexFile("  ");

            assertEquals(IndexFileResult.Status.FAILED, result.status());
            assertEquals("no path given", result.reason());
        }
    }

    @Test
    void aDeletedFileGivenByRelativePathIsPurged(@TempDir Path root) throws IOException {
        Path file = root.resolve("Foo.java");
        Files.writeString(file, java("Foo"));

        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileService service = new IndexFileService(indexer, List.of(root));
            service.indexFile("Foo.java");
            Files.delete(file);

            IndexFileResult result = service.indexFile("Foo.java");

            assertEquals(IndexFileResult.Status.REMOVED, result.status());
            assertEquals(0, count(indexer, "path", "Foo.java"));
        }
    }

    private static String java(String name) {
        return "package com.acme;\npublic class " + name + " {\n    public void run() { }\n}\n";
    }

    private static int count(RepositoryIndexer indexer, String field, String value) throws IOException {
        IndexSearcher searcher = indexer.acquireSearcher();
        try {
            return searcher.count(new TermQuery(new Term(field, value)));
        } finally {
            indexer.releaseSearcher(searcher);
        }
    }

    private static RepositoryIndexer newIndexer() throws IOException {
        IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
        config.setSimilarity(IndexSimilarities.perField());
        return new RepositoryIndexer(new IndexWriter(new ByteBuffersDirectory(), config),
                new SymbolExtractor(), new SpecSectionSplitter());
    }
}

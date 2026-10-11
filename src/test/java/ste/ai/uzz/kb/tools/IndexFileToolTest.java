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
package ste.ai.uzz.kb.tools;

import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers;
import ste.ai.uzz.kb.indexer.pipeline.IndexFileService;
import ste.ai.uzz.kb.indexer.pipeline.RepositoryIndexer;
import ste.ai.uzz.kb.indexer.spec.SpecSectionSplitter;
import ste.ai.uzz.kb.indexer.symbol.SymbolExtractor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IndexFileToolTest {

    @Test
    void reportsTheStatusAsPlainText(@TempDir Path root) throws IOException {
        Files.writeString(root.resolve("Foo.java"), "package a;\npublic class Foo { }\n");

        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileTool tool = new IndexFileTool(new IndexFileService(indexer, List.of(root)));

            assertEquals("INDEXED", tool.indexFile("Foo.java"));
            assertEquals("UNCHANGED", tool.indexFile("Foo.java"));
        }
    }

    @Test
    void aFailureIsReturnedWithItsReasonRatherThanThrown(@TempDir Path root) throws IOException {
        try (RepositoryIndexer indexer = newIndexer()) {
            IndexFileTool tool = new IndexFileTool(new IndexFileService(indexer, List.of(root)));

            assertEquals("FAILED: file not found", tool.indexFile("Nope.java"));
        }
    }

    private static RepositoryIndexer newIndexer() throws IOException {
        return new RepositoryIndexer(
                new IndexWriter(new ByteBuffersDirectory(), new IndexWriterConfig(IndexAnalyzers.perField())),
                new SymbolExtractor(), new SpecSectionSplitter());
    }
}

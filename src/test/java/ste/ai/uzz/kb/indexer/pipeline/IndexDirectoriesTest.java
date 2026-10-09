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

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.LockObtainFailedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndexDirectoriesTest {

    @Test
    void indexSurvivesClosingAndReopeningFromDisk(@TempDir Path tempDir) throws IOException {
        Path indexPath = tempDir.resolve("index");

        // Simulate one process: open, write, commit, fully close.
        try (Directory dir = IndexDirectories.open(indexPath)) {
            try (IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig())) {
                Document doc = new Document();
                doc.add(new StringField("id", "file:Foo.java", Field.Store.YES));
                writer.addDocument(doc);
            }
        }

        // Simulate a new process: a brand new Directory instance over the same path.
        try (Directory reopened = IndexDirectories.open(indexPath);
             DirectoryReader reader = DirectoryReader.open(reopened)) {
            TopDocs found = new IndexSearcher(reader).search(new TermQuery(new Term("id", "file:Foo.java")), 1);
            assertEquals(1, found.scoreDocs.length, "the document written before closing should still be there");
        }
    }

    @Test
    void aSecondWriterOnTheSameDirectoryFailsClearly(@TempDir Path tempDir) throws IOException {
        Path indexPath = tempDir.resolve("index");

        try (Directory dir1 = IndexDirectories.open(indexPath);
             IndexWriter firstWriter = new IndexWriter(dir1, new IndexWriterConfig())) {
            try (Directory dir2 = IndexDirectories.open(indexPath)) {
                assertThrows(LockObtainFailedException.class, () -> new IndexWriter(dir2, new IndexWriterConfig()),
                        "a second writer on the same directory should fail clearly, not silently corrupt the index");
            }
        }
    }

    @Test
    void openCreatesTheDirectoryIfItDoesNotExistYet(@TempDir Path tempDir) throws IOException {
        Path indexPath = tempDir.resolve("does/not/exist/yet");
        assertTrue(Files.notExists(indexPath));

        try (Directory dir = IndexDirectories.open(indexPath)) {
            assertTrue(Files.exists(indexPath));
        }
    }
}

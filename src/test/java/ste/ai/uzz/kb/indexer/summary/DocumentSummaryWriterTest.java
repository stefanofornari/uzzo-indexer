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
package ste.ai.uzz.kb.indexer.summary;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.KnnFloatVectorQuery;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;
import ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentSummaryWriterTest {

    @Test
    void addingSummaryToEligibleDocumentStoresAndEmbedsIt() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                writer.addDocument(fileDoc("file:Billing.java", "Billing.java"));

                DocumentSummaryWriter summaryWriter =
                        new DocumentSummaryWriter(writer, searcherOver(writer), text -> new float[]{3f, 4f});
                summaryWriter.addSummary("file:Billing.java", "handles invoice generation",
                        List.of("invoice", "billing"), List.of("generates PDFs"));
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                TopDocs byId = searcher.search(new TermQuery(new Term("id", "file:Billing.java")), 1);
                Document doc = searcher.storedFields().document(byId.scoreDocs[0].doc);
                assertEquals("handles invoice generation", doc.get("summary"));

                TopDocs byVector = searcher.search(new KnnFloatVectorQuery("embedding", new float[]{0.6f, 0.8f}, 1), 1);
                assertTrue(byVector.scoreDocs.length > 0 && byVector.scoreDocs[0].doc == byId.scoreDocs[0].doc,
                        "expected the embedding to be queryable and point at the same document");
            }
        }
    }

    @Test
    void addingSummaryToMethodLevelSymbolIsRejected() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                writer.addDocument(methodDoc("sym:Foo#run"));

                DocumentSummaryWriter summaryWriter =
                        new DocumentSummaryWriter(writer, searcherOver(writer), text -> new float[]{1f, 0f});

                assertThrows(IllegalArgumentException.class, () ->
                        summaryWriter.addSummary("sym:Foo#run", "runs it", List.of(), List.of()));
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                TopDocs found = searcher.search(new TermQuery(new Term("id", "sym:Foo#run")), 1);
                Document doc = searcher.storedFields().document(found.scoreDocs[0].doc);
                assertEquals(null, doc.get("summary"), "no summary should have been written");
            }
        }
    }

    @Test
    void addingSummaryPreservesExistingSearchableFields() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                Document classDoc = new Document();
                classDoc.add(new StringField("id", "sym:Foo", Field.Store.YES));
                classDoc.add(new StringField("type", "symbol", Field.Store.YES));
                classDoc.add(new StringField("kind", "class", Field.Store.YES));
                classDoc.add(new StringField("calls", "com.acme.Bar.baz", Field.Store.YES));
                writer.addDocument(classDoc);

                DocumentSummaryWriter summaryWriter =
                        new DocumentSummaryWriter(writer, searcherOver(writer), text -> new float[]{1f, 0f});
                summaryWriter.addSummary("sym:Foo", "a summary", List.of(), List.of());
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                // "calls" must still be exact-match queryable — proving AddSummary didn't
                // degrade it to stored-only while rewriting the document.
                TopDocs found = new IndexSearcher(reader)
                        .search(new TermQuery(new Term("calls", "com.acme.Bar.baz")), 1);
                assertEquals(1, found.scoreDocs.length);
            }
        }
    }

    @Test
    void addingASecondSummaryReplacesTheFirstRatherThanDuplicating() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                writer.addDocument(fileDoc("file:Billing.java", "Billing.java"));

                new DocumentSummaryWriter(writer, searcherOver(writer), text -> new float[]{1f, 0f})
                        .addSummary("file:Billing.java", "first version", List.of(), List.of());
                // a fresh searcher, as a real caller would re-acquire between calls
                new DocumentSummaryWriter(writer, searcherOver(writer), text -> new float[]{1f, 0f})
                        .addSummary("file:Billing.java", "second version", List.of(), List.of());
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                TopDocs found = searcher.search(new TermQuery(new Term("id", "file:Billing.java")), 10);
                assertEquals(1, found.scoreDocs.length, "should update in place, not duplicate");
                Document doc = searcher.storedFields().document(found.scoreDocs[0].doc);
                assertEquals("second version", doc.get("summary"));
            }
        }
    }

    @Test
    void keywordsAndResponsibilitiesAreStored() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                writer.addDocument(fileDoc("file:Billing.java", "Billing.java"));

                DocumentSummaryWriter summaryWriter =
                        new DocumentSummaryWriter(writer, searcherOver(writer), text -> new float[]{1f, 0f});
                summaryWriter.addSummary("file:Billing.java", "a summary",
                        List.of("invoice", "billing"), List.of("generates PDFs"));
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                TopDocs found = searcher.search(new TermQuery(new Term("id", "file:Billing.java")), 1);
                Document doc = searcher.storedFields().document(found.scoreDocs[0].doc);
                assertTrue(doc.get("keywords").contains("invoice"));
                assertTrue(doc.get("responsibilities").contains("generates PDFs"));
            }
        }
    }

    private static IndexSearcher searcherOver(IndexWriter writer) throws IOException {
        return new IndexSearcher(DirectoryReader.open(writer));
    }

    private static Document fileDoc(String id, String path) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new StringField("type", "file", Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        return doc;
    }

    private static Document methodDoc(String id) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new StringField("type", "symbol", Field.Store.YES));
        doc.add(new StringField("kind", "method", Field.Store.YES));
        return doc;
    }
}

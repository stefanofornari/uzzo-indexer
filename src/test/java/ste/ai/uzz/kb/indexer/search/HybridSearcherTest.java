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
package ste.ai.uzz.kb.indexer.search;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.KnnFloatVectorField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.VectorSimilarityFunction;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;
import ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers;
import ste.ai.uzz.kb.indexer.embedding.VectorMath;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class HybridSearcherTest {

    @Test
    void keywordQueryReturnsAMatchingHitWithIdPathAndScore() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            index(dir, writer -> writer.addDocument(symbolDoc("sym:A#run", "A.java", "invoiceProcessor")));

            List<SearchHit> hits = search(dir, "invoiceProcessor", 5, text -> new float[]{1f, 0f});

            SearchHit hit = hits.stream().filter(h -> h.id().equals("sym:A#run")).findFirst().orElseThrow();
            assertEquals("A.java", hit.path());
            assertTrue(hit.score() > 0f);
            // SearchHit has no field capable of carrying a document body at all —
            // "never returns bodies" is enforced by the type, not just by this assertion.
        }
    }

    @Test
    void conceptQueryWithNoSharedVocabularyStillFindsTheEmbeddedDocument() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            float[] docVector = VectorMath.normalize(new float[]{1f, 0f, 0f});
            index(dir, writer -> writer.addDocument(fileDocWithEmbedding(
                    "file:Billing.java", "Billing.java", "handles invoice generation and delivery", docVector)));

            // The query text shares zero words with the document, but our fake generator
            // maps it to (nearly) the same vector — simulating a real embedding model
            // recognizing they're conceptually related.
            List<SearchHit> hits = search(dir, "where do we charge customers", 5,
                    text -> new float[]{0.99f, 0.01f, 0f});

            assertTrue(hits.stream().anyMatch(h -> h.id().equals("file:Billing.java")),
                    "expected the conceptually related document to be found via the vector component");
        }
    }

    @Test
    void aDocumentMatchedByBothRankingsAppearsOnlyOnce() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            float[] vector = VectorMath.normalize(new float[]{1f, 0f});
            index(dir, writer -> writer.addDocument(fileDocWithEmbedding(
                    "file:Both.java", "Both.java", "invoice invoice invoice", vector)));

            List<SearchHit> hits = search(dir, "invoice", 5, text -> new float[]{1f, 0f});

            long occurrences = hits.stream().filter(h -> h.id().equals("file:Both.java")).count();
            assertEquals(1, occurrences, "a document ranked by both BM25 and KNN should be fused into one hit, not duplicated");
        }
    }

    @Test
    void searchWorksBeforeAnyDocumentHasAnEmbedding() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            index(dir, writer -> writer.addDocument(symbolDoc("sym:A#run", "A.java", "invoiceProcessor")));

            // No document in this index has ever had an "embedding" field written —
            // the realistic state before AddSummary has been called on anything.
            List<SearchHit> hits = assertDoesNotThrow(() -> search(dir, "invoiceProcessor", 5, text -> new float[]{1f, 0f}));

            assertTrue(hits.stream().anyMatch(h -> h.id().equals("sym:A#run")));
        }
    }

    @Test
    void resultsAreCappedAtTheRequestedLimit() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            index(dir, writer -> {
                for (int i = 0; i < 10; i++) {
                    writer.addDocument(symbolDoc("sym:A#run" + i, "A.java", "invoiceProcessor" + i));
                }
            });

            List<SearchHit> hits = search(dir, "invoiceProcessor", 3, text -> new float[]{1f, 0f});

            assertEquals(3, hits.size());
            Set<String> ids = hits.stream().map(SearchHit::id).collect(Collectors.toSet());
            assertEquals(3, ids.size(), "results should be distinct, not padded with repeats");
        }
    }

    private interface Indexing {
        void index(IndexWriter writer) throws IOException;
    }

    private static void index(Directory dir, Indexing indexing) throws IOException {
        IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
        try (IndexWriter writer = new IndexWriter(dir, config)) {
            indexing.index(writer);
        }
    }

    private static List<SearchHit> search(Directory dir, String query, int k,
                                           ste.ai.uzz.kb.indexer.embedding.EmbeddingGenerator generator) throws IOException {
        try (DirectoryReader reader = DirectoryReader.open(dir)) {
            IndexSearcher searcher = new IndexSearcher(reader);
            HybridSearcher hybrid = new HybridSearcher(searcher, IndexAnalyzers.perField(), generator);
            return hybrid.search(query, k);
        }
    }

    private static Document symbolDoc(String id, String path, String fqnText) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new StringField("type", "symbol", Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        doc.add(new TextField("fqnText", fqnText, Field.Store.YES));
        return doc;
    }

    private static Document fileDocWithEmbedding(String id, String path, String summary, float[] embedding) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new StringField("type", "file", Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        doc.add(new TextField("summary", summary, Field.Store.YES));
        doc.add(new KnnFloatVectorField("embedding", embedding, VectorSimilarityFunction.DOT_PRODUCT));
        return doc;
    }
}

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
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;
import ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class IndexFieldTypesTest {

    @Test
    void rebuildPreservesExactFieldQueryability() throws IOException {
        Document readBack = indexOneDocAndReadItBack(w -> {
            Document doc = new Document();
            doc.add(new StringField("calls", "com.acme.Foo.bar", Field.Store.YES));
            w.addDocument(doc);
        });

        Document rebuilt = IndexFieldTypes.rebuild(readBack);

        try (Directory freshDir = new ByteBuffersDirectory()) {
            try (IndexWriter freshWriter = new IndexWriter(freshDir, new IndexWriterConfig())) {
                freshWriter.addDocument(rebuilt);
            }
            try (DirectoryReader reader = DirectoryReader.open(freshDir)) {
                TopDocs found = new IndexSearcher(reader)
                        .search(new TermQuery(new Term("calls", "com.acme.Foo.bar")), 1);
                assertEquals(1, found.scoreDocs.length,
                        "exact field should still be queryable after rebuild, not degraded to stored-only");
            }
        }
    }

    @Test
    void rebuildPreservesAnalyzedFieldTokenization() throws Exception {
        Document readBack = indexOneDocAndReadItBack(w -> {
            Document doc = new Document();
            doc.add(new TextField("fqnText", "expireSession", Field.Store.YES));
            w.addDocument(doc);
        });

        Document rebuilt = IndexFieldTypes.rebuild(readBack);

        try (Directory freshDir = new ByteBuffersDirectory()) {
            try (IndexWriter freshWriter = new IndexWriter(freshDir, new IndexWriterConfig(IndexAnalyzers.perField()))) {
                freshWriter.addDocument(rebuilt);
            }
            try (DirectoryReader reader = DirectoryReader.open(freshDir)) {
                Query query = new QueryParser("fqnText", IndexAnalyzers.perField()).parse("session");
                TopDocs found = new IndexSearcher(reader).search(query, 1);
                assertEquals(1, found.scoreDocs.length,
                        "analyzed field should still tokenize sub-words after rebuild, not become exact-match only");
            }
        }
    }

    @Test
    void rebuildPreservesMultiValuedFields() throws IOException {
        Document readBack = indexOneDocAndReadItBack(w -> {
            Document doc = new Document();
            doc.add(new StringField("calls", "a", Field.Store.YES));
            doc.add(new StringField("calls", "b", Field.Store.YES));
            w.addDocument(doc);
        });

        Document rebuilt = IndexFieldTypes.rebuild(readBack);

        assertEquals(2, rebuilt.getValues("calls").length);
    }

    @Test
    void unknownFieldsAreSkippedRatherThanFailing() {
        Document document = new Document();
        document.add(new StoredField("mystery", "value"));

        Document rebuilt = assertDoesNotThrow(() -> IndexFieldTypes.rebuild(document));

        assertEquals(0, rebuilt.getFields().size());
    }

    private interface Indexing {
        void index(IndexWriter writer) throws IOException;
    }

    private static Document indexOneDocAndReadItBack(Indexing indexing) throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            try (IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig(IndexAnalyzers.perField()))) {
                indexing.index(writer);
            }
            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                return reader.storedFields().document(0);
            }
        }
    }
}

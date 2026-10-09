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

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;
import ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers;
import ste.ai.uzz.kb.indexer.search.HybridSearcher;
import ste.ai.uzz.kb.indexer.search.SearchHit;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchToolTest {

    @Test
    void delegatesToHybridSearcherAndReturnsItsHits() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                Document doc = new Document();
                doc.add(new StringField("id", "sym:A#run", Field.Store.YES));
                doc.add(new StringField("path", "A.java", Field.Store.YES));
                doc.add(new TextField("fqnText", "invoiceProcessor", Field.Store.YES));
                writer.addDocument(doc);
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                HybridSearcher hybrid = new HybridSearcher(searcher, IndexAnalyzers.perField(), text -> new float[]{1f, 0f});
                SearchTool tool = new SearchTool(hybrid);

                List<SearchHit> hits = tool.search("invoiceProcessor", 5);

                assertTrue(hits.stream().anyMatch(h -> h.id().equals("sym:A#run")));
            }
        }
    }

    @Test
    void passesMaxResultsThroughRatherThanIgnoringIt() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                for (int i = 0; i < 5; i++) {
                    Document doc = new Document();
                    doc.add(new StringField("id", "sym:A#run" + i, Field.Store.YES));
                    doc.add(new StringField("path", "A.java", Field.Store.YES));
                    doc.add(new TextField("fqnText", "invoiceProcessor" + i, Field.Store.YES));
                    writer.addDocument(doc);
                }
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                HybridSearcher hybrid = new HybridSearcher(searcher, IndexAnalyzers.perField(), text -> new float[]{1f, 0f});
                SearchTool tool = new SearchTool(hybrid);

                List<SearchHit> hits = tool.search("invoiceProcessor", 2);

                assertEquals(2, hits.size(), "a hard-coded result count would fail this with a different limit");
            }
        }
    }
}

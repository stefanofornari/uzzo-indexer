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
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;
import ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers;
import ste.ai.uzz.kb.indexer.summary.DocumentSummaryWriter;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AddSummaryToolTest {

    @Test
    void delegatesToDocumentSummaryWriter() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                Document doc = new Document();
                doc.add(new StringField("id", "file:Billing.java", Field.Store.YES));
                doc.add(new StringField("type", "file", Field.Store.YES));
                writer.addDocument(doc);

                DocumentSummaryWriter summaryWriter = new DocumentSummaryWriter(
                        writer, new IndexSearcher(DirectoryReader.open(writer)), text -> new float[]{1f, 0f});
                AddSummaryTool tool = new AddSummaryTool(summaryWriter);

                tool.addSummary("file:Billing.java", "handles invoices", List.of("invoice"), List.of("generates PDFs"));
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                TopDocs found = searcher.search(new TermQuery(new Term("id", "file:Billing.java")), 1);
                Document doc = searcher.storedFields().document(found.scoreDocs[0].doc);
                assertEquals("handles invoices", doc.get("summary"));
            }
        }
    }

    @Test
    void propagatesTheRejectionForMethodLevelSymbolsRatherThanSwallowingIt() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                Document doc = new Document();
                doc.add(new StringField("id", "sym:Foo#run", Field.Store.YES));
                doc.add(new StringField("type", "symbol", Field.Store.YES));
                doc.add(new StringField("kind", "method", Field.Store.YES));
                writer.addDocument(doc);

                DocumentSummaryWriter summaryWriter = new DocumentSummaryWriter(
                        writer, new IndexSearcher(DirectoryReader.open(writer)), text -> new float[]{1f, 0f});
                AddSummaryTool tool = new AddSummaryTool(summaryWriter);

                assertThrows(IllegalArgumentException.class, () ->
                        tool.addSummary("sym:Foo#run", "runs it", List.of(), List.of()));
            }
        }
    }
}

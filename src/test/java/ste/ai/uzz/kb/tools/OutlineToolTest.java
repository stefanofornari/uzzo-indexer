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
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;
import ste.ai.uzz.kb.indexer.outline.FileOutliner;
import ste.ai.uzz.kb.indexer.outline.OutlineEntry;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OutlineToolTest {

    @Test
    void delegatesToFileOutlinerAndReturnsItsEntries() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            try (IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig())) {
                Document doc = new Document();
                doc.add(new StringField("id", "sym:Foo#run", Field.Store.YES));
                doc.add(new StringField("type", "symbol", Field.Store.YES));
                doc.add(new StringField("kind", "method", Field.Store.YES));
                doc.add(new StringField("path", "Foo.java", Field.Store.YES));
                doc.add(new TextField("signature", "void run()", Field.Store.YES));
                doc.add(new TextField("doc", "Runs it.", Field.Store.YES));
                doc.add(new StoredField("startLine", 1));
                writer.addDocument(doc);
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                FileOutliner outliner = new FileOutliner(new IndexSearcher(reader));
                OutlineTool tool = new OutlineTool(outliner);

                List<OutlineEntry> entries = tool.outline("Foo.java");

                assertEquals(1, entries.size());
                assertEquals("Runs it.", entries.get(0).firstJavadocLine());
            }
        }
    }
}

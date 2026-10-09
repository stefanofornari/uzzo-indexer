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
import ste.ai.uzz.kb.indexer.neighbors.NeighborFinder;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NeighborsToolTest {

    @Test
    void parsesCalleesDirectionAndDelegates() throws IOException {
        NeighborsTool tool = toolWithAToB();

        assertEquals(List.of("com.acme.Foo.b"), tool.neighbors("sym:Foo#a", "callees"));
    }

    @Test
    void parsesCallersDirectionAndDelegates() throws IOException {
        NeighborsTool tool = toolWithAToB();

        assertEquals(List.of("sym:Foo#a"), tool.neighbors("sym:Foo#b", "callers"));
    }

    @Test
    void directionParsingIsCaseInsensitive() throws IOException {
        NeighborsTool tool = toolWithAToB();

        assertEquals(List.of("com.acme.Foo.b"), tool.neighbors("sym:Foo#a", "CALLEES"));
    }

    @Test
    void anUnrecognizedDirectionFailsClearlyRatherThanGuessing() throws IOException {
        NeighborsTool tool = toolWithAToB();

        assertThrows(IllegalArgumentException.class, () -> tool.neighbors("sym:Foo#a", "sideways"));
    }

    private NeighborsTool toolWithAToB() throws IOException {
        Directory dir = new ByteBuffersDirectory();
        try (IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig())) {
            writer.addDocument(symbolDoc("sym:Foo#a", "com.acme.Foo.a", "com.acme.Foo.b"));
            writer.addDocument(symbolDoc("sym:Foo#b", "com.acme.Foo.b"));
        }
        DirectoryReader reader = DirectoryReader.open(dir);
        return new NeighborsTool(new NeighborFinder(new IndexSearcher(reader)));
    }

    private static Document symbolDoc(String id, String fqn, String... calls) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new TextField("fqnText", fqn, Field.Store.YES));
        for (String call : calls) {
            doc.add(new StringField("calls", call, Field.Store.YES));
        }
        return doc;
    }
}

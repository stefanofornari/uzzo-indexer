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
package ste.ai.uzz.kb.indexer.neighbors;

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

import java.io.IOException;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NeighborFinderTest {

    @Test
    void calleesReturnsExactlyTheCallsList() throws IOException {
        try (Directory dir = index(w -> w.addDocument(
                symbolDoc("sym:Foo#run", "com.acme.Foo.run", "com.acme.Foo.step1", "com.acme.Foo.step2")))) {
            List<String> callees = finder(dir).neighbors("sym:Foo#run", Direction.CALLEES);

            assertEquals(Set.of("com.acme.Foo.step1", "com.acme.Foo.step2"), Set.copyOf(callees));
        }
    }

    @Test
    void callersFindsTheMethodThatCallsIt() throws IOException {
        try (Directory dir = index(w -> {
            w.addDocument(symbolDoc("sym:Foo#caller", "com.acme.Foo.caller", "com.acme.Foo.callee"));
            w.addDocument(symbolDoc("sym:Foo#callee", "com.acme.Foo.callee"));
        })) {
            List<String> callers = finder(dir).neighbors("sym:Foo#callee", Direction.CALLERS);

            assertTrue(callers.contains("sym:Foo#caller"));
        }
    }

    @Test
    void calleesOfAMethodWithNoCallsIsEmpty() throws IOException {
        try (Directory dir = index(w -> w.addDocument(symbolDoc("sym:Foo#leaf", "com.acme.Foo.leaf")))) {
            List<String> callees = finder(dir).neighbors("sym:Foo#leaf", Direction.CALLEES);

            assertEquals(List.of(), callees);
        }
    }

    @Test
    void callersOfAMethodNobodyCallsIsEmpty() throws IOException {
        try (Directory dir = index(w -> {
            w.addDocument(symbolDoc("sym:Foo#a", "com.acme.Foo.a", "com.acme.Foo.b"));
            w.addDocument(symbolDoc("sym:Foo#b", "com.acme.Foo.b"));
        })) {
            // nobody calls "a"
            List<String> callers = finder(dir).neighbors("sym:Foo#a", Direction.CALLERS);

            assertEquals(List.of(), callers);
        }
    }

    @Test
    void directionActuallyChangesTheResultForTheSameId() throws IOException {
        try (Directory dir = index(w -> {
            w.addDocument(symbolDoc("sym:Foo#a", "com.acme.Foo.a", "com.acme.Foo.b"));
            w.addDocument(symbolDoc("sym:Foo#b", "com.acme.Foo.b"));
        })) {
            NeighborFinder finder = finder(dir);

            List<String> callees = finder.neighbors("sym:Foo#a", Direction.CALLEES);
            List<String> callers = finder.neighbors("sym:Foo#a", Direction.CALLERS);

            assertEquals(List.of("com.acme.Foo.b"), callees);
            assertEquals(List.of(), callers, "a direction-blind implementation would fail this");
        }
    }

    private interface Indexing {
        void index(IndexWriter writer) throws IOException;
    }

    private static Directory index(Indexing indexing) throws IOException {
        Directory dir = new ByteBuffersDirectory();
        try (IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig())) {
            indexing.index(writer);
        }
        return dir;
    }

    private static NeighborFinder finder(Directory dir) throws IOException {
        DirectoryReader reader = DirectoryReader.open(dir);
        return new NeighborFinder(new IndexSearcher(reader));
    }

    private static Document symbolDoc(String id, String fqn, String... calls) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new StringField("type", "symbol", Field.Store.YES));
        doc.add(new TextField("fqnText", fqn, Field.Store.YES));
        for (String call : calls) {
            doc.add(new StringField("calls", call, Field.Store.YES));
        }
        return doc;
    }
}

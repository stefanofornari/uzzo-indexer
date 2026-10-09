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
package ste.ai.uzz.kb.indexer.analysis;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.queryparser.classic.ParseException;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IndexAnalyzersTest {

    private final Analyzer analyzer = IndexAnalyzers.perField();

    @Test
    void camelCaseMethodNameIsSearchableByItsParts() throws IOException, ParseException {
        try (Directory dir = index("name", "expireSession")) {
            assertEquals(1, count(dir, "name", "session expiry"));
            assertEquals(1, count(dir, "name", "expire"));
            assertEquals(1, count(dir, "name", "expireSession"));
        }
    }

    @Test
    void requirementKeywordsAreNotTreatedAsStopwords() throws IOException, ParseException {
        try (Directory dir = index("text", "the system SHALL log out inactive users")) {
            assertEquals(1, count(dir, "text", "shall log out"));
        }
    }

    @Test
    void negationInRequirementsIsPreserved() throws IOException, ParseException {
        try (Directory dir = index("text", "the system SHALL NOT log out inactive users")) {
            assertEquals(1, count(dir, "text", "not"));
        }
    }

    private Directory index(String field, String value) throws IOException {
        Directory dir = new ByteBuffersDirectory();
        try (IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig(analyzer))) {
            Document doc = new Document();
            doc.add(new TextField(field, value, Field.Store.YES));
            writer.addDocument(doc);
        }
        return dir;
    }

    private int count(Directory dir, String field, String query) throws IOException, ParseException {
        try (DirectoryReader reader = DirectoryReader.open(dir)) {
            return new IndexSearcher(reader).count(new QueryParser(field, analyzer).parse(query));
        }
    }
}

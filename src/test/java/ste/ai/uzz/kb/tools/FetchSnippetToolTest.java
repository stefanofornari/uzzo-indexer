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
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ste.ai.uzz.kb.indexer.snippet.Snippet;
import ste.ai.uzz.kb.indexer.snippet.SnippetFetcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FetchSnippetToolTest {

    @Test
    void delegatesToSnippetFetcherAndReturnsItsResult(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), "line1\nline2\nline3\n");

        try (Directory dir = new ByteBuffersDirectory()) {
            try (IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig())) {
                Document doc = new Document();
                doc.add(new StringField("id", "sym:Foo#run", Field.Store.YES));
                doc.add(new StringField("path", "Foo.java", Field.Store.YES));
                doc.add(new StoredField("startLine", 2));
                doc.add(new StoredField("endLine", 2));
                writer.addDocument(doc);
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                SnippetFetcher fetcher = new SnippetFetcher(new IndexSearcher(reader), repo, 10_000);
                FetchSnippetTool tool = new FetchSnippetTool(fetcher);

                Snippet snippet = tool.fetchSnippet("sym:Foo#run");

                assertEquals("line2", snippet.text());
                assertEquals(false, snippet.truncated());
            }
        }
    }
}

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
package ste.uzzo.kb.indexer.snippet;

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
import ste.uzzo.kb.indexer.analysis.IndexAnalyzers;
import ste.uzzo.kb.indexer.pipeline.RepositoryIndexer;
import ste.uzzo.kb.indexer.section.KbSectionSplitter;
import ste.uzzo.kb.indexer.symbol.SymbolExtractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnippetFetcherTest {

    private static final String FILE_CONTENT = """
            line1
            line2
            line3
            line4
            line5
            """;

    @Test
    void fetchByIdReturnsExactLineRange(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), FILE_CONTENT);

        try (Directory dir = index(w -> w.addDocument(symbolDoc("sym:Foo#run", "Foo.java", 2, 4)))) {
            Snippet snippet = fetcher(dir, repo, 10_000).fetchById("sym:Foo#run");

            assertEquals("line2\nline3\nline4", snippet.text());
            assertFalse(snippet.truncated());
        }
    }

    @Test
    void exceedingTheCapIsTruncatedAndMarked(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), FILE_CONTENT);

        try (Directory dir = index(w -> w.addDocument(symbolDoc("sym:Foo#run", "Foo.java", 1, 5)))) {
            // cap small enough to fit only the first line or two
            Snippet snippet = fetcher(dir, repo, 12).fetchById("sym:Foo#run");

            assertTrue(snippet.truncated(), "expected truncation to be reported");
            assertTrue(snippet.text().contains("truncated"),
                    "expected the returned text to clearly indicate truncation, not just silently stop");
        }
    }

    @Test
    void wellWithinTheCapIsNotTruncated(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), FILE_CONTENT);

        try (Directory dir = index(w -> w.addDocument(symbolDoc("sym:Foo#run", "Foo.java", 2, 3)))) {
            Snippet snippet = fetcher(dir, repo, 10_000).fetchById("sym:Foo#run");

            assertFalse(snippet.truncated(), "a naive always-truncate implementation would fail this");
            assertEquals("line2\nline3", snippet.text());
        }
    }

    @Test
    void fetchByExplicitPathAndRangeDoesNotRequireAnIndexedId(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), FILE_CONTENT);

        try (Directory dir = index(w -> {
        })) {
            Snippet snippet = fetcher(dir, repo, 10_000).fetchRange("Foo.java", 3, 4);

            assertEquals("line3\nline4", snippet.text());
        }
    }

    @Test
    void fetchingAnUnknownIdFailsRatherThanReturningEmptyText(@TempDir Path repo) throws IOException {
        try (Directory dir = index(w -> {
        })) {
            assertThrows(NoSuchElementException.class, () -> fetcher(dir, repo, 10_000).fetchById("sym:Nope#x"));
        }
    }

    @Test
    void fetchingAKbSectionReturnsOnlyThatSection(@TempDir Path repo) throws IOException {
        String first = "first text ".repeat(25);
        String second = "second text ".repeat(25);
        Files.createDirectories(repo.resolve("docs"));
        Files.writeString(repo.resolve("docs/guide.md"), "# First\n\n" + first + "\n\n# Second\n\n" + second + "\n");

        Directory dir = new ByteBuffersDirectory();
        IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig(IndexAnalyzers.perField()));
        try (RepositoryIndexer indexer = new RepositoryIndexer(writer, new SymbolExtractor(), new KbSectionSplitter())) {
            indexer.reindex(repo);
            IndexSearcher searcher = indexer.acquireSearcher();
            try {
                Snippet snippet = new SnippetFetcher(searcher, repo, 10_000).fetchById("kb:docs/guide.md#second");

                assertTrue(snippet.text().contains("second text"));
                assertFalse(snippet.text().contains("first text"), "the section must not include other sections");
            } finally {
                indexer.releaseSearcher(searcher);
            }
        }
    }

    @Test
    void fetchingAKbIdWithoutAnchorReturnsTheWholeFile(@TempDir Path repo) throws IOException {
        String first = "first text ".repeat(25);
        String second = "second text ".repeat(25);
        Files.createDirectories(repo.resolve("docs"));
        Files.writeString(repo.resolve("docs/guide.md"), "# First\n\n" + first + "\n\n# Second\n\n" + second + "\n");

        Directory dir = new ByteBuffersDirectory();
        IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig(IndexAnalyzers.perField()));
        try (RepositoryIndexer indexer = new RepositoryIndexer(writer, new SymbolExtractor(), new KbSectionSplitter())) {
            indexer.reindex(repo);
            IndexSearcher searcher = indexer.acquireSearcher();
            try {
                Snippet snippet = new SnippetFetcher(searcher, repo, 10_000).fetchById("kb:docs/guide.md");

                assertTrue(snippet.text().contains("first text"));
                assertTrue(snippet.text().contains("second text"));
            } finally {
                indexer.releaseSearcher(searcher);
            }
        }
    }

    @Test
    void fetchingAKbIdWithoutAnchorOfAnUnknownFileFails(@TempDir Path repo) throws IOException {
        try (Directory dir = index(w -> {
        })) {
            assertThrows(NoSuchElementException.class, () -> fetcher(dir, repo, 10_000).fetchById("kb:docs/none.md"));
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

    private static SnippetFetcher fetcher(Directory dir, Path repoRoot, int maxChars) throws IOException {
        DirectoryReader reader = DirectoryReader.open(dir);
        return new SnippetFetcher(new IndexSearcher(reader), repoRoot, maxChars);
    }

    private static Document symbolDoc(String id, String path, int startLine, int endLine) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        doc.add(new StoredField("startLine", startLine));
        doc.add(new StoredField("endLine", endLine));
        return doc;
    }
}

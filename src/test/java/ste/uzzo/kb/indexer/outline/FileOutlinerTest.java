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
package ste.uzzo.kb.indexer.outline;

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
import org.junit.jupiter.api.io.TempDir;
import ste.uzzo.kb.indexer.analysis.IndexAnalyzers;
import ste.uzzo.kb.indexer.pipeline.RepositoryIndexer;
import ste.uzzo.kb.indexer.section.KbSectionSplitter;
import ste.uzzo.kb.indexer.symbol.SymbolExtractor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileOutlinerTest {

    @Test
    void listsEverySymbolInSourceOrder() throws IOException {
        try (Directory dir = index(w -> {
            // added out of source order deliberately
            w.addDocument(symbolDoc("sym:Foo#b", "Foo.java", "method", "void b()", "", 20));
            w.addDocument(symbolDoc("sym:Foo", "Foo.java", "class", "class Foo", "", 1));
            w.addDocument(symbolDoc("sym:Foo#a", "Foo.java", "method", "void a()", "", 10));
        })) {
            List<OutlineEntry> outline = outliner(dir).outline("Foo.java");

            assertEquals(List.of("sym:Foo", "sym:Foo#a", "sym:Foo#b"),
                    outline.stream().map(OutlineEntry::id).toList());
        }
    }

    @Test
    void symbolWithNoJavadocHasAnEmptyDescription() throws IOException {
        try (Directory dir = index(w -> w.addDocument(symbolDoc("sym:Foo#a", "Foo.java", "method", "void a()", "", 1)))) {
            OutlineEntry entry = outliner(dir).outline("Foo.java").get(0);

            assertEquals("", entry.firstJavadocLine());
        }
    }

    @Test
    void onlyTheFirstJavadocLineIsIncluded() throws IOException {
        String javadoc = "Issues an invoice.\nHandles tax calculation and rounding.\nThrows on invalid input.";
        try (Directory dir = index(w -> w.addDocument(symbolDoc("sym:Foo#a", "Foo.java", "method", "void a()", javadoc, 1)))) {
            OutlineEntry entry = outliner(dir).outline("Foo.java").get(0);

            assertEquals("Issues an invoice.", entry.firstJavadocLine(),
                    "a naive implementation returning the whole javadoc would fail this");
        }
    }

    @Test
    void onlySymbolsFromTheRequestedFileAreIncluded() throws IOException {
        try (Directory dir = index(w -> {
            w.addDocument(symbolDoc("sym:Foo#a", "Foo.java", "method", "void a()", "", 1));
            w.addDocument(symbolDoc("sym:Bar#b", "Bar.java", "method", "void b()", "", 1));
        })) {
            List<OutlineEntry> outline = outliner(dir).outline("Foo.java");

            assertEquals(1, outline.size());
            assertEquals("sym:Foo#a", outline.get(0).id());
        }
    }

    @Test
    void nonSymbolDocumentsForTheSamePathAreExcluded() throws IOException {
        try (Directory dir = index(w -> {
            w.addDocument(symbolDoc("sym:Foo#a", "Foo.java", "method", "void a()", "", 1));
            Document fileDoc = new Document();
            fileDoc.add(new StringField("id", "file:Foo.java", Field.Store.YES));
            fileDoc.add(new StringField("type", "file", Field.Store.YES));
            fileDoc.add(new StringField("path", "Foo.java", Field.Store.YES));
            w.addDocument(fileDoc);
        })) {
            List<OutlineEntry> outline = outliner(dir).outline("Foo.java");

            assertTrue(outline.stream().noneMatch(e -> e.id().equals("file:Foo.java")));
        }
    }

    @Test
    void markdownFileListsTheWholeFileThenItsSectionsInSourceOrder(@TempDir Path repo) throws IOException {
        String intro = "intro text ".repeat(25);
        String usage = "usage text ".repeat(25);
        Files.createDirectories(repo.resolve("docs"));
        Files.writeString(repo.resolve("docs/guide.md"),
                "# Guide\n\n" + intro + "\n\n## Usage\n\n" + usage + "\n");

        List<OutlineEntry> outline = outlineOf(repo, "docs/guide.md");

        assertEquals(List.of("file:docs/guide.md", "kb:docs/guide.md#guide", "kb:docs/guide.md#guide/usage"),
                outline.stream().map(OutlineEntry::id).toList());
        assertEquals(List.of("file", "section", "section"), outline.stream().map(OutlineEntry::kind).toList());
        OutlineEntry usageSection = outline.get(2);
        assertEquals("Guide / Usage", usageSection.signature());
        assertEquals(usage.substring(0, FileOutliner.MAX_SECTION_LINE).strip() + "…", usageSection.firstJavadocLine(),
                "a long first line is cut");
        assertEquals(5, usageSection.startLine());
        assertEquals(7, usageSection.endLine());
    }

    @Test
    void sectionDescriptionIsTheFirstLineOfItsText(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("guide.md"), "# Guide\n\nShort first line.\n" + "more text ".repeat(25) + "\n");

        OutlineEntry section = outlineOf(repo, "guide.md").get(1);

        assertEquals("Short first line.", section.firstJavadocLine());
    }

    @Test
    void otherFileListsOnlyTheWholeFile(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("login.feature"), "Feature: Login\n\n  Scenario: ok\n");

        List<OutlineEntry> outline = outlineOf(repo, "login.feature");

        assertEquals(List.of("file:login.feature"), outline.stream().map(OutlineEntry::id).toList());
        assertEquals("file", outline.get(0).kind());
    }

    @Test
    void unknownFileHasAnEmptyOutline(@TempDir Path repo) throws IOException {
        assertTrue(outlineOf(repo, "none.md").isEmpty());
    }

    private static List<OutlineEntry> outlineOf(Path repo, String path) throws IOException {
        Directory dir = new ByteBuffersDirectory();
        IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig(IndexAnalyzers.perField()));
        try (RepositoryIndexer indexer = new RepositoryIndexer(writer, new SymbolExtractor(), new KbSectionSplitter())) {
            indexer.reindex(repo);
            IndexSearcher searcher = indexer.acquireSearcher();
            try {
                return new FileOutliner(searcher).outline(path);
            } finally {
                indexer.releaseSearcher(searcher);
            }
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

    private static FileOutliner outliner(Directory dir) throws IOException {
        DirectoryReader reader = DirectoryReader.open(dir);
        return new FileOutliner(new IndexSearcher(reader));
    }

    private static Document symbolDoc(String id, String path, String kind, String signature, String javadoc, int startLine) {
        Document doc = new Document();
        doc.add(new StringField("id", id, Field.Store.YES));
        doc.add(new StringField("type", "symbol", Field.Store.YES));
        doc.add(new StringField("kind", kind, Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        doc.add(new TextField("signature", signature, Field.Store.YES));
        doc.add(new TextField("doc", javadoc, Field.Store.YES));
        doc.add(new StoredField("startLine", startLine));
        return doc;
    }
}

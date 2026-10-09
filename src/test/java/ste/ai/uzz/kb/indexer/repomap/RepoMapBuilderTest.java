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
package ste.ai.uzz.kb.indexer.repomap;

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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepoMapBuilderTest {

    @Test
    void summarizedFileShowsItsSummaryLine() throws IOException {
        try (Directory dir = index(w -> w.addDocument(fileDoc("src/Billing.java", "handles invoices")))) {
            TreeNode root = builder(dir).build("");

            TreeNode billing = find(root, "Billing.java").orElseThrow();
            assertTrue(billing.summarized());
            assertEquals("handles invoices", billing.summaryLine());
        }
    }

    @Test
    void unsummarizedFileAppearsButIsMarkedUnsummarized() throws IOException {
        try (Directory dir = index(w -> w.addDocument(fileDoc("src/Foo.java", null)))) {
            TreeNode root = builder(dir).build("");

            TreeNode foo = find(root, "Foo.java").orElseThrow();
            assertFalse(foo.summarized());
            assertEquals("", foo.summaryLine());
        }
    }

    @Test
    void theTreeIsActuallyNestedByDirectoryNotAFlatList() throws IOException {
        try (Directory dir = index(w -> {
            w.addDocument(fileDoc("src/a/Foo.java", null));
            w.addDocument(fileDoc("src/b/Bar.java", null));
        })) {
            TreeNode root = builder(dir).build("");

            TreeNode src = find(root, "src").orElseThrow();
            assertTrue(find(src, "a").isPresent(), "a naive flat-list implementation would fail this");
            assertTrue(find(src, "b").isPresent());
            assertTrue(find(find(src, "a").orElseThrow(), "Foo.java").isPresent());
        }
    }

    @Test
    void scopingToADirectoryExcludesOthers() throws IOException {
        try (Directory dir = index(w -> {
            w.addDocument(fileDoc("src/Foo.java", null));
            w.addDocument(fileDoc("docs/readme.md", null));
        })) {
            TreeNode root = builder(dir).build("src");

            assertTrue(find(root, "Foo.java").isPresent());
            assertTrue(find(root, "docs").isEmpty(), "an implementation ignoring the scope would fail this");
        }
    }

    @Test
    void nonFileDocumentsDoNotBecomeTreeNodes() throws IOException {
        try (Directory dir = index(w -> {
            Document symbolDoc = new Document();
            symbolDoc.add(new StringField("id", "sym:Foo#run", Field.Store.YES));
            symbolDoc.add(new StringField("type", "symbol", Field.Store.YES));
            symbolDoc.add(new StringField("path", "src/Foo.java", Field.Store.YES));
            w.addDocument(symbolDoc);
        })) {
            TreeNode root = builder(dir).build("");

            assertTrue(find(root, "Foo.java").isEmpty(),
                    "only type=file documents should produce tree nodes, not symbols sharing the same path");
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

    private static RepoMapBuilder builder(Directory dir) throws IOException {
        DirectoryReader reader = DirectoryReader.open(dir);
        return new RepoMapBuilder(new IndexSearcher(reader));
    }

    private static Document fileDoc(String path, String summary) {
        Document doc = new Document();
        doc.add(new StringField("id", "file:" + path, Field.Store.YES));
        doc.add(new StringField("type", "file", Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        if (summary != null) {
            doc.add(new TextField("summary", summary, Field.Store.YES));
        }
        return doc;
    }

    private static Optional<TreeNode> find(TreeNode root, String name) {
        if (root.name().equals(name)) {
            return Optional.of(root);
        }
        for (TreeNode child : root.children()) {
            Optional<TreeNode> found = find(child, name);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }
}

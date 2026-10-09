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
import ste.ai.uzz.kb.indexer.repomap.RepoMapBuilder;
import ste.ai.uzz.kb.indexer.repomap.TreeNode;

import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepoMapToolTest {

    @Test
    void delegatesToRepoMapBuilderAndReturnsItsTree() throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            try (IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig())) {
                Document doc = new Document();
                doc.add(new StringField("id", "file:src/Billing.java", Field.Store.YES));
                doc.add(new StringField("type", "file", Field.Store.YES));
                doc.add(new StringField("path", "src/Billing.java", Field.Store.YES));
                doc.add(new TextField("summary", "handles invoices", Field.Store.YES));
                writer.addDocument(doc);
            }

            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                RepoMapTool tool = new RepoMapTool(new RepoMapBuilder(new IndexSearcher(reader)));

                TreeNode root = tool.repoMap("");

                Optional<TreeNode> billing = find(root, "Billing.java");
                assertTrue(billing.isPresent());
                assertEquals("handles invoices", billing.get().summaryLine());
            }
        }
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

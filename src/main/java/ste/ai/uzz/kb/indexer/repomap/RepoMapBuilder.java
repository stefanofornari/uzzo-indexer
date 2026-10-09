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
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds a nested directory/file tree from every indexed {@code type=file}
 * document's {@code path}, optionally scoped to one directory. Each file
 * node shows its {@code summary} field when present; a file with no summary
 * yet still appears, explicitly marked unsummarized — this never invents a
 * summary, and never requires full-corpus coverage to be usable.
 */
public final class RepoMapBuilder {

    private final IndexSearcher searcher;

    public RepoMapBuilder(IndexSearcher searcher) {
        this.searcher = searcher;
    }

    public TreeNode build(String directory) throws IOException {
        String prefix = normalize(directory);

        TopDocs found = searcher.search(new TermQuery(new Term("type", "file")), Integer.MAX_VALUE);
        StoredFields stored = searcher.storedFields();

        MutableNode root = new MutableNode("", false);
        for (ScoreDoc scoreDoc : found.scoreDocs) {
            Document doc = stored.document(scoreDoc.doc);
            String path = doc.get("path");
            if (!prefix.isEmpty() && !path.startsWith(prefix)) {
                continue;
            }
            insert(root, path.split("/"), 0, doc.get("summary"));
        }
        return root.toImmutable();
    }

    private static void insert(MutableNode node, String[] segments, int index, String summary) {
        String segment = segments[index];
        boolean isFile = index == segments.length - 1;
        MutableNode child = node.children.computeIfAbsent(segment, name -> new MutableNode(name, isFile));
        if (isFile) {
            child.summarized = summary != null && !summary.isBlank();
            child.summaryLine = child.summarized ? summary : "";
        } else {
            insert(child, segments, index + 1, summary);
        }
    }

    private static String normalize(String directory) {
        if (directory == null || directory.isBlank() || directory.equals(".")) {
            return "";
        }
        return directory.endsWith("/") ? directory : directory + "/";
    }

    private static final class MutableNode {
        final String name;
        final boolean isFile;
        boolean summarized;
        String summaryLine = "";
        final Map<String, MutableNode> children = new LinkedHashMap<>();

        MutableNode(String name, boolean isFile) {
            this.name = name;
            this.isFile = isFile;
        }

        TreeNode toImmutable() {
            List<TreeNode> kids = new ArrayList<>();
            for (MutableNode child : children.values()) {
                kids.add(child.toImmutable());
            }
            return new TreeNode(name, isFile, summarized, summaryLine, kids);
        }
    }
}

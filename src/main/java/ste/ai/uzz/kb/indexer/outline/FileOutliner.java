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
package ste.ai.uzz.kb.indexer.outline;

import org.apache.lucene.document.Document;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Returns a file's symbols — signature, kind, and first javadoc line — in
 * source order, without any method body text. Only {@code type=symbol}
 * documents for the requested path are included; a {@code file:} or
 * {@code spec:} document sharing the same path is not a symbol and is
 * excluded.
 */
public final class FileOutliner {

    private final IndexSearcher searcher;

    public FileOutliner(IndexSearcher searcher) {
        this.searcher = searcher;
    }

    public List<OutlineEntry> outline(String path) throws IOException {
        BooleanQuery query = new BooleanQuery.Builder()
                .add(new TermQuery(new Term("type", "symbol")), BooleanClause.Occur.MUST)
                .add(new TermQuery(new Term("path", path)), BooleanClause.Occur.MUST)
                .build();
        TopDocs topDocs = searcher.search(query, Integer.MAX_VALUE);
        StoredFields stored = searcher.storedFields();

        List<Ranked> ranked = new ArrayList<>();
        for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
            Document doc = stored.document(scoreDoc.doc);
            var startLineField = doc.getField("startLine");
            int startLine = startLineField != null ? startLineField.numericValue().intValue() : 0;
            ranked.add(new Ranked(startLine, toEntry(doc)));
        }
        ranked.sort(Comparator.comparingInt(Ranked::startLine));

        List<OutlineEntry> entries = new ArrayList<>();
        for (Ranked r : ranked) {
            entries.add(r.entry());
        }
        return entries;
    }

    private static OutlineEntry toEntry(Document doc) {
        return new OutlineEntry(doc.get("id"), doc.get("kind"), doc.get("signature"), firstLineOf(doc.get("doc")));
    }

    private static String firstLineOf(String javadoc) {
        if (javadoc == null || javadoc.isBlank()) {
            return "";
        }
        int newline = javadoc.indexOf('\n');
        return newline < 0 ? javadoc.strip() : javadoc.substring(0, newline).strip();
    }

    private record Ranked(int startLine, OutlineEntry entry) {
    }
}

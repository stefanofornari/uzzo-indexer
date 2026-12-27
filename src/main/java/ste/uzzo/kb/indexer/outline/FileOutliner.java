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
 * Returns the shape of a file, in source order and without any content. For
 * a code file: its symbols — signature, kind, and first javadoc line — and
 * not its {@code file:} document. For any other file: its {@code file:}
 * document, followed by its {@code kb:} heading sections (Markdown only) with
 * heading path, first text line and line range.
 */
public final class FileOutliner {

    /** The maximum length of the first text line of a section, beyond which it is cut with an ellipsis. */
    static final int MAX_SECTION_LINE = 120;

    private final IndexSearcher searcher;

    public FileOutliner(IndexSearcher searcher) {
        this.searcher = searcher;
    }

    /**
     * @return the symbols of a code file in source order; for any other indexed
     *         file its whole-file entry followed by its knowledge base sections
     *         (if any) in source order; empty if the file is not indexed
     */
    public List<OutlineEntry> outline(String path) throws IOException {
        List<OutlineEntry> symbols = byType(path, "symbol");
        if (!symbols.isEmpty()) {
            return symbols;
        }
        List<OutlineEntry> entries = new ArrayList<>(byType(path, "file"));
        if (!entries.isEmpty()) {
            entries.addAll(byType(path, "kb"));
        }
        return entries;
    }

    private List<OutlineEntry> byType(String path, String type) throws IOException {
        BooleanQuery query = new BooleanQuery.Builder()
                .add(new TermQuery(new Term("type", type)), BooleanClause.Occur.MUST)
                .add(new TermQuery(new Term("path", path)), BooleanClause.Occur.MUST)
                .build();
        TopDocs topDocs = searcher.search(query, Integer.MAX_VALUE);
        StoredFields stored = searcher.storedFields();

        List<OutlineEntry> entries = new ArrayList<>();
        for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
            entries.add(toEntry(stored.document(scoreDoc.doc), type));
        }
        entries.sort(Comparator.comparingInt(OutlineEntry::startLine));
        return entries;
    }

    private static OutlineEntry toEntry(Document doc, String type) {
        int startLine = lineOf(doc, "startLine");
        int endLine = lineOf(doc, "endLine");
        return switch (type) {
            case "file" -> new OutlineEntry(doc.get("id"), "file", "", "", 0, 0);
            case "kb" -> new OutlineEntry(doc.get("id"), "section", doc.get("headingPath"),
                    capped(firstLineOf(doc.get("text"))), startLine, endLine);
            default -> new OutlineEntry(doc.get("id"), doc.get("kind"), doc.get("signature"),
                    firstLineOf(doc.get("doc")), startLine, endLine);
        };
    }

    private static String capped(String line) {
        return line.length() <= MAX_SECTION_LINE ? line : line.substring(0, MAX_SECTION_LINE).strip() + "…";
    }

    private static int lineOf(Document doc, String field) {
        var value = doc.getField(field);
        return value != null ? value.numericValue().intValue() : 0;
    }

    private static String firstLineOf(String javadoc) {
        if (javadoc == null || javadoc.isBlank()) {
            return "";
        }
        return javadoc.strip().lines().findFirst().orElse("").strip();
    }

}

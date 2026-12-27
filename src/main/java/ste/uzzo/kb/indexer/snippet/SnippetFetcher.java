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
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Fetches exact source text for an indexed document's id, or for an explicit
 * path and line range, capped to a maximum character count. Always reads
 * from disk — no document's body is stored in the index itself (a
 * deliberate choice since US-000002, so the index can never serve stale
 * source alongside fresh metadata).
 */
public final class SnippetFetcher {

    private final IndexSearcher searcher;
    private final Path repoRoot;
    private final int maxChars;

    public SnippetFetcher(IndexSearcher searcher, Path repoRoot, int maxChars) {
        this.searcher = searcher;
        this.repoRoot = repoRoot;
        this.maxChars = maxChars;
    }

    public Snippet fetchById(String id) throws IOException {
        TopDocs found = searcher.search(new TermQuery(new Term("id", id)), 1);
        if (found.scoreDocs.length == 0 && id.startsWith("kb:") && !id.contains("#")) {
            // A kb id without a section anchor means the whole document
            found = searcher.search(new TermQuery(new Term("id", "file:" + id.substring(3))), 1);
        }
        if (found.scoreDocs.length == 0) {
            throw new NoSuchElementException("no document with id " + id);
        }
        Document doc = searcher.storedFields().document(found.scoreDocs[0].doc);
        String path = doc.get("path");

        var startField = doc.getField("startLine");
        var endField = doc.getField("endLine");
        if (startField == null || endField == null) {
            // No line range stored for this document type (e.g. a "file:" document) —
            // fetch the whole file rather than guessing at a range.
            long lineCount = Files.lines(repoRoot.resolve(path)).count();
            return fetchRange(path, 1, (int) lineCount);
        }
        return fetchRange(path, startField.numericValue().intValue(), endField.numericValue().intValue());
    }

    public Snippet fetchRange(String path, int startLine, int endLine) throws IOException {
        List<String> lines = Files.readAllLines(repoRoot.resolve(path));
        int from = Math.max(1, startLine);
        int to = Math.min(lines.size(), endLine);

        StringBuilder text = new StringBuilder();
        boolean truncated = false;
        for (int lineNumber = from; lineNumber <= to; lineNumber++) {
            String line = lines.get(lineNumber - 1);
            int addedLength = line.length() + (text.isEmpty() ? 0 : 1);
            if (text.length() + addedLength > maxChars) {
                truncated = true;
                break;
            }
            if (!text.isEmpty()) {
                text.append('\n');
            }
            text.append(line);
        }
        if (truncated) {
            text.append("\n... [truncated]");
        }
        return new Snippet(text.toString(), truncated);
    }
}

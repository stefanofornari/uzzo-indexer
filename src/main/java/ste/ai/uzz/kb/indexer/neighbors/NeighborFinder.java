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
package ste.ai.uzz.kb.indexer.neighbors;

import org.apache.lucene.document.Document;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Traces call edges from a method symbol in either direction. "Callees"
 * reads the target's own stored {@code calls} field directly; "callers"
 * is a reverse-index query for which other method's {@code calls} field
 * contains this method's fqn. Only as complete as what {@code SymbolExtractor}
 * resolved — same same-file-only limits as US-000009.
 */
public final class NeighborFinder {

    private final IndexSearcher searcher;

    public NeighborFinder(IndexSearcher searcher) {
        this.searcher = searcher;
    }

    public List<String> neighbors(String id, Direction direction) throws IOException {
        return direction == Direction.CALLEES ? callees(id) : callers(id);
    }

    private List<String> callees(String id) throws IOException {
        Document doc = findById(id);
        return Arrays.asList(doc.getValues("calls"));
    }

    private List<String> callers(String id) throws IOException {
        String fqn = findById(id).get("fqnText");
        TopDocs found = searcher.search(new TermQuery(new Term("calls", fqn)), Integer.MAX_VALUE);
        List<String> callerIds = new ArrayList<>();
        var stored = searcher.storedFields();
        for (var scoreDoc : found.scoreDocs) {
            callerIds.add(stored.document(scoreDoc.doc).get("id"));
        }
        return callerIds;
    }

    private Document findById(String id) throws IOException {
        TopDocs found = searcher.search(new TermQuery(new Term("id", id)), 1);
        if (found.scoreDocs.length == 0) {
            throw new NoSuchElementException("no document with id " + id);
        }
        return searcher.storedFields().document(found.scoreDocs[0].doc);
    }
}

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
package ste.ai.uzz.kb.indexer.summary;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import ste.ai.uzz.kb.indexer.embedding.DocumentEmbedder;
import ste.ai.uzz.kb.indexer.embedding.EmbeddingGenerator;
import ste.ai.uzz.kb.indexer.pipeline.IndexFieldTypes;

import java.io.IOException;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Attaches an LLM-supplied summary (plus keywords and responsibilities) to
 * an already-indexed document, then runs it through {@link DocumentEmbedder}
 * before rewriting it — keyed on its existing stable id, so this updates the
 * document in place rather than duplicating it.
 *
 * <p>Unlike {@link DocumentEmbedder}, which only ever runs on a document
 * before its first write, this rewrites a document that's already committed
 * to the index. Reading it back loses its original field types, so the
 * document is reconstructed through {@link IndexFieldTypes} before anything
 * is added — skipping that step would silently degrade every other
 * searchable field on the document.
 */
public final class DocumentSummaryWriter {

    private final IndexWriter writer;
    private final IndexSearcher searcher;
    private final DocumentEmbedder embedder;

    public DocumentSummaryWriter(IndexWriter writer, IndexSearcher searcher, EmbeddingGenerator embeddingGenerator) {
        this.writer = writer;
        this.searcher = searcher;
        this.embedder = new DocumentEmbedder(embeddingGenerator);
    }

    public void addSummary(String id, String summary, List<String> keywords, List<String> responsibilities)
            throws IOException {
        TopDocs found = searcher.search(new TermQuery(new Term("id", id)), 1);
        if (found.scoreDocs.length == 0) {
            throw new NoSuchElementException("no document with id " + id);
        }
        Document original = searcher.storedFields().document(found.scoreDocs[0].doc);
        if (!DocumentEmbedder.isEligible(original)) {
            throw new IllegalArgumentException(
                    "cannot add a summary to a method/constructor-level symbol: " + id);
        }

        Document rebuilt = IndexFieldTypes.rebuild(original);
        rebuilt.removeFields("summary");
        rebuilt.removeFields("keywords");
        rebuilt.removeFields("responsibilities");
        rebuilt.add(new TextField("summary", summary, Field.Store.YES));
        if (!keywords.isEmpty()) {
            rebuilt.add(new TextField("keywords", String.join(", ", keywords), Field.Store.YES));
        }
        if (!responsibilities.isEmpty()) {
            rebuilt.add(new TextField("responsibilities", String.join("; ", responsibilities), Field.Store.YES));
        }

        writer.updateDocument(new Term("id", id), embedder.embed(rebuilt));
    }
}

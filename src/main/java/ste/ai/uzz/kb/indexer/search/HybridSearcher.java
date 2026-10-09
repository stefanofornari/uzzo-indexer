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
package ste.ai.uzz.kb.indexer.search;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.queryparser.classic.MultiFieldQueryParser;
import org.apache.lucene.queryparser.classic.ParseException;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.KnnFloatVectorQuery;
import org.apache.lucene.search.MatchNoDocsQuery;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import ste.ai.uzz.kb.indexer.embedding.EmbeddingGenerator;
import ste.ai.uzz.kb.indexer.embedding.VectorMath;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ranks documents by merging a keyword search (BM25, across the index's
 * text-bearing fields) with a concept search (KNN over the "embedding"
 * field), so a query finds relevant documents whether or not it shares
 * vocabulary with them. The two ranked lists are merged with reciprocal
 * rank fusion (RRF): {@code score = Σ 1 / (k + rank)} across whichever
 * list(s) a document appears in, with the conventional {@code k = 60}.
 *
 * <p>Never returns stored body/text field content — only identifying
 * metadata and a fused score (see {@link SearchHit}).
 */
public final class HybridSearcher {

    private static final int RRF_K = 60;
    private static final String[] KEYWORD_FIELDS = {"fqnText", "signature", "headingPath", "text", "summary"};

    private final IndexSearcher searcher;
    private final Analyzer analyzer;
    private final EmbeddingGenerator embeddingGenerator;

    public HybridSearcher(IndexSearcher searcher, Analyzer analyzer, EmbeddingGenerator embeddingGenerator) {
        this.searcher = searcher;
        this.analyzer = analyzer;
        this.embeddingGenerator = embeddingGenerator;
    }

    public List<SearchHit> search(String queryText, int k) throws IOException {
        Map<String, Integer> keywordRanks = rank(keywordQuery(queryText), k);
        Map<String, Integer> conceptRanks = rank(conceptQuery(queryText, k), k);

        Map<String, Double> fused = new LinkedHashMap<>();
        keywordRanks.forEach((id, rank) -> fused.merge(id, 1.0 / (RRF_K + rank), Double::sum));
        conceptRanks.forEach((id, rank) -> fused.merge(id, 1.0 / (RRF_K + rank), Double::sum));

        List<Map.Entry<String, Double>> ranked = new ArrayList<>(fused.entrySet());
        ranked.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        List<SearchHit> hits = new ArrayList<>();
        for (Map.Entry<String, Double> entry : ranked.subList(0, Math.min(k, ranked.size()))) {
            hits.add(toHit(entry.getKey(), entry.getValue().floatValue()));
        }
        return hits;
    }

    private Query keywordQuery(String queryText) {
        try {
            return new MultiFieldQueryParser(KEYWORD_FIELDS, analyzer).parse(queryText);
        } catch (ParseException e) {
            // Not every string a caller passes is valid Lucene query syntax (unbalanced
            // quotes, stray colons, etc.) — treat it as "no keyword matches" rather than
            // failing the whole hybrid search; the concept half can still find something.
            return new MatchNoDocsQuery();
        }
    }

    private Query conceptQuery(String queryText, int k) {
        float[] vector = VectorMath.normalize(embeddingGenerator.embed(queryText));
        return new KnnFloatVectorQuery("embedding", vector, k);
    }

    private Map<String, Integer> rank(Query query, int k) throws IOException {
        TopDocs topDocs = searcher.search(query, k);
        StoredFields stored = searcher.storedFields();
        Map<String, Integer> ranks = new LinkedHashMap<>();
        int rank = 1;
        for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
            ranks.put(stored.document(scoreDoc.doc).get("id"), rank++);
        }
        return ranks;
    }

    private SearchHit toHit(String id, float score) {
        try {
            TopDocs found = searcher.search(new TermQuery(new Term("id", id)), 1);
            if (found.scoreDocs.length == 0) {
                return new SearchHit(id, null, null, null, score);
            }
            Document doc = searcher.storedFields().document(found.scoreDocs[0].doc);
            return new SearchHit(id, doc.get("path"), doc.get("fqnText"), doc.get("headingPath"), score);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

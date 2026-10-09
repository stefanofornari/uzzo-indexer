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
package ste.ai.uzz.kb.indexer.similarity;

import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.search.similarities.Similarity;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndexSimilaritiesTest {

    @Test
    void largeClassIsNotPenalizedRelativeToSmallOne() throws IOException {
        String shortBody = "invoice " + "filler ".repeat(3);
        String longBody = "invoice " + "filler ".repeat(30);

        float defaultRatio = scoreRatio(shortBody, longBody, new BM25Similarity());
        float tunedRatio = scoreRatio(shortBody, longBody, IndexSimilarities.perField());

        assertTrue(defaultRatio < 0.75f,
                "sanity check: default BM25 should meaningfully penalize the longer document (ratio=" + defaultRatio + ")");
        assertTrue(tunedRatio > defaultRatio,
                "the tuned similarity should shrink the length penalty vs default BM25 "
                        + "(default=" + defaultRatio + ", tuned=" + tunedRatio + ")");
        assertTrue(tunedRatio > 0.65f,
                "the long document's score should not be disproportionately reduced (ratio=" + tunedRatio + ")");
    }

    @Test
    void queryTimeSimilarityMatchesIndexTimeSimilarity() throws IOException {
        // Needs at least two documents of different length: with only one document,
        // avgdl equals its own length, so b has no effect regardless of its value —
        // the difference this test checks for could never appear with a single doc.
        try (Directory dir = indexTwoDocumentsOfDifferentLength()) {
            float scoreA = scoreFor(dir, IndexSimilarities.perField());
            float scoreB = scoreFor(dir, IndexSimilarities.perField());
            assertEquals(scoreA, scoreB, 1e-6f,
                    "the same similarity configuration should always produce the same score");

            float scoreWithDefault = scoreFor(dir, new BM25Similarity());
            assertNotEquals(scoreA, scoreWithDefault,
                    "a searcher using a different similarity than the index was built with scores differently — "
                            + "which is why the same PerFieldSimilarityWrapper must be set on the IndexSearcher too");
        }
    }

    private float scoreRatio(String shortBody, String longBody, Similarity similarity) throws IOException {
        try (Directory dir = new ByteBuffersDirectory()) {
            IndexWriterConfig config = new IndexWriterConfig(new StandardAnalyzer());
            config.setSimilarity(similarity);
            try (IndexWriter writer = new IndexWriter(dir, config)) {
                writer.addDocument(bodyDoc(shortBody));
                writer.addDocument(bodyDoc(longBody));
            }
            try (DirectoryReader reader = DirectoryReader.open(dir)) {
                IndexSearcher searcher = new IndexSearcher(reader);
                searcher.setSimilarity(similarity);
                TopDocs topDocs = searcher.search(new TermQuery(new Term("body", "invoice")), 2);
                float shortScore = 0f;
                float longScore = 0f;
                for (ScoreDoc sd : topDocs.scoreDocs) {
                    if (sd.doc == 0) {
                        shortScore = sd.score;
                    } else {
                        longScore = sd.score;
                    }
                }
                return longScore / shortScore;
            }
        }
    }

    private float scoreFor(Directory dir, Similarity similarity) throws IOException {
        try (DirectoryReader reader = DirectoryReader.open(dir)) {
            IndexSearcher searcher = new IndexSearcher(reader);
            searcher.setSimilarity(similarity);
            TopDocs topDocs = searcher.search(new TermQuery(new Term("body", "invoice")), 2);
            for (ScoreDoc sd : topDocs.scoreDocs) {
                if (sd.doc == 0) {
                    return sd.score;
                }
            }
            throw new AssertionError("expected doc 0 to match");
        }
    }

    private Directory indexTwoDocumentsOfDifferentLength() throws IOException {
        Directory dir = new ByteBuffersDirectory();
        IndexWriterConfig config = new IndexWriterConfig(new StandardAnalyzer());
        config.setSimilarity(IndexSimilarities.perField());
        try (IndexWriter writer = new IndexWriter(dir, config)) {
            writer.addDocument(bodyDoc("invoice processing service"));
            writer.addDocument(bodyDoc("invoice " + "filler ".repeat(30)));
        }
        return dir;
    }

    private static Document bodyDoc(String body) {
        Document doc = new Document();
        doc.add(new TextField("body", body, Field.Store.NO));
        return doc;
    }
}

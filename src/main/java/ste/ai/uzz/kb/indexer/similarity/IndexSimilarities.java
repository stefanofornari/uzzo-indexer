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

import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.search.similarities.PerFieldSimilarityWrapper;
import org.apache.lucene.search.similarities.Similarity;

import java.util.Set;

/**
 * Field-to-similarity routing for the index: identifier/code fields use a
 * low-{@code b} BM25 so a large, important class isn't buried below smaller,
 * less relevant matches purely because of its length; everything else uses
 * default BM25.
 *
 * <p>The same instance (or an equivalent one) must be set on the
 * {@link org.apache.lucene.search.IndexSearcher} at query time as was used
 * on the {@link org.apache.lucene.index.IndexWriterConfig} at index time —
 * a mismatch produces inconsistent scores rather than an error.
 *
 * <p>Uses the same field set as {@code IndexAnalyzers}' code fields, so the
 * two stay in sync without a second field list to maintain.
 */
public final class IndexSimilarities {

    private static final Set<String> CODE_FIELDS = Set.of("name", "fqnText", "signature", "body", "pathText");

    private IndexSimilarities() {
    }

    public static PerFieldSimilarityWrapper perField() {
        Similarity code = new BM25Similarity(1.2f, 0.3f); // low b: length matters less
        Similarity prose = new BM25Similarity();
        return new PerFieldSimilarityWrapper() {
            @Override
            public Similarity get(String field) {
                return CODE_FIELDS.contains(field) ? code : prose;
            }
        };
    }
}

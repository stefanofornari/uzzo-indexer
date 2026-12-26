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
package ste.uzzo.kb.indexer.embedding;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.KnnFloatVectorField;
import org.apache.lucene.index.IndexableField;
import org.apache.lucene.index.VectorSimilarityFunction;

/**
 * Adds a unit-normalized "embedding" vector field to a document, computed
 * from its "summary" text.
 */
public final class DocumentEmbedder {

    private final EmbeddingGenerator generator;

    public DocumentEmbedder(EmbeddingGenerator generator) {
        this.generator = generator;
    }

    public Document embed(Document document) {
        if (!isEligible(document)) {
            return document;
        }
        String summary = document.get("summary");
        if (summary == null || summary.isBlank()) {
            return document;
        }
        float[] unit = VectorMath.normalize(generator.embed(summary));

        Document copy = new Document();
        for (IndexableField field : document.getFields()) {
            copy.add(field);
        }
        copy.add(new KnnFloatVectorField("embedding", unit, VectorSimilarityFunction.DOT_PRODUCT));
        return copy;
    }

    /**
     * Whether a document is allowed to carry an embedding at all — false for
     * method/constructor-level symbols, true otherwise. Exposed publicly so
     * other code (e.g. {@code DocumentSummaryWriter}) enforces exactly this rule rather
     * than a second copy of it that could drift out of sync.
     */
    public static boolean isEligible(Document document) {
        if (!"symbol".equals(document.get("type"))) {
            return true;
        }
        String kind = document.get("kind");
        return !"method".equals(kind) && !"constructor".equals(kind);
    }
}

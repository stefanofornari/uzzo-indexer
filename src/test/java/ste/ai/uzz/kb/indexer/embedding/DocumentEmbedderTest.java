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
package ste.ai.uzz.kb.indexer.embedding;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.KnnFloatVectorField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.Field;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class DocumentEmbedderTest {

    @Test
    void fileSummaryProducesAUnitNormalizedEmbedding() {
        Document file = new Document();
        file.add(new StringField("type", "file", Field.Store.YES));
        file.add(new StringField("summary", "handles invoice generation and delivery", Field.Store.YES));

        DocumentEmbedder embedder = new DocumentEmbedder(text -> new float[]{3f, 4f});
        Document embedded = embedder.embed(file);

        KnnFloatVectorField embedding = (KnnFloatVectorField) embedded.getField("embedding");
        assertNotNull(embedding, "expected an embedding field on a file document with a summary");
        assertArrayEquals(new float[]{0.6f, 0.8f}, embedding.vectorValue(), 1e-6f);
    }

    @Test
    void methodLevelSymbolIsNotEmbedded() {
        Document method = new Document();
        method.add(new StringField("type", "symbol", Field.Store.YES));
        method.add(new StringField("kind", "method", Field.Store.YES));
        method.add(new StringField("summary", "issues an invoice", Field.Store.YES));

        DocumentEmbedder embedder = new DocumentEmbedder(text -> new float[]{1f, 0f});
        Document embedded = embedder.embed(method);

        assertNull(embedded.getField("embedding"),
                "a method-level symbol should never get an embedding, to avoid one LLM call per method");
    }

    @Test
    void classLevelSymbolIsEmbedded() {
        Document clazz = new Document();
        clazz.add(new StringField("type", "symbol", Field.Store.YES));
        clazz.add(new StringField("kind", "class", Field.Store.YES));
        clazz.add(new StringField("summary", "handles invoice generation", Field.Store.YES));

        DocumentEmbedder embedder = new DocumentEmbedder(text -> new float[]{1f, 0f});
        Document embedded = embedder.embed(clazz);

        assertNotNull(embedded.getField("embedding"),
                "a class-level symbol should be embedded — only method/constructor symbols are excluded");
    }

    @Test
    void specSectionIsEmbedded() {
        Document spec = new Document();
        spec.add(new StringField("type", "spec", Field.Store.YES));
        spec.add(new StringField("summary", "describes the late-fee policy", Field.Store.YES));

        DocumentEmbedder embedder = new DocumentEmbedder(text -> new float[]{1f, 0f});
        Document embedded = embedder.embed(spec);

        assertNotNull(embedded.getField("embedding"), "a spec section should be embedded");
    }

    @Test
    void documentWithoutASummaryIsLeftUnchanged() {
        Document file = new Document();
        file.add(new StringField("type", "file", Field.Store.YES));

        DocumentEmbedder embedder = new DocumentEmbedder(text -> {
            throw new AssertionError("the generator should never be called without a summary to embed");
        });
        Document embedded = embedder.embed(file);

        assertNull(embedded.getField("embedding"));
    }
}

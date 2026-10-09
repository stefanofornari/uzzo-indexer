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

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LangChain4jEmbeddingGeneratorTest {

    @Test
    void delegatesTextToTheModelAndReturnsItsVectorUnchanged() {
        RecordingEmbeddingModel model = new RecordingEmbeddingModel(new float[]{0.1f, 0.2f, 0.3f});
        LangChain4jEmbeddingGenerator generator = new LangChain4jEmbeddingGenerator(model);

        float[] result = generator.embed("handles invoice generation");

        assertEquals(1, model.receivedTexts.size());
        assertEquals("handles invoice generation", model.receivedTexts.get(0));
        assertArrayEquals(new float[]{0.1f, 0.2f, 0.3f}, result);
    }

    @Test
    void doesNotNormalizeItself() {
        // Normalization is VectorMath/DocumentEmbedder's job, applied once, downstream —
        // this adapter should hand back exactly what the model produced, not a second
        // opinion on it, so the two responsibilities don't silently overlap or conflict.
        RecordingEmbeddingModel model = new RecordingEmbeddingModel(new float[]{3f, 4f});
        LangChain4jEmbeddingGenerator generator = new LangChain4jEmbeddingGenerator(model);

        float[] result = generator.embed("some text");

        assertArrayEquals(new float[]{3f, 4f}, result, "expected the raw, non-unit vector to pass through unchanged");
    }

    private static final class RecordingEmbeddingModel implements EmbeddingModel {
        final List<String> receivedTexts = new ArrayList<>();
        private final float[] toReturn;

        RecordingEmbeddingModel(float[] toReturn) {
            this.toReturn = toReturn;
        }

        @Override
        public Response<Embedding> embed(String text) {
            receivedTexts.add(text);
            return new Response<>(new Embedding(toReturn));
        }
    }
}

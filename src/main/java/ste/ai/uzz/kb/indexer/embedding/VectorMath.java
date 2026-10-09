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

/**
 * Vector normalization for embeddings. Kept separate from
 * {@link DocumentEmbedder} since it's a pure, independently useful function.
 */
public final class VectorMath {

    private VectorMath() {
    }

    /** Returns a new unit-length (L2 norm 1) copy of {@code vector}. */
    public static float[] normalize(float[] vector) {
        double sumSquares = 0;
        for (float component : vector) {
            sumSquares += (double) component * component;
        }
        float norm = (float) Math.sqrt(sumSquares);
        if (norm == 0f) {
            return vector.clone();
        }
        float[] result = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            result[i] = vector[i] / norm;
        }
        return result;
    }
}

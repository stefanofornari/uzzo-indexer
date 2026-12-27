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

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2q.AllMiniLmL6V2QuantizedEmbeddingModel;

/**
 * {@link EmbeddingGenerator} backed by LangChain4j's in-process, quantized
 * all-MiniLM-L6-v2 model — no network call, no external process; the model
 * runs inside this JVM via ONNX Runtime.
 *
 * <p>Requires {@code dev.langchain4j:langchain4j-embeddings-all-minilm-l6-v2-q}
 * on the classpath (see pom.xml). Produces 384-dimensional vectors. The model
 * itself recommends embedding text of no more than ~256 tokens — well within
 * what a short file/kb section/class summary needs, but worth knowing if this is
 * ever pointed at something longer.
 *
 * <p><b>Not verified against the real dependency.</b> This class was written
 * against LangChain4j's published API documentation and compiled locally
 * only against hand-written stub classes matching that documented shape —
 * this sandbox has no path to Maven Central, where this artifact is
 * published, and no alternate mirror (apt, GitHub release jars) carries it.
 * Run the test suite with the real dependency on the classpath before
 * trusting this in production.
 */
public final class LangChain4jEmbeddingGenerator implements EmbeddingGenerator {

    private final EmbeddingModel model;

    /** Production use: loads the bundled ONNX model. */
    public LangChain4jEmbeddingGenerator() {
        this(new AllMiniLmL6V2QuantizedEmbeddingModel());
    }

    /** For tests: inject a fake {@link EmbeddingModel} instead of loading the real one. */
    public LangChain4jEmbeddingGenerator(EmbeddingModel model) {
        this.model = model;
    }

    @Override
    public float[] embed(String text) {
        Embedding embedding = model.embed(text).content();
        return embedding.vector();
    }
}

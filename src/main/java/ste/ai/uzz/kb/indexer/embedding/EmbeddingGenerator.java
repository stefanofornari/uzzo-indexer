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
 * Produces a raw (not necessarily unit-length) embedding vector for a piece
 * of text. Deliberately not implemented here — same reasoning as
 * {@code SummaryGenerator} in US-000005: no real provider is wired up, so
 * tests and callers depend on this interface, not an SDK.
 */
@FunctionalInterface
public interface EmbeddingGenerator {

    float[] embed(String text);
}

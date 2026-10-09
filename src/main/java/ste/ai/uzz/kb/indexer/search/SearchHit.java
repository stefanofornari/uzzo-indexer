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

/**
 * One ranked search result. Deliberately carries no body/text field —
 * "never returns full document bodies" is enforced by this type having
 * nowhere to put one, not merely by a runtime check.
 *
 * @param id          the document's stable id
 * @param path        the document's file path
 * @param fqn         the symbol's fully qualified name, or null if not a symbol
 * @param headingPath the spec section's heading path, or null if not a spec section
 * @param score       the fused ranking score (higher is more relevant); not comparable across queries
 */
public record SearchHit(String id, String path, String fqn, String headingPath, float score) {
}

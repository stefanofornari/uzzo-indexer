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
package ste.uzzo.kb.indexer.spec;

/**
 * One heading-scoped section of a specification document.
 *
 * @param id          stable identifier, e.g. {@code spec:docs/billing.md#invoicing/late-fees/ac-3}
 * @param headingPath the section's full heading chain, e.g. {@code "Authentication / Login / AC-3"}
 * @param text        the section's own body text, with any short child sections merged in
 * @param startLine   1-based line of the section's heading
 * @param endLine     1-based last line of the section: the line before the first child indexed
 *                    as a section of its own, else the last non-blank line
 */
public record SpecSection(String id, String headingPath, String text, int startLine, int endLine) {
}

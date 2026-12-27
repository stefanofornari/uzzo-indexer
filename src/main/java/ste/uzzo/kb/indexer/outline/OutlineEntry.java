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
package ste.uzzo.kb.indexer.outline;

/**
 * One entry in a file's outline — its shape, never its body. For a symbol,
 * {@code signature} is its signature and {@code firstJavadocLine} the first
 * javadoc line, empty (not fabricated) when the symbol has no javadoc. For a
 * knowledge base section ({@code kind} "section"), {@code signature} is the
 * heading path and {@code firstJavadocLine} the first line of its text. For
 * the whole file ({@code kind} "file") both are empty. Lines are 1-based and
 * 0 when not known.
 */
public record OutlineEntry(String id, String kind, String signature, String firstJavadocLine,
                           int startLine, int endLine) {

    public OutlineEntry(String id, String kind, String signature, String firstJavadocLine) {
        this(id, kind, signature, firstJavadocLine, 0, 0);
    }
}

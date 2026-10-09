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
package ste.ai.uzz.kb.indexer.analysis;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.miscellaneous.PerFieldAnalyzerWrapper;

import java.util.Map;

/**
 * Field-to-analyzer routing for the index: identifier-shaped fields use
 * {@link CodeAnalyzer}; everything else falls back to {@link ProseAnalyzer}.
 * The same analyzer must be used for indexing and for query parsing.
 */
public final class IndexAnalyzers {

    private IndexAnalyzers() {
    }

    public static Analyzer perField() {
        Analyzer code = new CodeAnalyzer();
        return new PerFieldAnalyzerWrapper(new ProseAnalyzer(), Map.of(
                "name", code,
                "fqnText", code,
                "signature", code,
                "body", code,
                "pathText", code));
    }
}

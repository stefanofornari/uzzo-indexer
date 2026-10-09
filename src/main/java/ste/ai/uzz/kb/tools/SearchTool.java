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
package ste.ai.uzz.kb.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import ste.ai.uzz.kb.indexer.search.HybridSearcher;
import ste.ai.uzz.kb.indexer.search.SearchHit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * LangChain4j-facing {@code Search} tool. Deliberately thin: all ranking
 * logic lives in {@link HybridSearcher}, which is fully testable without
 * this class's framework dependency. This class's only job is translating
 * between the {@code @Tool} calling convention and that class.
 *
 * <p><b>Not verified against the real dependency</b> — see
 * {@code LangChain4jEmbeddingGenerator} for why. The {@code @Tool}/{@code @P}
 * annotations are pure compile-time metadata (LangChain4j inspects them via
 * reflection on its own side to build a {@code ToolSpecification}); this
 * class's actual logic is tested normally, with only the annotation types
 * themselves standing in for the real dependency.
 */
public final class SearchTool {

    private final HybridSearcher searcher;

    public SearchTool(HybridSearcher searcher) {
        this.searcher = searcher;
    }

    @Tool("Searches the indexed codebase and specs for relevant documents. "
            + "Returns ranked hits (id, path, score) without their full content — "
            + "call FetchSnippet with a hit's id to fetch the actual source.")
    public List<SearchHit> search(
            @P("natural-language or keyword query") String query,
            @P("maximum number of results to return") int maxResults) {
        try {
            return searcher.search(query, maxResults);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

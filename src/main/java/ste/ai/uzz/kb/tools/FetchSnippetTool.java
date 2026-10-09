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
import ste.ai.uzz.kb.indexer.snippet.Snippet;
import ste.ai.uzz.kb.indexer.snippet.SnippetFetcher;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * LangChain4j-facing {@code FetchSnippet} tool. Only exposes the id-based
 * entry point — the explicit path+range capability on {@link SnippetFetcher}
 * stays a lower-level building block rather than a second tool surface,
 * since an agent's natural path here is always "I got this id from Search,
 * Outline, or Neighbors, now fetch its source."
 */
public final class FetchSnippetTool {

    private final SnippetFetcher fetcher;

    public FetchSnippetTool(SnippetFetcher fetcher) {
        this.fetcher = fetcher;
    }

    @Tool("Fetches the exact source text for a document id returned by Search, Outline, or Neighbors. "
            + "Capped to a maximum size; a truncated result is clearly marked, never silently cut off.")
    public Snippet fetchSnippet(@P("the document id to fetch source for") String id) {
        try {
            return fetcher.fetchById(id);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

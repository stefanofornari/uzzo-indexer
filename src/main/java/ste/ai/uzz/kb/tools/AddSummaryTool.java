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
import ste.ai.uzz.kb.indexer.summary.DocumentSummaryWriter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * LangChain4j-facing {@code AddSummary} tool — thin wrapper around
 * {@link DocumentSummaryWriter}, which carries all the real logic
 * (eligibility check, field-safe rewrite, embedding) and is tested
 * independently of this framework binding.
 */
public final class AddSummaryTool {

    private final DocumentSummaryWriter summaryWriter;

    public AddSummaryTool(DocumentSummaryWriter summaryWriter) {
        this.summaryWriter = summaryWriter;
    }

    @Tool("Attaches a summary, keywords, and responsibilities to a document you've already read, "
            + "so a future visit — yours or a future session's — can rely on this summary instead of "
            + "re-reading the full content. Rejected for method/constructor-level symbols.")
    public void addSummary(
            @P("the document id to summarize") String id,
            @P("a short 2-3 sentence summary of the document's purpose") String summary,
            @P("relevant keywords") List<String> keywords,
            @P("the document's responsibilities") List<String> responsibilities) {
        try {
            summaryWriter.addSummary(id, summary, keywords, responsibilities);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

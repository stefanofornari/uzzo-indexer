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
import ste.ai.uzz.kb.indexer.pipeline.IndexFileResult;
import ste.ai.uzz.kb.indexer.pipeline.IndexFileService;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * LangChain4j-facing {@code IndexFile} tool: a thin wrapper around {@link IndexFileService},
 * which carries all the logic and is tested independently of this framework binding.
 * The result is a short status string the LLM can act on; a problem with the file is a
 * {@code FAILED: reason} result, never an exception.
 */
public final class IndexFileTool {

    private final IndexFileService service;

    public IndexFileTool(IndexFileService service) {
        this.service = service;
    }

    @Tool("Makes one file searchable right now: call it after you have added, edited or deleted a file "
            + "in the knowledge base, so Search sees the change immediately instead of after the next automatic "
            + "refresh. Returns INDEXED, UNCHANGED, REMOVED, IGNORED, or 'FAILED: reason'. "
            + "It does not write a summary; use AddSummary for that.")
    public String indexFile(
            @P("path of the file, absolute or relative to an indexed root") String path) {
        try {
            IndexFileResult result = service.indexFile(path);
            return result.status() == IndexFileResult.Status.FAILED
                    ? "FAILED: " + result.reason()
                    : result.status().name();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

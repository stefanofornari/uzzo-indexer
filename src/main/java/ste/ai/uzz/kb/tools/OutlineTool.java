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
import ste.ai.uzz.kb.indexer.outline.FileOutliner;
import ste.ai.uzz.kb.indexer.outline.OutlineEntry;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * LangChain4j-facing {@code Outline} tool — thin wrapper around
 * {@link FileOutliner}, which carries all the real logic and is tested
 * independently of this framework binding.
 */
public final class OutlineTool {

    private final FileOutliner outliner;

    public OutlineTool(FileOutliner outliner) {
        this.outliner = outliner;
    }

    @Tool("Returns a file's shape: every symbol's signature, kind, and first javadoc line, "
            + "in source order, without any method bodies. Use this to decide what to FetchSnippet next.")
    public List<OutlineEntry> outline(@P("the file path to outline") String path) {
        try {
            return outliner.outline(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

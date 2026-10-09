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
import ste.ai.uzz.kb.indexer.neighbors.Direction;
import ste.ai.uzz.kb.indexer.neighbors.NeighborFinder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;

/**
 * LangChain4j-facing {@code Neighbors} tool. {@code direction} is accepted
 * as a plain string rather than a Java enum parameter, since this project
 * has no verified way to confirm how the real LangChain4j dependency
 * marshals enum tool arguments (see LangChain4jEmbeddingGenerator for why
 * nothing here can be verified against the real jar) — a string the tool
 * parses itself, with a clear error on anything unrecognized, avoids
 * depending on behavior that was never actually exercised.
 */
public final class NeighborsTool {

    private final NeighborFinder finder;

    public NeighborsTool(NeighborFinder finder) {
        this.finder = finder;
    }

    @Tool("Traces call edges for a method id: \"callees\" returns what it calls, \"callers\" returns what calls it. "
            + "Only as complete as what SymbolExtractor resolved within the same file.")
    public List<String> neighbors(
            @P("the method's document id") String id,
            @P("either \"callees\" or \"callers\"") String direction) {
        try {
            return finder.neighbors(id, parseDirection(direction));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Direction parseDirection(String direction) {
        return switch (direction.toLowerCase(Locale.ROOT).strip()) {
            case "callees" -> Direction.CALLEES;
            case "callers" -> Direction.CALLERS;
            default -> throw new IllegalArgumentException(
                    "direction must be \"callees\" or \"callers\", got: " + direction);
        };
    }
}

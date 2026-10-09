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
package ste.ai.uzz.kb.indexer.pipeline;

import ste.ai.uzz.kb.indexer.symbol.SymbolUnit;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Extracts symbol units from a code file. {@link ste.ai.uzz.kb.indexer.symbol.SymbolExtractor}
 * implements this; tests substitute a counting/failing fake to verify that
 * an unchanged file is never re-extracted.
 */
@FunctionalInterface
public interface SymbolSource {

    List<SymbolUnit> extract(Path root, Path file) throws IOException;
}

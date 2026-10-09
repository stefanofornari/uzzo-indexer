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
package ste.ai.uzz.kb.indexer.summary;

import java.nio.file.Path;

/**
 * Produces a {@link FileSummary} for a file's content. This is the boundary
 * to whatever actually calls an LLM — deliberately not implemented here, so
 * {@link CachingSummaryService} and its tests don't depend on a specific
 * SDK or network access.
 */
@FunctionalInterface
public interface SummaryGenerator {

    FileSummary generate(Path file, String content);
}

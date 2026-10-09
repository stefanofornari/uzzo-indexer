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

import java.util.Optional;

/**
 * Storage for generated summaries, keyed by {@link SummaryCacheKey}.
 * Deliberately abstracted from {@link CachingSummaryService} so the cache
 * can later be backed by something durable (e.g. a Lucene stored field)
 * without the summarization logic changing.
 */
public interface SummaryCache {

    Optional<FileSummary> get(SummaryCacheKey key);

    void put(SummaryCacheKey key, FileSummary summary);
}

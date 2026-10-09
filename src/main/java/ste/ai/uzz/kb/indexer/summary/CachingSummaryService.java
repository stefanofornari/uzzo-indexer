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
 * Generates a per-file summary via a {@link SummaryGenerator}, reusing a
 * cached result whenever the file's content hash and the current prompt
 * version both match a previous run. This is what keeps re-indexing an
 * unchanged file from re-triggering an LLM call, and what makes a
 * deliberate prompt-version bump regenerate every summary predictably.
 */
public final class CachingSummaryService {

    private final SummaryGenerator generator;
    private final SummaryCache cache;

    public CachingSummaryService(SummaryGenerator generator, SummaryCache cache) {
        this.generator = generator;
        this.cache = cache;
    }

    public FileSummary summarize(Path file, String content, String promptVersion) {
        SummaryCacheKey key = new SummaryCacheKey(ContentHasher.sha256(content), promptVersion);
        return cache.get(key).orElseGet(() -> {
            FileSummary summary = generator.generate(file, content);
            cache.put(key, summary);
            return summary;
        });
    }
}

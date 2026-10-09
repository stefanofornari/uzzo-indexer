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

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class CachingSummaryServiceTest {

    @Test
    void unchangedFileSkipsSummarizationOnReindex() {
        AtomicInteger calls = new AtomicInteger();
        CachingSummaryService service = new CachingSummaryService(
                countingGenerator(calls), new InMemorySummaryCache());

        FileSummary first = service.summarize(Path.of("Foo.java"), "class Foo {}", "v1");
        FileSummary second = service.summarize(Path.of("Foo.java"), "class Foo {}", "v1");

        assertEquals(1, calls.get(), "generator should only be called once for an unchanged file");
        assertSame(first, second, "the cached summary should be reused as-is, not regenerated");
    }

    @Test
    void promptVersionBumpForcesRegeneration() {
        AtomicInteger calls = new AtomicInteger();
        CachingSummaryService service = new CachingSummaryService(
                countingGenerator(calls), new InMemorySummaryCache());

        service.summarize(Path.of("Foo.java"), "class Foo {}", "v1");
        service.summarize(Path.of("Foo.java"), "class Foo {}", "v2");
        service.summarize(Path.of("Foo.java"), "class Foo {}", "v2");

        assertEquals(2, calls.get(),
                "the version bump should trigger exactly one fresh generation, "
                        + "then the new cache entry should itself be reused");
    }

    private static SummaryGenerator countingGenerator(AtomicInteger calls) {
        return (file, content) -> {
            int n = calls.incrementAndGet();
            return new FileSummary("summary #" + n, List.of("keyword"), List.of("responsibility"));
        };
    }
}

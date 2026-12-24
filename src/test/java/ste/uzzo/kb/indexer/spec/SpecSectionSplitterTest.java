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
package ste.uzzo.kb.indexer.spec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpecSectionSplitterTest {

    @Test
    void nestedHeadingProducesSectionWithFullHeadingPath(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("spec.md");
        Files.writeString(file, """
                ## Authentication

                Some overview text about authentication that is definitely longer than two \
                hundred characters so it will not be folded into any parent section, ensuring \
                this section is emitted as its own indexed spec section for the test to verify \
                heading path correctness accurately here.

                ### Login

                Also sufficiently long body text here so that this nested section stands on its \
                own as well, avoiding the short-section merge behavior and letting us assert its \
                heading path independently in the very first scenario of this test suite here.

                #### AC-3

                Given a user attempts login with valid credentials, this scenario description is \
                long enough on its own to exceed the two hundred character threshold used for \
                merging, so this section indexes independently and its heading path can be \
                asserted precisely as expected here.
                """);

        List<SpecSection> sections = new SpecSectionSplitter().split(dir, file);

        assertTrue(findByHeadingPath(sections, "Authentication / Login / AC-3").isPresent(),
                "expected a section with heading path 'Authentication / Login / AC-3'");
    }

    @Test
    void shortSectionIsMergedIntoParent(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("spec.md");
        Files.writeString(file, """
                ## Parent Section

                This parent section has a reasonably long piece of introductory text describing \
                the parent's purpose in enough detail to exceed the two hundred character \
                folding threshold on its own, independent of any child section text that might \
                be appended to it afterward here.

                ### Short Child

                Just one short sentence.
                """);

        List<SpecSection> sections = new SpecSectionSplitter().split(dir, file);

        assertTrue(findByHeadingPath(sections, "Parent Section / Short Child").isEmpty(),
                "the short child section should not be indexed standalone");

        Optional<SpecSection> parent = findByHeadingPath(sections, "Parent Section");
        assertTrue(parent.isPresent(), "expected the parent section to still be indexed");
        assertTrue(parent.get().text().contains("Just one short sentence."),
                "expected the short child's text to be merged into the parent's text");
    }

    @Test
    void sameFileNameInDifferentDirectoriesGetsDistinctIds(@TempDir Path dir) throws IOException {
        Path first = dir.resolve("billing/spec.md");
        Path second = dir.resolve("auth/spec.md");
        Files.createDirectories(first.getParent());
        Files.createDirectories(second.getParent());
        Files.writeString(first, "# Overview\n\nSome text.\n");
        Files.writeString(second, "# Overview\n\nSome text.\n");

        SpecSectionSplitter splitter = new SpecSectionSplitter();
        String firstId = splitter.split(dir, first).get(0).id();
        String secondId = splitter.split(dir, second).get(0).id();

        assertNotEquals(firstId, secondId);
        assertEquals("spec:billing/spec.md#overview", firstId);
    }

    @Test
    void sectionsCarryTheirLineRangeIncludingMergedChildren(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("spec.md");
        String body = "word ".repeat(50);
        Files.writeString(file, "# One\n\n" + body + "\n\n## Short\n\nTiny.\n\n# Two\n\n" + body + "\n");

        List<SpecSection> sections = new SpecSectionSplitter().split(dir, file);

        SpecSection one = findByHeadingPath(sections, "One").orElseThrow();
        SpecSection two = findByHeadingPath(sections, "Two").orElseThrow();
        assertEquals(1, one.startLine());
        assertEquals(7, one.endLine(), "the merged child's lines belong to the parent");
        assertEquals(9, two.startLine());
        assertEquals(11, two.endLine());
    }

    @Test
    void parentRangeStopsBeforeFirstStandaloneChild(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("spec.md");
        String body = "word ".repeat(50);
        Files.writeString(file, "# Parent\n\n" + body + "\n\n## Long\n\n" + body + "\n");

        List<SpecSection> sections = new SpecSectionSplitter().split(dir, file);

        assertEquals(4, findByHeadingPath(sections, "Parent").orElseThrow().endLine());
        assertEquals(5, findByHeadingPath(sections, "Parent / Long").orElseThrow().startLine());
    }

    private static Optional<SpecSection> findByHeadingPath(List<SpecSection> sections, String headingPath) {
        return sections.stream().filter(s -> s.headingPath().equals(headingPath)).findFirst();
    }
}

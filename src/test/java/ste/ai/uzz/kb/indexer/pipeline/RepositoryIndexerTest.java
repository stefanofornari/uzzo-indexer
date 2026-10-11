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

import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ste.ai.uzz.kb.indexer.analysis.IndexAnalyzers;
import ste.ai.uzz.kb.indexer.similarity.IndexSimilarities;
import ste.ai.uzz.kb.indexer.symbol.SymbolExtractor;
import ste.ai.uzz.kb.indexer.symbol.SymbolUnit;
import ste.ai.uzz.kb.indexer.spec.SpecSectionSplitter;
import ste.ai.uzz.kb.indexer.spec.SpecSection;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryIndexerTest {

    @Test
    void unchangedFileIsNeverReExtracted(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), fooWithMethod("run"));
        CountingSymbolSource counting = new CountingSymbolSource();

        try (RepositoryIndexer indexer = newIndexer(counting, new SpecSectionSplitter())) {
            indexer.reindex(repo);
            indexer.reindex(repo);
            indexer.reindex(repo);
        }

        assertEquals(1, counting.calls.get(), "an unchanged file should only ever be extracted once");
    }

    @Test
    void onlyTheChangedFileIsReExtracted(@TempDir Path repo) throws IOException {
        Path a = repo.resolve("A.java");
        Path b = repo.resolve("B.java");
        Files.writeString(a, fooWithMethod("run", "A"));
        Files.writeString(b, fooWithMethod("run", "B"));
        CountingSymbolSource counting = new CountingSymbolSource();

        try (RepositoryIndexer indexer = newIndexer(counting, new SpecSectionSplitter())) {
            indexer.reindex(repo);
            assertEquals(2, counting.calls.get());

            // only B changes
            Files.writeString(b, fooWithMethod("runDifferently", "B"));
            indexer.reindex(repo);

            // a naive "always re-extract everything" implementation would make this 4, not 3
            assertEquals(3, counting.calls.get(), "only the changed file should be re-extracted, not every file");
        }
    }

    @Test
    void deletedFilesUnitsArePurgedButOthersSurvive(@TempDir Path repo) throws IOException {
        Path a = repo.resolve("A.java");
        Path b = repo.resolve("B.java");
        Files.writeString(a, fooWithMethod("run", "A"));
        Files.writeString(b, fooWithMethod("run", "B"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);
            Files.delete(a);
            indexer.reindex(repo);

            IndexSearcher searcher = indexer.acquireSearcher();
            try {
                assertEquals(0, searcher.count(new TermQuery(new Term("path", "A.java"))),
                        "the deleted file's documents should be purged");
                assertTrue(searcher.count(new TermQuery(new Term("path", "B.java"))) > 0,
                        "an unrelated, still-existing file's documents should survive");
            } finally {
                indexer.releaseSearcher(searcher);
            }
        }
    }

    @Test
    void reindexingWithoutIdChangeKeepsExactlyOneDocumentPerId(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("A.java");
        // "run" keeps the same id across both versions; a second unrelated method changes,
        // which changes the file's hash and forces re-extraction without changing run()'s id.
        Files.writeString(file, """
                package com.acme;
                public class A {
                    public void run() { }
                    public void v1() { }
                }
                """);

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);

            Files.writeString(file, """
                    package com.acme;
                    public class A {
                        public void run() { }
                        public void v2() { }
                    }
                    """);
            indexer.reindex(repo);

            IndexSearcher searcher = indexer.acquireSearcher();
            try {
                assertEquals(1, searcher.count(new TermQuery(new Term("id", "sym:A.java#com.acme.A.run()"))),
                        "re-extracting the file should update the existing document, not duplicate it");
            } finally {
                indexer.releaseSearcher(searcher);
            }
        }
    }

    @Test
    void movedClassGetsANewIdAndTheOldPathIsPurged(@TempDir Path repo) throws IOException {
        Path oldFile = repo.resolve("old/A.java");
        Files.createDirectories(oldFile.getParent());
        Files.writeString(oldFile, fooWithMethod("run", "A"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);

            Path newFile = repo.resolve("new/A.java");
            Files.createDirectories(newFile.getParent());
            Files.move(oldFile, newFile);
            indexer.reindex(repo);

            IndexSearcher searcher = indexer.acquireSearcher();
            try {
                assertEquals(0, searcher.count(new TermQuery(new Term("id", "sym:old/A.java#com.acme.A.run()"))),
                        "the old path's document should be gone");
                assertEquals(1, searcher.count(new TermQuery(new Term("id", "sym:new/A.java#com.acme.A.run()"))),
                        "the new path should have its own, distinct document");
            } finally {
                indexer.releaseSearcher(searcher);
            }
        }
    }

    @Test
    void unchangedSpecFileIsNeverReSplit(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("spec.md"), "# Overview\n\nSome content.\n");
        CountingSpecSource counting = new CountingSpecSource();

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), counting)) {
            indexer.reindex(repo);
            indexer.reindex(repo);
        }

        assertEquals(1, counting.calls.get(), "an unchanged spec file should only ever be split once");
    }


    @Test
    void anUnparsableFileDoesNotAbortThePass(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Broken.java"), "public class Broken { void run( {{{ ");
        Files.writeString(repo.resolve("Good.java"), fooWithMethod("run", "Good"));
        List<Path> reported = new java.util.concurrent.CopyOnWriteArrayList<>();

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter(),
                (path, error) -> reported.add(path))) {
            indexer.reindex(repo);

            assertTrue(count(indexer, "path", "Good.java") > 0, "the healthy file must still be indexed");
            assertEquals(1, reported.size(), "the broken file must be reported, not silently dropped");
            assertEquals("Broken.java", repo.relativize(reported.get(0)).toString());
        }
    }

    @Test
    void aBrokenFileIsIndexedOnceItIsFixed(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Foo.java");
        Files.writeString(file, "public class Foo { void run( {{{ ");

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);
            assertEquals(0, count(indexer, "path", "Foo.java"), "a file that failed must not be recorded as indexed");

            Files.writeString(file, fooWithMethod("run"));
            indexer.reindex(repo);
            assertTrue(count(indexer, "path", "Foo.java") > 0, "the fixed file must be picked up on the next pass");
        }
    }

    @Test
    void aFileThatIsNotUtf8IsSkippedWithoutAbortingThePass(@TempDir Path repo) throws IOException {
        Files.write(repo.resolve("Latin.java"), new byte[]{'/', '/', ' ', (byte) 0xE9, (byte) 0xFF, (byte) 0xFE});
        Files.writeString(repo.resolve("Good.java"), fooWithMethod("run", "Good"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);

            assertTrue(count(indexer, "path", "Good.java") > 0);
            assertEquals(0, count(indexer, "path", "Latin.java"));
        }
    }

    @Test
    void concurrentReindexCallsAreSerialized(@TempDir Path repo) throws Exception {
        Files.writeString(repo.resolve("Foo.java"), fooWithMethod("run"));
        OverlapDetectingSymbolSource source = new OverlapDetectingSymbolSource();

        try (RepositoryIndexer indexer = newIndexer(source, new SpecSectionSplitter())) {
            Thread first = new Thread(() -> reindexQuietly(indexer, repo));
            Thread second = new Thread(() -> reindexQuietly(indexer, repo));
            first.start();
            second.start();
            first.join();
            second.join();
        }

        assertEquals(1, source.maxConcurrent.get(), "two passes must never run extraction at the same time");
        assertEquals(1, source.calls.get(), "the second pass should see the first one's result and skip the file");
    }

    @Test
    void indexFileMakesANewFileSearchableAsSoonAsItReturns(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), fooWithMethod("run"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            IndexFileResult result = indexer.indexFile(repo, repo.resolve("Foo.java"));

            assertEquals(IndexFileResult.Status.INDEXED, result.status());
            assertTrue(count(indexer, "path", "Foo.java") > 0);
        }
    }

    @Test
    void indexFileOnlyTouchesTheGivenFile(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("A.java"), fooWithMethod("run", "A"));
        Files.writeString(repo.resolve("B.java"), fooWithMethod("run", "B"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.indexFile(repo, repo.resolve("B.java"));

            assertEquals(0, count(indexer, "path", "A.java"), "other files must be left to reindex()/the watcher");
            assertTrue(count(indexer, "path", "B.java") > 0);
        }
    }

    @Test
    void indexFileOnAnUnchangedFileReportsUnchangedAndDoesNotReExtract(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), fooWithMethod("run"));
        CountingSymbolSource counting = new CountingSymbolSource();

        try (RepositoryIndexer indexer = newIndexer(counting, new SpecSectionSplitter())) {
            indexer.indexFile(repo, repo.resolve("Foo.java"));
            IndexFileResult second = indexer.indexFile(repo, repo.resolve("Foo.java"));

            assertEquals(IndexFileResult.Status.UNCHANGED, second.status());
            assertEquals(1, counting.calls.get());
        }
    }

    @Test
    void indexFileAfterAReindexOfTheSameContentIsUnchanged(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), fooWithMethod("run"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);

            assertEquals(IndexFileResult.Status.UNCHANGED, indexer.indexFile(repo, repo.resolve("Foo.java")).status());
        }
    }

    @Test
    void indexFileReplacesThePreviousDocumentsOfAnEditedFile(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("A.java");
        Files.writeString(file, "package com.acme;\npublic class A {\n    public void run() { }\n    public void v1() { }\n}\n");

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.indexFile(repo, file);
            Files.writeString(file, "package com.acme;\npublic class A {\n    public void run() { }\n    public void v2() { }\n}\n");
            IndexFileResult result = indexer.indexFile(repo, file);

            assertEquals(IndexFileResult.Status.INDEXED, result.status());
            assertEquals(1, count(indexer, "id", "sym:A.java#com.acme.A.run()"), "no duplicates for a stable id");
            assertEquals(0, count(indexer, "id", "sym:A.java#com.acme.A.v1()"), "the removed method must be gone");
            assertEquals(1, count(indexer, "id", "sym:A.java#com.acme.A.v2()"));
        }
    }

    @Test
    void indexFileOnADeletedFilePurgesItsDocuments(@TempDir Path repo) throws IOException {
        Path a = repo.resolve("A.java");
        Files.writeString(a, fooWithMethod("run", "A"));
        Files.writeString(repo.resolve("B.java"), fooWithMethod("run", "B"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);
            Files.delete(a);
            IndexFileResult result = indexer.indexFile(repo, a);

            assertEquals(IndexFileResult.Status.REMOVED, result.status());
            assertEquals(0, count(indexer, "path", "A.java"));
            assertTrue(count(indexer, "path", "B.java") > 0, "other files must survive");
        }
    }

    @Test
    void indexFileOnAFileThatNeverExistedFailsAndLeavesTheIndexAlone(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("B.java"), fooWithMethod("run", "B"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);
            IndexFileResult result = indexer.indexFile(repo, repo.resolve("Nope.java"));

            assertEquals(IndexFileResult.Status.FAILED, result.status());
            assertEquals("file not found", result.reason());
            assertTrue(count(indexer, "path", "B.java") > 0);
        }
    }

    @Test
    void indexFileOnAnIgnoredFileReportsIgnoredAndAddsNothing(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve(".gitignore"), "Secret.java\n");
        Files.writeString(repo.resolve("Secret.java"), fooWithMethod("run", "Secret"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            IndexFileResult result = indexer.indexFile(repo, repo.resolve("Secret.java"));

            assertEquals(IndexFileResult.Status.IGNORED, result.status());
            assertEquals(0, count(indexer, "path", "Secret.java"));
        }
    }

    @Test
    void indexFileOnAFileThatBecameIgnoredPurgesItsDocuments(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Secret.java"), fooWithMethod("run", "Secret"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.reindex(repo);
            assertTrue(count(indexer, "path", "Secret.java") > 0);
            Files.writeString(repo.resolve(".gitignore"), "Secret.java\n");

            assertEquals(IndexFileResult.Status.IGNORED, indexer.indexFile(repo, repo.resolve("Secret.java")).status());
            assertEquals(0, count(indexer, "path", "Secret.java"), "same outcome a reindex() would produce");
        }
    }

    @Test
    void indexFileOnAFileBrokenAfterBeingIndexedFailsAndKeepsTheOldDocuments(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Foo.java");
        Files.writeString(file, fooWithMethod("run"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            indexer.indexFile(repo, file);
            Files.writeString(file, "public class Foo { void run( {{{ ");
            IndexFileResult result = indexer.indexFile(repo, file);

            assertEquals(IndexFileResult.Status.FAILED, result.status());
            assertFalse(result.reason().isBlank(), "the LLM needs the reason");
            assertEquals(1, count(indexer, "id", "sym:Foo.java#com.acme.Foo.run()"), "old documents must remain");
        }
    }

    @Test
    void indexFileAcceptsAPathRelativeToTheRoot(@TempDir Path repo) throws IOException {
        Files.createDirectories(repo.resolve("sub"));
        Files.writeString(repo.resolve("sub/Foo.java"), fooWithMethod("run"));

        try (RepositoryIndexer indexer = newIndexer(new SymbolExtractor(), new SpecSectionSplitter())) {
            IndexFileResult result = indexer.indexFile(repo, Path.of("sub/Foo.java"));

            assertEquals(IndexFileResult.Status.INDEXED, result.status());
            assertTrue(count(indexer, "path", "sub/Foo.java") > 0);
        }
    }

    @Test
    void indexFileWaitsForARunningPassInsteadOfInterleavingWithIt(@TempDir Path repo) throws Exception {
        Files.writeString(repo.resolve("A.java"), fooWithMethod("run", "A"));
        Files.writeString(repo.resolve("B.java"), fooWithMethod("run", "B"));
        OverlapDetectingSymbolSource source = new OverlapDetectingSymbolSource();

        try (RepositoryIndexer indexer = newIndexer(source, new SpecSectionSplitter())) {
            Thread pass = new Thread(() -> reindexQuietly(indexer, repo));
            pass.start();
            Thread.sleep(50); // let the pass get into extraction
            IndexFileResult result = indexer.indexFile(repo, repo.resolve("B.java"));
            pass.join();

            assertEquals(1, source.maxConcurrent.get(), "indexFile must not extract while a pass is extracting");
            assertEquals(IndexFileResult.Status.UNCHANGED, result.status(), "it sees what the pass already wrote");
            assertTrue(count(indexer, "path", "B.java") > 0);
        }
    }

    private static void reindexQuietly(RepositoryIndexer indexer, Path repo) {
        try {
            indexer.reindex(repo);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int count(RepositoryIndexer indexer, String field, String value) throws IOException {
        IndexSearcher searcher = indexer.acquireSearcher();
        try {
            return searcher.count(new TermQuery(new Term(field, value)));
        } finally {
            indexer.releaseSearcher(searcher);
        }
    }

    private static final class OverlapDetectingSymbolSource implements SymbolSource {
        final AtomicInteger calls = new AtomicInteger();
        final AtomicInteger current = new AtomicInteger();
        final AtomicInteger maxConcurrent = new AtomicInteger();
        private final SymbolExtractor delegate = new SymbolExtractor();

        @Override
        public List<SymbolUnit> extract(Path root, Path file) throws IOException {
            calls.incrementAndGet();
            maxConcurrent.accumulateAndGet(current.incrementAndGet(), Math::max);
            try {
                Thread.sleep(150);
                return delegate.extract(root, file);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(e);
            } finally {
                current.decrementAndGet();
            }
        }
    }

    private static RepositoryIndexer newIndexer(SymbolSource symbolSource, SpecSource specSource) throws IOException {
        return newIndexer(symbolSource, specSource, (path, error) -> { });
    }

    private static RepositoryIndexer newIndexer(SymbolSource symbolSource, SpecSource specSource,
                                                java.util.function.BiConsumer<Path, Exception> onFileError) throws IOException {
        Directory dir = new ByteBuffersDirectory();
        IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
        config.setSimilarity(IndexSimilarities.perField());
        IndexWriter writer = new IndexWriter(dir, config);
        return new RepositoryIndexer(writer, symbolSource, specSource, onFileError);
    }

    private static String fooWithMethod(String methodName) {
        return fooWithMethod(methodName, "Foo");
    }

    private static String fooWithMethod(String methodName, String className) {
        return "package com.acme;\npublic class " + className + " {\n    public void " + methodName + "() { }\n}\n";
    }

    private static final class CountingSymbolSource implements SymbolSource {
        final AtomicInteger calls = new AtomicInteger();
        private final SymbolExtractor delegate = new SymbolExtractor();

        @Override
        public List<SymbolUnit> extract(Path root, Path file) throws IOException {
            calls.incrementAndGet();
            return delegate.extract(root, file);
        }
    }

    private static final class CountingSpecSource implements SpecSource {
        final AtomicInteger calls = new AtomicInteger();
        private final SpecSectionSplitter delegate = new SpecSectionSplitter();

        @Override
        public List<SpecSection> split(Path root, Path file) throws IOException {
            calls.incrementAndGet();
            return delegate.split(root, file);
        }
    }
}

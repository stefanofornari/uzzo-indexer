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
package ste.uzzo.kb.indexer.pipeline;

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.StoredFields;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.store.AlreadyClosedException;
import org.apache.lucene.search.ScoreDoc;
import org.apache.lucene.search.SearcherManager;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import ste.uzzo.kb.indexer.ClassifiedFile;
import ste.uzzo.kb.indexer.FileClassification;
import ste.uzzo.kb.indexer.FileClassifier;
import ste.uzzo.kb.indexer.GitIgnoreMatcher;
import ste.uzzo.kb.indexer.RepositoryClassifier;
import ste.uzzo.kb.indexer.spec.SpecSection;
import ste.uzzo.kb.indexer.symbol.SymbolUnit;

import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Walks a repository, classifies its files, and keeps the index in sync with
 * what's actually on disk: an unchanged file is never re-parsed or
 * rewritten; a changed file has its documents replaced; a file that has
 * disappeared has its documents purged. Every document is written with
 * {@link IndexWriter#updateDocument}, keyed on a stable {@code id}, so
 * writing the same unit twice updates it rather than duplicating it.
 *
 * <p>Reads (for the known-hash comparison and for tests) go through a
 * {@link SearcherManager}, so they see the writer's own pending changes
 * without requiring a full commit.
 */
public final class RepositoryIndexer implements Closeable, Reindexable {

    private final IndexWriter writer;
    private final SearcherManager searcherManager;
    private final SymbolSource symbolSource;
    private final SpecSource specSource;
    private final BiConsumer<Path, Exception> onFileError;
    private final ExcludedPaths excluded;
    private final IndexingListener listener;

    public RepositoryIndexer(IndexWriter writer, SymbolSource symbolSource, SpecSource specSource) throws IOException {
        this(writer, symbolSource, specSource, (path, error) -> { });
    }

    /**
     * @param onFileError told about every file that could not be indexed (unparsable, not UTF-8, unreadable);
     *                    the pass carries on with the remaining files
     */
    public RepositoryIndexer(IndexWriter writer, SymbolSource symbolSource, SpecSource specSource,
                             BiConsumer<Path, Exception> onFileError) throws IOException {
        this(writer, symbolSource, specSource, onFileError, ExcludedPaths.none(), new IndexingListener() { });
    }

    /**
     * @param excluded paths that are never indexed (and purged if they were); relative paths are resolved
     *                 against the root of each pass
     * @param listener told about rescans and files; a listener that throws is reported to {@code onFileError}
     *                 and never stops the pass
     */
    public RepositoryIndexer(IndexWriter writer, SymbolSource symbolSource, SpecSource specSource,
                             BiConsumer<Path, Exception> onFileError, ExcludedPaths excluded,
                             IndexingListener listener) throws IOException {
        this.writer = writer;
        this.onFileError = onFileError;
        this.excluded = excluded;
        this.listener = listener;
        this.searcherManager = new SearcherManager(writer, null);
        this.symbolSource = symbolSource;
        this.specSource = specSource;
    }

    /**
     * Brings the index in line with the files under {@code root}. Safe to call from several threads
     * (for instance a manual call at IDE startup and the {@link RepositoryWatcher}): passes are serialized.
     * A file that cannot be indexed is reported to the error handler and left unrecorded, so it is retried
     * on the next pass once it has been fixed; it never aborts the pass.
     */
    @Override
    public synchronized void reindex(Path root) throws IOException {
        long started = System.nanoTime();
        int[] counts = new int[IndexFileResult.Status.values().length];
        notifyListener(root, l -> l.rescanStarted(root));
        Exception failure = null;
        try {
            rescan(root, counts);
        } catch (IOException | RuntimeException e) {
            failure = e;
            throw e;
        } finally {
            IndexingListener.RescanSummary summary = new IndexingListener.RescanSummary(
                    counts[IndexFileResult.Status.INDEXED.ordinal()],
                    counts[IndexFileResult.Status.UNCHANGED.ordinal()],
                    counts[IndexFileResult.Status.REMOVED.ordinal()],
                    counts[IndexFileResult.Status.IGNORED.ordinal()],
                    counts[IndexFileResult.Status.FAILED.ordinal()],
                    Duration.ofNanos(System.nanoTime() - started), failure);
            notifyListener(root, l -> l.rescanEnded(root, summary));
        }
    }

    private void rescan(Path root, int[] counts) throws IOException {
        RepositoryClassifier classifier = new RepositoryClassifier(
                new FileClassifier(GitIgnoreMatcher.forRoot(root)), path -> excluded.isExcluded(root, path));
        Map<String, String> knownHashes = readKnownFileHashes();
        Set<String> seenPaths = new HashSet<>();

        for (ClassifiedFile classified : classifier.classify(root)) {
            String relativePath = relativePath(root, classified.path());
            if (classified.classification() == FileClassification.IGNORE) {
                report(root, relativePath, IndexFileResult.of(IndexFileResult.Status.IGNORED), counts);
                continue;
            }
            seenPaths.add(relativePath);
            IndexFileResult result;
            try {
                boolean written = indexClassified(root, classified, relativePath, knownHashes.get(relativePath));
                result = IndexFileResult.of(written ? IndexFileResult.Status.INDEXED : IndexFileResult.Status.UNCHANGED);
            } catch (AlreadyClosedException e) {
                throw e; // the indexer is shutting down: not a per-file problem
            } catch (IOException | RuntimeException e) {
                onFileError.accept(classified.path(), e);
                result = IndexFileResult.failed(String.valueOf(e.getMessage()));
            }
            report(root, relativePath, result, counts);
        }

        for (String knownPath : knownHashes.keySet()) {
            if (!seenPaths.contains(knownPath)) {
                writer.deleteDocuments(new Term("path", knownPath));
                report(root, knownPath, IndexFileResult.of(IndexFileResult.Status.REMOVED), counts);
            }
        }

        searcherManager.maybeRefresh();
    }

    private void report(Path root, String relativePath, IndexFileResult result, int[] counts) {
        counts[result.status().ordinal()]++;
        notifyListener(root, l -> l.fileProcessed(root, relativePath, result));
    }

    /** Calls the listener, turning anything it throws into an error report so it can never stop the pass. */
    private void notifyListener(Path root, Consumer<IndexingListener> call) {
        try {
            call.accept(listener);
        } catch (RuntimeException e) {
            try {
                onFileError.accept(root, e);
            } catch (RuntimeException ignored) {
                // the error callback itself is broken: nothing left to tell
            }
        }
    }

    private static String relativePath(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    /**
     * Brings the index in line with the single file {@code file} (absolute, or relative to {@code root}) and
     * returns only once the change is visible to searchers. Same per-file rules as {@link #reindex}, and
     * serialized with it. Never throws for a problem with the file itself; that is reported as
     * {@link IndexFileResult.Status#FAILED}.
     */
    public synchronized IndexFileResult indexFile(Path root, Path file) throws IOException {
        Path absolute = (file.isAbsolute() ? file : root.resolve(file)).normalize();
        String relativePath = relativePath(root, absolute);
        IndexFileResult result = indexOneFile(root, absolute, relativePath);
        notifyListener(root, l -> l.fileProcessed(root, relativePath, result));
        return result;
    }

    private IndexFileResult indexOneFile(Path root, Path absolute, String relativePath) throws IOException {
        FileClassification classification = excluded.isExcluded(root, absolute)
                ? FileClassification.IGNORE
                : new FileClassifier(GitIgnoreMatcher.forRoot(root)).classify(absolute);
        try {
            if (classification == FileClassification.IGNORE) {
                writer.deleteDocuments(new Term("path", relativePath)); // as reindex() would, if it was indexed before
                searcherManager.maybeRefresh();
                return IndexFileResult.of(IndexFileResult.Status.IGNORED);
            }
            if (!Files.isRegularFile(absolute)) {
                String known = knownHash(relativePath);
                if (known == null) {
                    return IndexFileResult.failed("file not found");
                }
                writer.deleteDocuments(new Term("path", relativePath));
                searcherManager.maybeRefresh();
                return IndexFileResult.of(IndexFileResult.Status.REMOVED);
            }
            boolean written = indexClassified(root, new ClassifiedFile(absolute, classification), relativePath,
                    knownHash(relativePath));
            searcherManager.maybeRefresh();
            return IndexFileResult.of(written ? IndexFileResult.Status.INDEXED : IndexFileResult.Status.UNCHANGED);
        } catch (AlreadyClosedException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            return IndexFileResult.failed(String.valueOf(e.getMessage()));
        }
    }

    /** @return true if the file's documents were (re)written, false if it was unchanged */
    private boolean indexClassified(Path root, ClassifiedFile classified, String relativePath, String knownHash) throws IOException {
        String hash = sha256(Files.readString(classified.path())); // throws on non-UTF-8 content
        if (hash.equals(knownHash)) {
            return false; // unchanged: skip entirely, no re-parse or rewrite
        }

        // Extract before touching the index, so a failure leaves the previous documents (and the old hash,
        // hence a retry on the next pass) exactly as they were.
        List<SymbolUnit> symbols = List.of();
        List<SpecSection> sections = List.of();
        if (classified.classification() == FileClassification.CODE) {
            symbols = symbolSource.extract(root, classified.path());
        } else if (classified.classification() == FileClassification.SPEC) {
            sections = specSource.split(root, classified.path());
        }

        writer.deleteDocuments(new Term("path", relativePath));
        writer.updateDocument(new Term("id", "file:" + relativePath), fileDocument(relativePath, hash));
        for (SymbolUnit unit : symbols) {
            writer.updateDocument(new Term("id", unit.id()), symbolDocument(unit, relativePath));
        }
        for (SpecSection section : sections) {
            writer.updateDocument(new Term("id", section.id()), specDocument(section, relativePath));
        }
        return true;
    }

    private String knownHash(String relativePath) throws IOException {
        IndexSearcher searcher = acquireSearcher();
        try {
            TopDocs top = searcher.search(new TermQuery(new Term("id", "file:" + relativePath)), 1);
            return top.scoreDocs.length == 0
                    ? null
                    : searcher.getIndexReader().storedFields().document(top.scoreDocs[0].doc).get("contentHash");
        } finally {
            releaseSearcher(searcher);
        }
    }

    public IndexSearcher acquireSearcher() throws IOException {
        searcherManager.maybeRefresh();
        return searcherManager.acquire();
    }

    public void releaseSearcher(IndexSearcher searcher) throws IOException {
        searcherManager.release(searcher);
    }

    @Override
    public void close() throws IOException {
        searcherManager.close();
    }

    private Map<String, String> readKnownFileHashes() throws IOException {
        Map<String, String> hashes = new HashMap<>();
        IndexSearcher searcher = acquireSearcher();
        try {
            TopDocs top = searcher.search(new TermQuery(new Term("type", "file")), Integer.MAX_VALUE);
            StoredFields stored = searcher.getIndexReader().storedFields();
            for (ScoreDoc scoreDoc : top.scoreDocs) {
                Document doc = stored.document(scoreDoc.doc);
                hashes.put(doc.get("path"), doc.get("contentHash"));
            }
        } finally {
            releaseSearcher(searcher);
        }
        return hashes;
    }

    private static Document fileDocument(String path, String hash) {
        Document doc = new Document();
        doc.add(new StringField("id", "file:" + path, Field.Store.YES));
        doc.add(new StringField("type", "file", Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        doc.add(new StringField("contentHash", hash, Field.Store.YES));
        return doc;
    }

    private static Document symbolDocument(SymbolUnit unit, String path) {
        Document doc = new Document();
        doc.add(new StringField("id", unit.id(), Field.Store.YES));
        doc.add(new StringField("type", "symbol", Field.Store.YES));
        doc.add(new StringField("kind", unit.kind(), Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        doc.add(new TextField("fqnText", unit.fqn(), Field.Store.YES));
        doc.add(new TextField("signature", unit.signature(), Field.Store.YES));
        doc.add(new TextField("doc", unit.javadoc(), Field.Store.YES));
        doc.add(new StoredField("startLine", unit.startLine()));
        doc.add(new StoredField("endLine", unit.endLine()));
        for (String call : unit.calls()) {
            doc.add(new StringField("calls", call, Field.Store.YES));
        }
        return doc;
    }

    private static Document specDocument(SpecSection section, String path) {
        Document doc = new Document();
        doc.add(new StringField("id", section.id(), Field.Store.YES));
        doc.add(new StringField("type", "spec", Field.Store.YES));
        doc.add(new StringField("path", path, Field.Store.YES));
        doc.add(new TextField("headingPath", section.headingPath(), Field.Store.YES));
        doc.add(new TextField("text", section.text(), Field.Store.YES));
        doc.add(new StoredField("startLine", section.startLine()));
        doc.add(new StoredField("endLine", section.endLine()));
        return doc;
    }

    private static String sha256(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}

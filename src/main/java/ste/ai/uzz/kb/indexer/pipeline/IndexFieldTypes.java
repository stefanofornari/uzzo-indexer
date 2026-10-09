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

import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexableField;

import java.util.Map;

/**
 * Registry of this index's field schema, used to rebuild a document that was
 * read back from {@code StoredFields} into one with its original, correct
 * Lucene field types.
 *
 * <p>This matters because a document read via {@code StoredFields.document()}
 * carries only stored <em>values</em> — not whether a field was originally
 * exact-match indexed, tokenized for search, or stored only. Passing such a
 * document straight to {@code IndexWriter.updateDocument} would silently
 * degrade every previously-searchable field to stored-only, breaking
 * {@code Search} and {@code Neighbors} for that document. Anything that
 * needs to rewrite an already-indexed document (like {@code AddSummary})
 * must rebuild it through here first.
 */
public final class IndexFieldTypes {

    private enum Kind { EXACT, ANALYZED, STORED_INT }

    private static final Map<String, Kind> KNOWN = Map.ofEntries(
            Map.entry("id", Kind.EXACT),
            Map.entry("type", Kind.EXACT),
            Map.entry("kind", Kind.EXACT),
            Map.entry("path", Kind.EXACT),
            Map.entry("contentHash", Kind.EXACT),
            Map.entry("calls", Kind.EXACT),
            Map.entry("fqnText", Kind.ANALYZED),
            Map.entry("signature", Kind.ANALYZED),
            Map.entry("doc", Kind.ANALYZED),
            Map.entry("headingPath", Kind.ANALYZED),
            Map.entry("text", Kind.ANALYZED),
            Map.entry("summary", Kind.ANALYZED),
            Map.entry("keywords", Kind.ANALYZED),
            Map.entry("responsibilities", Kind.ANALYZED),
            Map.entry("startLine", Kind.STORED_INT),
            Map.entry("endLine", Kind.STORED_INT)
    );

    private IndexFieldTypes() {
    }

    /**
     * Rebuilds every recognized field with its correct type. A field with no
     * known kind is skipped rather than failing — this is also exactly what
     * naturally happens for "embedding", which has no stored-fields
     * representation to rebuild from at all.
     */
    public static Document rebuild(Document original) {
        Document rebuilt = new Document();
        for (IndexableField field : original.getFields()) {
            Kind kind = KNOWN.get(field.name());
            if (kind == null) {
                continue;
            }
            switch (kind) {
                case EXACT -> rebuilt.add(new StringField(field.name(), field.stringValue(), Field.Store.YES));
                case ANALYZED -> rebuilt.add(new TextField(field.name(), field.stringValue(), Field.Store.YES));
                case STORED_INT -> rebuilt.add(new StoredField(field.name(), field.numericValue().intValue()));
            }
        }
        return rebuilt;
    }
}

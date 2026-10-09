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
package ste.ai.uzz.kb.indexer.symbol;

/**
 * One indexable code symbol (a type, method, or constructor). The source
 * body is deliberately not carried: consumers read it on demand using the
 * line range, so the index never serves stale source.
 *
 * @param id        stable identifier, e.g. {@code sym:src/Foo.java#com.acme.Foo.issue(int)}
 * @param kind      {@code class}, {@code interface}, {@code enum}, {@code method} or {@code constructor}
 * @param fqn       fully qualified name, without parameter types
 * @param signature declaration text (modifiers, name, parameters, throws)
 * @param javadoc   javadoc description without tags, or an empty string
 * @param startLine first line of the declaration (1-based)
 * @param endLine   last line of the declaration (1-based)
 * @param calls     fully qualified names of methods this method calls that could be
  *                  resolved within the same file; unresolved calls (external
  *                  dependencies, calls needing real type resolution) are omitted
  *                  rather than failing extraction. Always empty for non-method units.
 */
public record SymbolUnit(String id, String kind, String fqn, String signature,
                         String javadoc, int startLine, int endLine, java.util.List<String> calls) {
}

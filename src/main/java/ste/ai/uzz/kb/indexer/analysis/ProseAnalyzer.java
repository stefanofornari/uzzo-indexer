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
package ste.ai.uzz.kb.indexer.analysis;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.CharArraySet;
import org.apache.lucene.analysis.LowerCaseFilter;
import org.apache.lucene.analysis.StopFilter;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.Tokenizer;
import org.apache.lucene.analysis.en.EnglishAnalyzer;
import org.apache.lucene.analysis.en.KStemFilter;
import org.apache.lucene.analysis.standard.StandardTokenizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Analyzer for natural-language fields (javadoc, summaries, spec text).
 *
 * <p>Uses the standard English stopword list minus "no" and "not": in
 * requirements text "SHALL NOT" and "SHALL" mean opposite things, so negation
 * must survive analysis. Modal keywords (shall, must, should, may) are not in
 * the default list and are therefore kept.
 */
public final class ProseAnalyzer extends Analyzer {

    private static final Set<String> KEPT_DESPITE_BEING_STOPWORDS = Set.of("no", "not");
    private static final CharArraySet STOPWORDS = buildStopwords();

    @Override
    protected TokenStreamComponents createComponents(String fieldName) {
        Tokenizer source = new StandardTokenizer();
        TokenStream stream = new LowerCaseFilter(source);
        stream = new StopFilter(stream, STOPWORDS);
        stream = new KStemFilter(stream);
        return new TokenStreamComponents(source, stream);
    }

    private static CharArraySet buildStopwords() {
        List<String> words = new ArrayList<>();
        for (Object entry : EnglishAnalyzer.getDefaultStopSet()) {
            String word = new String((char[]) entry);
            if (!KEPT_DESPITE_BEING_STOPWORDS.contains(word)) {
                words.add(word);
            }
        }
        return new CharArraySet(words, false);
    }
}

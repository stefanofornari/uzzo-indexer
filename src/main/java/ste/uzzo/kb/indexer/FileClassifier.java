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
package ste.uzzo.kb.indexer;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Classifies a single file as code, knowledge base, documentation, or ignorable.
 *
 * <p>Gitignore exclusion is checked first and always wins. Extension mapping
 * decides everything else; an unrecognized extension is treated as ignorable
 * rather than guessed at.
 */
public final class FileClassifier {

    // In uzzo the knowledge base (scope.md, user stories, library articles)
    // is written in Markdown, hence .md is mapped to KB rather than DOC.
    private static final Set<String> CODE_EXTENSIONS = Set.of(
            "java", "kt", "scala", "groovy", "py", "js", "ts", "go", "rb", "c", "cpp", "h", "cs"
    );
    private static final Set<String> KB_EXTENSIONS = Set.of("md");
    private static final Set<String> DOC_EXTENSIONS = Set.of("txt", "rst", "xml", "adoc", "feature");

    private final GitIgnoreMatcher gitIgnore;

    /** @return the extensions of the files classified as {@link FileClassification#CODE} */
    public static Set<String> codeExtensions() {
        return CODE_EXTENSIONS;
    }

    /** @return the extensions of the files classified as {@link FileClassification#KB} */
    public static Set<String> kbExtensions() {
        return KB_EXTENSIONS;
    }

    public FileClassifier(GitIgnoreMatcher gitIgnore) {
        this.gitIgnore = gitIgnore;
    }

    public FileClassification classify(Path file) {
        if (gitIgnore.isIgnored(file)) {
            return FileClassification.IGNORE;
        }

        String extension = extensionOf(file);
        if (CODE_EXTENSIONS.contains(extension)) {
            return FileClassification.CODE;
        }
        if (KB_EXTENSIONS.contains(extension)) {
            return FileClassification.KB;
        }
        if (DOC_EXTENSIONS.contains(extension)) {
            return FileClassification.DOC;
        }
        return FileClassification.IGNORE;
    }

    private static String extensionOf(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}

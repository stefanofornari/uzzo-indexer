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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RepositoryClassifierTest {

    @Test
    void classifiesRecognizedCodeExtensionAsCode(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("Foo.java"), "class Foo {}");

        List<ClassifiedFile> result = classify(repo);

        assertEquals(FileClassification.CODE, classificationOf(result, repo.resolve("Foo.java")));
    }

    @Test
    void classifiesXmlFileAsDocumentation(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("pom.xml"), "<project/>");

        List<ClassifiedFile> result = classify(repo);

        assertEquals(FileClassification.DOC, classificationOf(result, repo.resolve("pom.xml")));
    }

    @Test
    void classifiesMarkdownFileAsKb(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("README.md"), "# Readme");

        List<ClassifiedFile> result = classify(repo);

        assertEquals(FileClassification.KB, classificationOf(result, repo.resolve("README.md")));
    }

    @Test
    void classifiesAsciiDocAndGherkinFilesAsDocumentation(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve("guide.adoc"), "= Guide");
        Files.writeString(repo.resolve("login.feature"), "Feature: Login");

        List<ClassifiedFile> result = classify(repo);

        assertEquals(FileClassification.DOC, classificationOf(result, repo.resolve("guide.adoc")));
        assertEquals(FileClassification.DOC, classificationOf(result, repo.resolve("login.feature")));
    }

    @Test
    void classifiesGitignoredFileAsIgnore(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve(".gitignore"), "*.class\n");
        Files.writeString(repo.resolve("Foo.class"), "binary");

        List<ClassifiedFile> result = classify(repo);

        assertEquals(FileClassification.IGNORE, classificationOf(result, repo.resolve("Foo.class")));
    }

    @Test
    void aBareGitignorePatternIgnoresMatchingFilesAtTheRootAndInSubdirectories(@TempDir Path repo) throws IOException {
        Files.writeString(repo.resolve(".gitignore"), "Secret.java\n*.gen.java\n");
        Files.createDirectories(repo.resolve("sub"));
        Files.writeString(repo.resolve("Secret.java"), "class Secret {}");
        Files.writeString(repo.resolve("sub/Secret.java"), "class Secret {}");
        Files.writeString(repo.resolve("Model.gen.java"), "class Model {}");
        Files.writeString(repo.resolve("Other.java"), "class Other {}");

        List<ClassifiedFile> result = classify(repo);

        assertEquals(FileClassification.IGNORE, classificationOf(result, repo.resolve("Secret.java")));
        assertEquals(FileClassification.IGNORE, classificationOf(result, repo.resolve("sub/Secret.java")));
        assertEquals(FileClassification.IGNORE, classificationOf(result, repo.resolve("Model.gen.java")));
        assertEquals(FileClassification.CODE, classificationOf(result, repo.resolve("Other.java")));
    }

    private static List<ClassifiedFile> classify(Path repo) throws IOException {
        GitIgnoreMatcher gitIgnore = GitIgnoreMatcher.forRoot(repo);
        FileClassifier classifier = new FileClassifier(gitIgnore);
        return new RepositoryClassifier(classifier).classify(repo);
    }

    private static FileClassification classificationOf(List<ClassifiedFile> files, Path target) {
        return files.stream()
                .filter(f -> f.path().equals(target))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No classification found for " + target))
                .classification();
    }
}

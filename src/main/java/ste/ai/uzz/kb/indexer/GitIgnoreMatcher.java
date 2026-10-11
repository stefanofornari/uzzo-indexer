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
package ste.ai.uzz.kb.indexer;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Matches files against the patterns in a repository's {@code .gitignore}.
 *
 * <p>This is a deliberately simplified matcher: it supports plain glob
 * patterns and directory-only patterns (trailing {@code /}), but not
 * negation ({@code !pattern}) or the full precedence rules of real
 * {@code .gitignore} semantics. Full gitignore compliance was judged out of
 * scope for this vertical slice; see notes.md.
 */
public final class GitIgnoreMatcher {

    private final Path root;
    private final List<PathMatcher> patterns;

    private GitIgnoreMatcher(Path root, List<PathMatcher> patterns) {
        this.root = root;
        this.patterns = patterns;
    }

    public static GitIgnoreMatcher forRoot(Path root) throws IOException {
        Path gitignore = root.resolve(".gitignore");
        if (!Files.exists(gitignore)) {
            return new GitIgnoreMatcher(root, List.of());
        }

        FileSystem fs = FileSystems.getDefault();
        List<PathMatcher> patterns = Files.readAllLines(gitignore).stream()
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .flatMap(line -> toGlobs(line).stream())
                .map(glob -> fs.getPathMatcher("glob:" + glob))
                .collect(Collectors.toList());
        return new GitIgnoreMatcher(root, patterns);
    }

    public boolean isIgnored(Path file) {
        Path relative = root.relativize(file);
        return patterns.stream().anyMatch(pattern -> pattern.matches(relative));
    }

    private static List<String> toGlobs(String pattern) {
        String glob = pattern.endsWith("/") ? pattern + "**" : pattern;
        // A pattern with no slash matches the name at any depth in the tree, the root included
        // ("**/" alone needs at least one directory above the name, so the bare form is added too).
        return glob.contains("/") ? List.of(glob) : List.of(glob, "**/" + glob);
    }
}

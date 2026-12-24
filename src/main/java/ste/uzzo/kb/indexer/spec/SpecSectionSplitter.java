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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Splits a Markdown specification document into heading-scoped sections, so
 * that each retrievable section carries its full heading path (e.g.
 * {@code "Authentication / Login / AC-3"}) rather than losing context once
 * separated from the rest of the document.
 *
 * <p>A section whose own text (after folding in any of its short children)
 * is shorter than {@link #MIN_SECTION_LENGTH} is not indexed standalone;
 * its text is merged into its parent section instead. Top-level headings
 * (those with no heading ancestor) are always indexed on their own, since
 * there is no section to fold them into.
 *
 * <p>This is a deliberately simple line-based ATX-heading parser (lines
 * starting with {@code #} through {@code ######}). It does not special-case
 * headings that appear inside fenced code blocks — see notes.md.
 */
public final class SpecSectionSplitter implements ste.uzzo.kb.indexer.pipeline.SpecSource {

    private static final int MIN_SECTION_LENGTH = 200;
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.*)$");

    @Override

    /**
     * @param repoRoot the repository root; section IDs use the file's path relative
     *                 to it, so same-named files in different directories never collide
     */
    public List<SpecSection> split(Path repoRoot, Path file) throws IOException {
        String relativePath = repoRoot.relativize(file).toString().replace('\\', '/');
        Node root = parse(Files.readString(file));
        List<SpecSection> sections = new ArrayList<>();
        for (Node topLevel : root.children) {
            emit(topLevel, List.of(), relativePath, sections);
        }
        return sections;
    }

    /** Builds the heading tree from raw Markdown text. */
    private Node parse(String content) {
        Node root = new Node(0, null, 0);
        Deque<Node> stack = new ArrayDeque<>();
        stack.push(root);

        String[] lines = content.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int lineNumber = i + 1;
            Matcher m = HEADING.matcher(line);
            if (m.matches()) {
                int level = m.group(1).length();
                String title = m.group(2).trim();
                while (stack.peek().level >= level) {
                    stack.pop();
                }
                Node node = new Node(level, title, lineNumber);
                stack.peek().children.add(node);
                stack.push(node);
                markLastLine(stack, lineNumber);
            } else {
                stack.peek().ownText.append(line).append('\n');
                if (!line.isBlank()) {
                    markLastLine(stack, lineNumber);
                }
            }
        }
        return root;
    }

    private static void markLastLine(Deque<Node> stack, int lineNumber) {
        for (Node node : stack) {
            node.lastLine = lineNumber;
        }
    }

    /**
     * Processes a node bottom-up: children are resolved first, any child
     * whose combined text is too short bubbles its text up into this node
     * instead of appearing in {@code sections}. Returns the text to bubble
     * to this node's own parent if this node is itself too short to stand
     * alone (only possible when {@code ancestorPath} is non-empty).
     */
    private String emit(Node node, List<String> ancestorPath, String path, List<SpecSection> sections) {
        List<String> currentPath = append(ancestorPath, node.title);
        StringBuilder combined = new StringBuilder(node.ownText.toString().strip());
        int firstChildSection = sections.size();

        for (Node child : node.children) {
            String bubbled = emit(child, currentPath, path, sections);
            if (bubbled != null) {
                if (!combined.isEmpty()) {
                    combined.append('\n');
                }
                combined.append(bubbled);
            }
        }

        String text = combined.toString().strip();
        boolean canFoldIntoParent = !ancestorPath.isEmpty();
        if (canFoldIntoParent && text.length() < MIN_SECTION_LENGTH) {
            return text;
        }

        int endLine = sections.stream().skip(firstChildSection)
                .mapToInt(SpecSection::startLine).min().orElse(node.lastLine + 1) - 1;
        sections.add(new SpecSection(idFor(path, currentPath), String.join(" / ", currentPath), text,
                node.startLine, endLine));
        return null;
    }

    private static List<String> append(List<String> path, String next) {
        List<String> result = new ArrayList<>(path);
        result.add(next);
        return result;
    }

    private static String idFor(String path, List<String> headingPath) {
        String slugPath = headingPath.stream().map(SpecSectionSplitter::slug).collect(Collectors.joining("/"));
        return "spec:" + path + "#" + slugPath;
    }

    private static String slug(String title) {
        return title.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }

    private static final class Node {
        final int level;
        final String title;
        final StringBuilder ownText = new StringBuilder();
        final List<Node> children = new ArrayList<>();
        final int startLine;
        int lastLine;

        Node(int level, String title, int startLine) {
            this.level = level;
            this.title = title;
            this.startLine = startLine;
            this.lastLine = startLine;
        }
    }
}

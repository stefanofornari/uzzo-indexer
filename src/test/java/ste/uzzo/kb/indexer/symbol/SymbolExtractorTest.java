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
package ste.uzzo.kb.indexer.symbol;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.javaparser.ParseProblemException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SymbolExtractorTest {

    @Test
    void documentedPublicMethodProducesItsOwnSymbolUnit(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Foo.java");
        Files.writeString(file, """
                package com.acme;
                public class Foo {
                    /** Issues an invoice. */
                    public String issue(int orderId) {
                        int n = orderId;
                        return "issued-" + n;
                    }
                }
                """);

        List<SymbolUnit> units = new SymbolExtractor().extract(repo, file);

        SymbolUnit method = find(units, "com.acme.Foo.issue").orElseThrow();
        assertEquals("method", method.kind());
        assertTrue(method.signature().contains("issue(int orderId)"), method.signature());
        assertEquals("Issues an invoice.", method.javadoc());
        assertEquals(4, method.startLine());
        assertEquals(7, method.endLine());
        assertTrue(find(units, "com.acme.Foo").isPresent(), "the class itself should also be a unit");
    }

    @Test
    void trivialGetterIsSkipped(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Foo.java");
        Files.writeString(file, """
                package com.acme;
                public class Foo {
                    private String name;
                    public String getName() {
                        return name;
                    }
                }
                """);

        List<SymbolUnit> units = new SymbolExtractor().extract(repo, file);

        assertTrue(find(units, "com.acme.Foo.getName").isEmpty(), "trivial getter should not be indexed");
        assertTrue(find(units, "com.acme.Foo").isPresent());
    }

    @Test
    void methodCallsAreCaptured(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Foo.java");
        Files.writeString(file, """
                package com.acme;
                public class Foo {
                    public void run() {
                        step1();
                        step2();
                    }
                    private void step1() { }
                    private void step2() { }
                }
                """);

        List<SymbolUnit> units = new SymbolExtractor().extract(repo, file);

        SymbolUnit run = find(units, "com.acme.Foo.run").orElseThrow();
        assertTrue(run.calls().contains("com.acme.Foo.step1"));
        assertTrue(run.calls().contains("com.acme.Foo.step2"));
    }

    @Test
    void unresolvedCallDoesNotFailIndexing(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Foo.java");
        Files.writeString(file, """
                package com.acme;
                import some.external.Logger;
                public class Foo {
                    public void run() {
                        Logger.log("hello");
                    }
                }
                """);

        List<SymbolUnit> units = new SymbolExtractor().extract(repo, file);

        SymbolUnit run = find(units, "com.acme.Foo.run").orElseThrow();
        assertTrue(run.calls().isEmpty(), "an unresolvable call should be omitted, not fail indexing");
    }

    @Test
    void modernJavaSyntaxProducesItsSymbols(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Order.java");
        Files.writeString(file, """
                package com.acme;
                public record Order(int id) {
                    public String describe(Object value) {
                        String text = \"""
                                hello
                                \""";
                        if (value instanceof String s) {
                            return switch (s) {
                                case "x" -> text;
                                default -> s;
                            };
                        }
                        return text;
                    }
                }
                """);

        List<SymbolUnit> units = new SymbolExtractor().extract(repo, file);

        assertTrue(find(units, "com.acme.Order").isPresent(), "the record itself should be indexed");
        assertTrue(find(units, "com.acme.Order.describe").isPresent(), "the method should be indexed");
    }

    @Test
    void brokenFileFailsWithItsPosition(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Broken.java");
        Files.writeString(file, """
                package com.acme;
                public class Broken {
                    void broken( {
                }
                """);

        ParseProblemException error = assertThrows(ParseProblemException.class,
                () -> new SymbolExtractor().extract(repo, file));

        assertTrue(error.getMessage().contains("(line 3,col"), error.getMessage());
    }

    @Test
    void nonUtf8FileStillFails(@TempDir Path repo) throws IOException {
        Path file = repo.resolve("Latin1.java");
        Files.write(file, new byte[]{(byte) 'c', (byte) 'l', (byte) 'a', (byte) 's', (byte) 's',
                (byte) ' ', (byte) 'X', (byte) ' ', (byte) '{', (byte) ' ', (byte) 0xe9, (byte) '}'});

        assertThrows(ParseProblemException.class, () -> new SymbolExtractor().extract(repo, file));
    }

    private static Optional<SymbolUnit> find(List<SymbolUnit> units, String fqn) {
        return units.stream().filter(u -> u.fqn().equals(fqn)).findFirst();
    }
}

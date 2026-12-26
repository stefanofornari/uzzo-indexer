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

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseProblemException;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithJavadoc;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.ast.stmt.Statement;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Parses a Java source file into one {@link SymbolUnit} per type, method and
 * constructor, so a single method can be retrieved without its whole file.
 * Trivial getters (no javadoc, no parameters, a lone {@code return field;})
 * are skipped as index noise.
 *
 * <p>Each method/constructor unit also records the fully qualified names of
 * methods it calls that could be resolved by simple-name matching against
 * every method declared in the same file. This is deliberately best-effort,
 * not full type resolution: a call to an unrelated method sharing the same
 * simple name can be a false positive, and a call to anything declared in
 * another file is currently never resolved. See notes.md.
 */
public final class SymbolExtractor implements ste.uzzo.kb.indexer.pipeline.SymbolSource {

    @Override    public List<SymbolUnit> extract(Path root, Path file) throws IOException {
        JavaParser parser = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.BLEEDING_EDGE));
        ParseResult<CompilationUnit> result = parser.parse(file);
        if (!result.isSuccessful()) {
            throw new ParseProblemException(result.getProblems());
        }
        CompilationUnit unit = result.getResult().orElseThrow();
        String relativePath = root.relativize(file).toString().replace('\\', '/');
        String packageName = unit.getPackageDeclaration().map(p -> p.getNameAsString()).orElse("");

        Map<String, String> methodFqnsByName = new HashMap<>();
        for (TypeDeclaration<?> type : unit.getTypes()) {
            collectMethodNames(type, packageName, methodFqnsByName);
        }

        List<SymbolUnit> symbols = new ArrayList<>();
        for (TypeDeclaration<?> type : unit.getTypes()) {
            visitType(type, packageName, relativePath, methodFqnsByName, symbols);
        }
        return symbols;
    }

    private void collectMethodNames(TypeDeclaration<?> type, String parentFqn, Map<String, String> out) {
        String fqn = parentFqn.isEmpty() ? type.getNameAsString() : parentFqn + "." + type.getNameAsString();
        for (BodyDeclaration<?> member : type.getMembers()) {
            if (member instanceof TypeDeclaration<?> nested) {
                collectMethodNames(nested, fqn, out);
            } else if (member instanceof MethodDeclaration method) {
                out.put(method.getNameAsString(), fqn + "." + method.getNameAsString());
            }
        }
    }

    private void visitType(TypeDeclaration<?> type, String parentFqn, String path,
                            Map<String, String> methodFqnsByName, List<SymbolUnit> out) {
        String fqn = parentFqn.isEmpty() ? type.getNameAsString() : parentFqn + "." + type.getNameAsString();
        String kind = kindOf(type);
        String signature = modifiers(type.getModifiers()) + kind + " " + type.getNameAsString();
        out.add(new SymbolUnit("sym:" + path + "#" + fqn, kind, fqn, signature,
                javadocOf(type), startLine(type), endLine(type), List.of()));

        for (BodyDeclaration<?> member : type.getMembers()) {
            if (member instanceof TypeDeclaration<?> nested) {
                visitType(nested, fqn, path, methodFqnsByName, out);
            } else if (member instanceof MethodDeclaration method) {
                if (!isTrivialGetter(method)) {
                    out.add(callable(method, "method", fqn, path, methodFqnsByName));
                }
            } else if (member instanceof ConstructorDeclaration constructor) {
                out.add(callable(constructor, "constructor", fqn, path, methodFqnsByName));
            }
        }
    }

    private SymbolUnit callable(CallableDeclaration<?> declaration, String kind, String typeFqn, String path,
                                 Map<String, String> methodFqnsByName) {
        String fqn = typeFqn + "." + declaration.getNameAsString();
        String parameterTypes = declaration.getParameters().stream()
                .map(p -> p.getType().asString())
                .collect(Collectors.joining(","));
        return new SymbolUnit("sym:" + path + "#" + fqn + "(" + parameterTypes + ")", kind, fqn,
                declaration.getDeclarationAsString(true, true, true),
                javadocOf((NodeWithJavadoc<?>) declaration), startLine(declaration), endLine(declaration),
                resolveCalls(declaration, methodFqnsByName));
    }

    private static List<String> resolveCalls(CallableDeclaration<?> declaration, Map<String, String> methodFqnsByName) {
        List<String> calls = new ArrayList<>();
        for (MethodCallExpr call : declaration.findAll(MethodCallExpr.class)) {
            String resolved = methodFqnsByName.get(call.getNameAsString());
            if (resolved != null && !calls.contains(resolved)) {
                calls.add(resolved);
            }
        }
        return calls;
    }

    private static boolean isTrivialGetter(MethodDeclaration method) {
        String name = method.getNameAsString();
        boolean getterName = name.startsWith("get") || name.startsWith("is");
        if (!getterName || method.getJavadoc().isPresent() || !method.getParameters().isEmpty()) {
            return false;
        }
        return method.getBody()
                .filter(body -> body.getStatements().size() == 1)
                .map(body -> body.getStatement(0))
                .map(SymbolExtractor::returnsFieldDirectly)
                .orElse(false);
    }

    private static boolean returnsFieldDirectly(Statement statement) {
        if (!(statement instanceof ReturnStmt returnStmt) || returnStmt.getExpression().isEmpty()) {
            return false;
        }
        var expression = returnStmt.getExpression().get();
        return expression instanceof NameExpr
                || (expression instanceof FieldAccessExpr access && access.getScope() instanceof ThisExpr);
    }

    private static String kindOf(TypeDeclaration<?> type) {
        if (type instanceof ClassOrInterfaceDeclaration declaration) {
            return declaration.isInterface() ? "interface" : "class";
        }
        return type instanceof EnumDeclaration ? "enum" : "type";
    }

    private static String modifiers(NodeList<Modifier> modifiers) {
        return modifiers.stream().map(m -> m.getKeyword().asString() + " ").collect(Collectors.joining());
    }

    private static String javadocOf(NodeWithJavadoc<?> node) {
        return node.getJavadoc().map(javadoc -> javadoc.getDescription().toText().strip()).orElse("");
    }

    private static int startLine(Node node) {
        return node.getRange().map(range -> range.begin.line).orElse(-1);
    }

    private static int endLine(Node node) {
        return node.getRange().map(range -> range.end.line).orElse(-1);
    }
}

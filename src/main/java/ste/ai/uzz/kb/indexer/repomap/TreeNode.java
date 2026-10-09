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
package ste.ai.uzz.kb.indexer.repomap;

import java.util.List;

/**
 * One node in the repository tree. A directory node has {@code isFile=false}
 * and non-empty {@code children}. A file node has {@code isFile=true} and no
 * children; {@code summarized} is the explicit, honest signal — a file with
 * no summary yet has {@code summarized=false} and an empty
 * {@code summaryLine}, never a guessed one.
 */
public record TreeNode(String name, boolean isFile, boolean summarized, String summaryLine, List<TreeNode> children) {
}

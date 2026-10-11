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

/**
 * Outcome of bringing the index in line with one file. {@code reason} explains a
 * {@link Status#FAILED} (and is empty for every other status).
 */
public record IndexFileResult(Status status, String reason) {

    public enum Status { INDEXED, UNCHANGED, REMOVED, IGNORED, FAILED }

    public static IndexFileResult of(Status status) {
        return new IndexFileResult(status, "");
    }

    public static IndexFileResult failed(String reason) {
        return new IndexFileResult(Status.FAILED, reason);
    }
}

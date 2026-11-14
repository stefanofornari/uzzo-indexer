# Notes — indexing/US-000001

- No `scope.md`/coding-standard/development-framework existed yet for this project at implementation time; followed standard Java 21 + JUnit 5 conventions instead of a project-specific standard. Revisit once those docs exist.
- `.gitignore` matching is deliberately simplified: glob patterns and directory-only (`trailing /`) patterns only — no `!negation` support, no full gitignore precedence rules. Sufficient for this story's acceptance criteria; full compliance deferred until something actually needs it.
- `.md` / `.adoc` / `.feature` are mapped to `SPEC`, not `DOC` — this project's own specs (scope.md, user stories, coding standards) are all Markdown, so treating Markdown as documentation-only would misclassify the project's actual spec files. `.txt` / `.rst` are mapped to `DOC`.
- No `pom.xml` yet: this sandbox has no Maven Central access, so the build/tests were verified with `javac` + JUnit Platform Console Standalone (JUnit installed from the Ubuntu apt archive). Source layout follows standard Maven conventions (`src/main/java`, `src/test/java`) so a `pom.xml` can be added later without restructuring.

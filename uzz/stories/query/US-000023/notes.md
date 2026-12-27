# Notes for US-000023

- Reported from Viber: `FetchSnippet` was called with `spec:uzz/stories/storyeditor/US-000066/US-000066.md` and failed with "no document with id", although the story was indexed. Section ids always carry a `#<slug/path>` anchor, and the LLM had no way to learn it: `Outline` returned only symbols and answered "no symbols" for markdown files.
- The slug path cannot be rebuilt reliably by the LLM: short sections are merged into their parent (`MIN_SECTION_LENGTH`), so the ids must come from a tool.
- The first line of a section is capped because a paragraph with no line breaks is a single line, which would bring the whole text into the outline.

### Keywords
- outline
- kb-section
- fetch-snippet

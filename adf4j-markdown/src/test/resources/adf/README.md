# ADF Test Resources

`ConversionGoldenTests` drives everything here. The inputs live in `adf4j-core/src/test/resources/adf`, which this module reads too.

- `spec/**/*.json` are ADF fixtures there: one canonical input per feature under `inline/`, `marks/` and `nodes/`, plus larger real-world and regression payloads at the top level. The `*.md` of the same name here holds the fixture's default Markdown body in readable form.
- `corpus.tsv` holds, there too, off-spec inputs that a producer plausibly sends, one `name<TAB>json` per line.
- `golden/<preset>.txt` holds everything observable about each case under one option preset: body, diagnostics with impact, path and details, unresolved dependencies, metadata and excerpts. Non-default presets list only the cases that differ from `defaults`.

To accept an intended change, run `./mvnw -pl adf4j-markdown -am test -Dtest=ConversionGoldenTests -Dsurefire.failIfNoSpecifiedTests=false -Dadf4j.updateGoldens=true` and review the diff.

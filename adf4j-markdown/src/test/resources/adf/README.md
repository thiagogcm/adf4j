# ADF Test Resources

`ConversionGoldenTests` drives everything here. The inputs live in `adf4j-core/src/test/resources/adf`, which this module reads too.

- `spec/**/*.json` are ADF fixtures there: one canonical input per feature under `inline/`, `marks/` and `nodes/`, plus larger real-world and regression payloads at the top level. The `*.md` of the same name here holds the fixture's default Markdown body in readable form.
- `corpus.tsv` holds, there too, off-spec and hostile inputs, one `name<TAB>json` per line.
- `golden/<preset>.txt` pins everything observable about each case under one option preset: body, diagnostics with impact, path and details, unresolved dependencies, metadata, excerpts, and whether the written document conforms to the ADF schema (`schema: off-schema` marks fixtures that model product tolerance beyond it). Non-default presets list only the cases that differ from `defaults`.

To accept an intended change, run `./mvnw -pl adf4j-markdown -am test -Dtest=ConversionGoldenTests -Dsurefire.failIfNoSpecifiedTests=false -Dadf4j.updateGoldens=true` and review the diff.

# Agent guide

## Build and test
* Java 25, Gradle wrapper. `./gradlew build` compiles and runs every unit test.
* Single test: `./gradlew :extractor:test --tests '<pattern>'`.
* Tests tagged `live` need a dedicated server. `-Dlive=true -Dbds.dir=<server dir>` runs them. `ScriptDumpIT` and `HeadlessClientIT` also refresh the fixtures in `extractor/src/test/resources`. `LiveVerifierIT` also needs `-Dverify.output=<output dir>`.

## Layout
* `api` has output writers (`JsonWriter`, `NbtWriter`, `Manifest`) and block state types (`BlockState`, `BlockPalette`, `StateHash`, `NameHash`).
* `extractor/bds` resolves, installs and runs the dedicated server.
* `extractor/source` reads raw data from the server docs, the script dump (HTTP from a behavior pack) and the network capture.
* `extractor/generator` has one `Generator` per output file, all listed in `Generators.all()` sorted by path.
* Output goes under `gamedata/` and `mappings/` plus `manifest.json`. Files no source can produce are listed in `GeneratorRunner.SKIPPED`.

## Rules
* Output must be byte exact. Any generator change comes with a test that asserts exact bytes or the exact NBT tree, key order included.
* Never hardcode data the server can give. The only bundled table is `biome_java_names.json`.
* Every class has a short javadoc with `@author` and `@since dd/MM/yy`. Keep existing authors.
* No comments unless the code needs one, short and plain.
* No dashes as punctuation and no colons or semicolons inside sentences in comments and docs.
* Describe behavior on its own terms, do not name other projects in code, comments or tests.
* Commit titles are one imperative sentence in sentence case with no prefix.

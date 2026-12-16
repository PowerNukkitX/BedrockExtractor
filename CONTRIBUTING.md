# Contributing

Thanks for helping out. Bug reports, data fixes and code are all welcome.

## Reporting a problem
Open an issue with the game version, the file that looks wrong and what you expected instead. If a value differs from what the game does, say how you checked it.

## Building
You need Java 25. Linux is required to run the dedicated server.

```sh
./gradlew build
```

Tests tagged `live` start a real dedicated server and are skipped by default. Run them with a server installed somewhere:

```sh
./gradlew :extractor:test -Dlive=true -Dbds.dir=/path/to/server
```

## Project layout
* `api` holds the output writers and the block state types.
* `extractor` downloads and runs the server and turns what it reads into files.
  * `source` reads raw data. `docs` from the server's generated documentation, `script` from a behavior pack script, `network` from a headless client.
  * `generator` writes one output file per class.

## Pull requests
* Keep a pull request to one change. Unrelated cleanups go in their own.
* Every change to a generated file needs a test that checks the exact output.
* Run `./gradlew build` before pushing.
* Commit titles are short imperative sentences, like `Fix wildcard aux value in recipes`.

## Code style
* Match the code around you.
* Every class gets a short javadoc with `@author` and `@since` (the creation date as `dd/MM/yy`).
* Comments only where the code cannot speak for itself, like a protocol quirk.
* Describe behavior on its own terms in code and docs.

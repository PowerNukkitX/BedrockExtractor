<h1 align="center">BedrockExtractor</h1>

<p align="center">
  <b>Game data straight from the Minecraft: Bedrock Edition dedicated server</b>
</p>

<p align="center">
  <a href="https://github.com/PowerNukkitX/BedrockExtractor/actions/workflows/ci.yml"><img src="https://github.com/PowerNukkitX/BedrockExtractor/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="https://github.com/PowerNukkitX/BedrockExtractor/releases/latest"><img src="https://img.shields.io/github/v/release/PowerNukkitX/BedrockExtractor" alt="Latest release"></a>
</p>

BedrockExtractor downloads the official dedicated server, runs it, joins it with a headless client and reads everything a server software needs. Block palette, items, recipes, creative inventory, biomes, tags and more, written as plain JSON and NBT files.

## Getting the data
Every release on the [releases page](https://github.com/PowerNukkitX/BedrockExtractor/releases) holds the files for one game version, each as its own asset. Files from `gamedata/` keep their name, files from other folders get the folder as a prefix, like `mappings_biomes.json`. Releases are made automatically when a new server build comes out. Preview builds are published as pre-releases.

`manifest.json` in each release lists every file with its SHA-256, the server build it came from and the protocol version.

The same files are pushed to the GitHub Container Registry as a data only image, with everything under `/data`. Tags are the release tag, the full server build, `latest` for stable and `preview` for preview builds.

```dockerfile
COPY --from=ghcr.io/powernukkitx/bedrockextractor-data:latest /data/gamedata /app/gamedata
```

## Running it yourself
You need Java 25 and Linux (the dedicated server only ships for Linux and Windows, the extractor runs the Linux build).

```sh
./gradlew :extractor:run --args="extract --output=generated"
```

Run `./gradlew :extractor:run --args="resolve"` to see which server version would be used.

## Contributing
See [CONTRIBUTING.md](CONTRIBUTING.md). Questions and bug reports go to the [issue tracker](https://github.com/PowerNukkitX/BedrockExtractor/issues).

## Disclaimer
BedrockExtractor is not affiliated with Mojang or Microsoft. Minecraft is a trademark of Mojang Synergies AB.

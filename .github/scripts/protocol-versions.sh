#!/usr/bin/env bash
set -euo pipefail

upstream=https://github.com/Mojang/bedrock-protocol-docs.git
pattern='^v[0-9]+\.[0-9]+\.[0-9]+(-preview\.[0-9]+)?$'
if [[ ${1:-} == --list || ${1:-} == --from ]]; then
  [[ $2 =~ $pattern ]] || exit 2
  tags=$(git ls-remote --tags --refs "$upstream" | cut -d/ -f3 | grep -E "$pattern" |
    awk '{print ($0 ~ /-preview/ ? $0 : $0 "-stable"), $0}' | sort -V |
    awk -v start="$2" '$2 == start {found=1} found {print $2} END {exit !found}')
  if [[ $1 == --list ]]; then
    echo "$tags"
    exit
  fi
  mapfile -t versions <<< "$tags"
else
  (( $# )) || exit 2
  versions=("$@")
fi

: "${PROTOCOL_VERSIONS_DIR:?Set the output directory}"
mkdir -p "$PROTOCOL_VERSIONS_DIR"
output=$(realpath "$PROTOCOL_VERSIONS_DIR")
cd "$(dirname "$0")/../.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
extractor=""
for tag in "${versions[@]}"; do
  [[ $tag =~ $pattern ]] || exit 2
  [[ -f "$output/$tag/index.json" ]] && continue
  if [[ -z $extractor ]]; then
    ./gradlew :extractor:installDist
    extractor=extractor/build/install/extractor/bin/extractor
  fi
  echo "Generating $tag"
  git -c advice.detachedHead=false clone --quiet --depth 1 --branch "$tag" "$upstream" "$work/$tag"
  if ! "$extractor" protocol --schemas="$work/$tag/json" --output="$work/$tag/docs" 2>"$work/error"; then
    echo "::warning::Skipping $tag because extraction failed. $(head -n 1 "$work/error" | cut -c1-300)" >&2
    continue
  fi
  mkdir -p "$output/$tag"
  mv "$work/$tag/docs/"* "$output/$tag/"
done

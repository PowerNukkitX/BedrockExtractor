#!/usr/bin/env bash
# Release assets are flat, so every output path in the manifest maps to one asset name.
# gamedata/<file> becomes <file>, any other path has its slashes turned into underscores.
#
#   release-assets.sh stage <output dir> <stage dir>
#   release-assets.sh restore <asset dir> <target dir>
set -euo pipefail

asset_name() {
  local path="$1"
  path="${path#gamedata/}"
  printf '%s\n' "${path//\//_}"
}

paths() {
  jq -r '.sha256 // {} | keys[]' "$1"
}

if [ "$#" -ne 3 ]; then
  echo "Usage: $0 stage <output dir> <stage dir> | restore <asset dir> <target dir>" >&2
  exit 2
fi

mode="$1"
from="$2"
to="$3"
manifest="${from}/manifest.json"

if [ "${mode}" != "stage" ] && [ "${mode}" != "restore" ]; then
  echo "Unknown mode: ${mode}" >&2
  exit 2
fi

if [ ! -f "${manifest}" ]; then
  echo "Manifest file not found: ${manifest}" >&2
  exit 2
fi

mkdir -p "${to}"
declare -A seen=()
while IFS= read -r path; do
  name="$(asset_name "${path}")"
  if [ -n "${seen[${name}]:-}" ] || [ "${name}" = "manifest.json" ]; then
    echo "Asset name clash: ${path} and ${seen[${name}]:-manifest.json} both map to ${name}" >&2
    exit 1
  fi
  seen["${name}"]="${path}"
  if [ "${mode}" = "stage" ]; then
    cp "${from}/${path}" "${to}/${name}"
  else
    mkdir -p "$(dirname "${to}/${path}")"
    cp "${from}/${name}" "${to}/${path}"
  fi
done < <(paths "${manifest}")
cp "${manifest}" "${to}/manifest.json"

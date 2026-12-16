#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 2 ] || [ "$#" -gt 3 ]; then
  echo "Usage: $0 <resolved-version> <tag> [new-manifest-path]" >&2
  exit 2
fi

version="$1"
tag="$2"
new_manifest="${3:-}"

if [ -z "$version" ] || [ -z "$tag" ]; then
  echo "Version and tag must be non empty" >&2
  exit 2
fi

if [ -n "$new_manifest" ] && [ ! -f "$new_manifest" ]; then
  echo "Manifest file not found: $new_manifest" >&2
  exit 2
fi

if ! assets_json="$(gh release view "$tag" --json assets 2>/dev/null)"; then
  echo "action=create"
  exit 0
fi

has_manifest="$(printf '%s\n' "$assets_json" | jq -r '(.assets // []) | any(.name == "manifest.json")')"
if [ "$has_manifest" != "true" ]; then
  echo "action=update"
  exit 0
fi

tmpdir="$(mktemp -d)"
trap 'rm -rf "$tmpdir"' EXIT

gh release download "$tag" --pattern "manifest.json" --dir "$tmpdir" >/dev/null
old_manifest="$tmpdir/manifest.json"

old_version="$(jq -r '.bdsVersion // ""' "$old_manifest")"
if [ "$old_version" = "$version" ]; then
  echo "action=skip"
  exit 0
fi

if [ -z "$new_manifest" ]; then
  echo "action=update"
  exit 0
fi

old_hashes="$(jq -S -c '.sha256 // {}' "$old_manifest")"
new_hashes="$(jq -S -c '.sha256 // {}' "$new_manifest")"
if [ "$old_hashes" = "$new_hashes" ]; then
  echo "action=skip"
else
  echo "action=update"
fi

#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 2 ] || [ "$#" -gt 3 ]; then
  echo "Usage: $0 <generated dir> stable|preview [schema dir]" >&2
  exit 2
fi

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
output="$(cd "$1" && pwd)"
channel="$2"
manifest="${output}/manifest.json"
build="$(jq -er '.bdsVersion | strings' "${manifest}")"
protocol="$(jq -er '.protocol | numbers' "${manifest}")"
if [[ ! "${build}" =~ ^[0-9]+(\.[0-9]+){2,3}$ ]]; then
  echo "Invalid BDS build ${build}" >&2
  exit 2
fi

case "${channel}" in
  stable) tag="v${build%.*}" ;;
  preview) tag="v${build%.*}-preview.${build##*.}" ;;
  *) echo "Unknown channel ${channel}" >&2; exit 2 ;;
esac

work="$(mktemp -d)"
trap 'rm -rf "${work}"' EXIT
if [ "$#" -eq 3 ]; then
  schemas="$(cd "$3" && pwd)"
else
  upstream="https://github.com/Mojang/bedrock-protocol-docs.git"
  code=0
  git ls-remote --exit-code --refs "${upstream}" "refs/tags/${tag}" >/dev/null || code=$?
  if [ "${code}" -eq 2 ]; then
    echo "No official protocol schemas for ${tag}. Skipping the protocol archive." >&2
    exit 0
  elif [ "${code}" -ne 0 ]; then
    exit "${code}"
  fi
  git -c advice.detachedHead=false clone --quiet --depth 1 --branch "${tag}" "${upstream}" "${work}/schemas"
  schemas="${work}/schemas/json"
fi

docs="${work}/protocol"
cd "${root}"
./gradlew :extractor:run --args="protocol \"--schemas=${schemas}\" \"--output=${docs}\""
if ! jq -e --argjson protocol "${protocol}" '.protocol == $protocol' "${docs}/index.json" >/dev/null; then
  echo "Protocol schemas for ${tag} do not match BDS network protocol ${protocol}" >&2
  exit 1
fi

asset="protocol-docs.tar.gz"
tar --sort=name --mtime=@0 --owner=0 --group=0 --numeric-owner --mode='u+rwX,go+rX,go-w' \
  -C "${docs}" -cf - index.json packets enums structs | gzip -n > "${work}/${asset}"
sha="$(sha256sum "${work}/${asset}" | cut -d ' ' -f 1)"
jq --arg asset "${asset}" --arg sha "${sha}" '.sha256[$asset] = $sha | .sha256 |= (to_entries | sort_by(.key) | from_entries)' \
  "${manifest}" > "${work}/manifest.json"
mv "${work}/${asset}" "${output}/${asset}"
mv "${work}/manifest.json" "${manifest}"

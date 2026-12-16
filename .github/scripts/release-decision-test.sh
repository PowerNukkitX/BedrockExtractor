#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DECISION_SCRIPT="${SCRIPT_DIR}/release-decision.sh"

TMP_ROOT="$(mktemp -d)"
trap 'rm -rf "${TMP_ROOT}"' EXIT

STUB_BIN="${TMP_ROOT}/bin"
mkdir -p "${STUB_BIN}"

cat > "${STUB_BIN}/gh" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail

if [ "${1:-}" != "release" ]; then
  echo "unexpected gh command: $*" >&2
  exit 99
fi
shift

subcmd="${1:-}"
shift || true

case "${subcmd}" in
  view)
    tag="${1:-}"
    shift || true
    if [ "${tag}" != "${FAKE_GH_EXPECTED_TAG:-}" ]; then
      echo "unexpected tag: ${tag}" >&2
      exit 99
    fi
    if [ "${1:-}" != "--json" ] || [ "${2:-}" != "assets" ]; then
      echo "unexpected view args: $*" >&2
      exit 99
    fi
    if [ "${FAKE_GH_MODE:-}" = "missing" ]; then
      echo "release not found" >&2
      exit 1
    fi
    if [ "${FAKE_GH_MODE:-}" = "no_manifest" ]; then
      printf '{"assets":[{"name":"gamedata.zip"}]}\n'
      exit 0
    fi
    printf '{"assets":[{"name":"gamedata.zip"},{"name":"manifest.json"}]}\n'
    ;;
  download)
    tag="${1:-}"
    shift || true
    if [ "${tag}" != "${FAKE_GH_EXPECTED_TAG:-}" ]; then
      echo "unexpected tag: ${tag}" >&2
      exit 99
    fi
    if [ "${FAKE_GH_MODE:-}" = "missing" ] || [ "${FAKE_GH_MODE:-}" = "no_manifest" ]; then
      echo "download should not be called in mode ${FAKE_GH_MODE}" >&2
      exit 99
    fi
    pattern=""
    dir="."
    while [ "$#" -gt 0 ]; do
      case "$1" in
        --pattern|-p)
          pattern="${2:-}"
          shift 2
          ;;
        --dir|-D)
          dir="${2:-}"
          shift 2
          ;;
        *)
          echo "unexpected download arg: $1" >&2
          exit 99
          ;;
      esac
    done
    if [ "${pattern}" != "manifest.json" ]; then
      echo "unexpected pattern: ${pattern}" >&2
      exit 99
    fi
    cp "${FAKE_GH_MANIFEST}" "${dir}/manifest.json"
    ;;
  *)
    echo "unexpected gh release subcommand: ${subcmd}" >&2
    exit 99
    ;;
esac
EOF
chmod +x "${STUB_BIN}/gh"

OLD_MANIFEST="${TMP_ROOT}/old-manifest.json"
cat > "${OLD_MANIFEST}" <<'EOF'
{
  "bdsVersion": "1.26.70.1",
  "releaseTag": "1.26.70",
  "protocol": 900,
  "sha256": {
    "gamedata/block_palette.nbt": "aaaa",
    "mappings/biomes.json": "bbbb"
  },
  "skipped": []
}
EOF

NEW_DIFF_MANIFEST="${TMP_ROOT}/new-diff-manifest.json"
cat > "${NEW_DIFF_MANIFEST}" <<'EOF'
{
  "bdsVersion": "1.26.71.1",
  "releaseTag": "1.26.70",
  "protocol": 900,
  "sha256": {
    "gamedata/block_palette.nbt": "cccc",
    "mappings/biomes.json": "bbbb"
  },
  "skipped": []
}
EOF

NEW_SAME_MANIFEST="${TMP_ROOT}/new-same-manifest.json"
cat > "${NEW_SAME_MANIFEST}" <<'EOF'
{
  "bdsVersion": "1.26.71.1",
  "releaseTag": "1.26.70",
  "protocol": 900,
  "sha256": {
    "mappings/biomes.json": "bbbb",
    "gamedata/block_palette.nbt": "aaaa"
  },
  "skipped": []
}
EOF

failures=0

assert_decision() {
  local name="$1"
  local expected="$2"
  local mode="$3"
  shift 3

  local actual
  if ! actual="$(PATH="${STUB_BIN}:${PATH}" \
      FAKE_GH_MODE="${mode}" \
      FAKE_GH_EXPECTED_TAG="1.26.70" \
      FAKE_GH_MANIFEST="${OLD_MANIFEST}" \
      "${DECISION_SCRIPT}" "$@")"; then
    echo "FAIL ${name} (script exited non zero)"
    failures=$((failures + 1))
    return
  fi

  if [ "${actual}" = "${expected}" ]; then
    echo "PASS ${name}: ${actual}"
  else
    echo "FAIL ${name}: expected '${expected}', got '${actual}'"
    failures=$((failures + 1))
  fi
}

assert_exit_code() {
  local name="$1"
  local expected_code="$2"
  shift 2

  local code=0
  "${DECISION_SCRIPT}" "$@" >/dev/null 2>&1 || code=$?
  if [ "${code}" -eq "${expected_code}" ]; then
    echo "PASS ${name}: exit ${code}"
  else
    echo "FAIL ${name}: expected exit ${expected_code}, got ${code}"
    failures=$((failures + 1))
  fi
}

assert_decision "no_release_gives_create" "action=create" "missing" "1.26.70.1" "1.26.70"
assert_decision "no_release_with_manifest_gives_create" "action=create" "missing" "1.26.70.1" "1.26.70" "${NEW_DIFF_MANIFEST}"
assert_decision "same_bds_version_gives_skip" "action=skip" "exists" "1.26.70.1" "1.26.70"
assert_decision "same_bds_version_with_manifest_gives_skip" "action=skip" "exists" "1.26.70.1" "1.26.70" "${NEW_DIFF_MANIFEST}"
assert_decision "different_bds_version_precheck_gives_update" "action=update" "exists" "1.26.71.1" "1.26.70"
assert_decision "different_bds_version_different_hashes_gives_update" "action=update" "exists" "1.26.71.1" "1.26.70" "${NEW_DIFF_MANIFEST}"
assert_decision "different_bds_version_identical_hashes_gives_skip" "action=skip" "exists" "1.26.71.1" "1.26.70" "${NEW_SAME_MANIFEST}"
assert_decision "existing_release_without_manifest_gives_update" "action=update" "no_manifest" "1.26.70.1" "1.26.70"
assert_exit_code "missing_args_exits_2" 2 "1.26.70.1"
assert_exit_code "missing_manifest_file_exits_2" 2 "1.26.71.1" "1.26.70" "${TMP_ROOT}/does-not-exist.json"

if [ "${failures}" -ne 0 ]; then
  echo "${failures} test(s) failed" >&2
  exit 1
fi

echo "All tests passed"

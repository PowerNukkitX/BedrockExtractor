#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ASSETS_SCRIPT="${SCRIPT_DIR}/release-assets.sh"

TMP_ROOT="$(mktemp -d)"
trap 'rm -rf "${TMP_ROOT}"' EXIT

failures=0

pass() {
  echo "PASS $1"
}

fail() {
  echo "FAIL $1: $2"
  failures=$((failures + 1))
}

assert_exit_code() {
  local name="$1"
  local expected_code="$2"
  shift 2

  local code=0
  "${ASSETS_SCRIPT}" "$@" >/dev/null 2>&1 || code=$?
  if [ "${code}" -eq "${expected_code}" ]; then
    pass "${name}: exit ${code}"
  else
    fail "${name}" "expected exit ${expected_code}, got ${code}"
  fi
}

SOURCE_DIR="${TMP_ROOT}/output"
mkdir -p "${SOURCE_DIR}/gamedata/nested" "${SOURCE_DIR}/mappings"
printf '\x00\x01\x02\xffblock-palette\n' > "${SOURCE_DIR}/gamedata/block_palette.nbt"
printf '{"nested":true}\n' > "${SOURCE_DIR}/gamedata/nested/items.json"
printf '{"biomes":["plains"]}\n' > "${SOURCE_DIR}/mappings/biomes.json"
cat > "${SOURCE_DIR}/manifest.json" <<'EOF'
{
  "bdsVersion": "1.26.70.1",
  "releaseTag": "1.26.70",
  "protocol": 2259,
  "sha256": {
    "gamedata/block_palette.nbt": "aaaa",
    "gamedata/nested/items.json": "bbbb",
    "mappings/biomes.json": "cccc"
  },
  "skipped": []
}
EOF

STAGE_DIR="${TMP_ROOT}/stage"
if "${ASSETS_SCRIPT}" stage "${SOURCE_DIR}" "${STAGE_DIR}"; then
  expected_files="$(printf 'block_palette.nbt\nmanifest.json\nmappings_biomes.json\nnested_items.json')"
  actual_files="$(find "${STAGE_DIR}" -mindepth 1 -printf '%P\n' | sort)"
  if [ "${actual_files}" != "${expected_files}" ]; then
    fail "stage_flattens_paths_and_copies_manifest" "unexpected staged files: ${actual_files}"
  elif ! cmp -s "${SOURCE_DIR}/gamedata/block_palette.nbt" "${STAGE_DIR}/block_palette.nbt"; then
    fail "stage_flattens_paths_and_copies_manifest" "block_palette.nbt contents differ"
  elif ! cmp -s "${SOURCE_DIR}/gamedata/nested/items.json" "${STAGE_DIR}/nested_items.json"; then
    fail "stage_flattens_paths_and_copies_manifest" "nested_items.json contents differ"
  elif ! cmp -s "${SOURCE_DIR}/mappings/biomes.json" "${STAGE_DIR}/mappings_biomes.json"; then
    fail "stage_flattens_paths_and_copies_manifest" "mappings_biomes.json contents differ"
  elif ! cmp -s "${SOURCE_DIR}/manifest.json" "${STAGE_DIR}/manifest.json"; then
    fail "stage_flattens_paths_and_copies_manifest" "manifest.json contents differ"
  else
    pass "stage_flattens_paths_and_copies_manifest"
  fi
else
  fail "stage_flattens_paths_and_copies_manifest" "stage exited non zero"
fi

RESTORE_DIR="${TMP_ROOT}/restored"
if "${ASSETS_SCRIPT}" restore "${STAGE_DIR}" "${RESTORE_DIR}"; then
  if diff -r "${SOURCE_DIR}" "${RESTORE_DIR}" >/dev/null 2>&1; then
    pass "stage_then_restore_roundtrip_matches_original"
  else
    fail "stage_then_restore_roundtrip_matches_original" "restored tree differs from original"
  fi
else
  fail "stage_then_restore_roundtrip_matches_original" "restore exited non zero"
fi

CLASH_DIR="${TMP_ROOT}/clash"
mkdir -p "${CLASH_DIR}/gamedata" "${CLASH_DIR}/mappings"
printf '{"from":"gamedata"}\n' > "${CLASH_DIR}/gamedata/mappings_x.json"
printf '{"from":"mappings"}\n' > "${CLASH_DIR}/mappings/x.json"
cat > "${CLASH_DIR}/manifest.json" <<'EOF'
{
  "sha256": {
    "gamedata/mappings_x.json": "1111",
    "mappings/x.json": "2222"
  }
}
EOF
assert_exit_code "clash_gamedata_mappings_x_and_mappings_x_exits_1" 1 stage "${CLASH_DIR}" "${TMP_ROOT}/clash_stage"

MANIFEST_CLASH_DIR="${TMP_ROOT}/manifest_clash"
mkdir -p "${MANIFEST_CLASH_DIR}/gamedata"
printf '{}\n' > "${MANIFEST_CLASH_DIR}/gamedata/manifest.json"
cat > "${MANIFEST_CLASH_DIR}/manifest.json" <<'EOF'
{
  "sha256": {
    "gamedata/manifest.json": "3333"
  }
}
EOF
assert_exit_code "clash_with_manifest_json_exits_1" 1 stage "${MANIFEST_CLASH_DIR}" "${TMP_ROOT}/manifest_clash_stage"

EMPTY_DIR="${TMP_ROOT}/empty"
mkdir -p "${EMPTY_DIR}"
assert_exit_code "missing_manifest_stage_exits_2" 2 stage "${EMPTY_DIR}" "${TMP_ROOT}/missing_stage"
assert_exit_code "missing_manifest_restore_exits_2" 2 restore "${EMPTY_DIR}" "${TMP_ROOT}/missing_restore"

assert_exit_code "unknown_mode_exits_2" 2 bogus "${SOURCE_DIR}" "${TMP_ROOT}/bogus_out"
assert_exit_code "missing_args_exits_2" 2 stage "${SOURCE_DIR}"

if [ "${failures}" -ne 0 ]; then
  echo "${failures} test(s) failed" >&2
  exit 1
fi

echo "All tests passed"

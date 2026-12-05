#!/usr/bin/env bash
set -euo pipefail

# Configuration-only recovery: never retry compilation, tests or signing here.
if (( $# == 0 )); then
  printf 'usage: %s GRADLE_LAUNCHER [ARG ...]\n' "$0" >&2
  exit 2
fi

log=$(mktemp)
trap 'rm -f "$log"' EXIT

set +e
"$@" --no-configuration-cache help 2>&1 | tee "$log"
statuses=("${PIPESTATUS[@]}")
set -e
if (( statuses[1] != 0 )); then
  exit "${statuses[1]}"
fi
if (( statuses[0] == 0 )); then
  exit 0
fi

# Gradle sometimes reports a missing marker without the underlying repository
# HTTP status. Refresh once for the known catalog plugins, not arbitrary IDs.
if ! grep -Eq "^Plugin \\[id: '(org\\.jetbrains\\.kotlin\\.(jvm|plugin\\.compose)|org\\.jetbrains\\.compose|com\\.android\\.(application|library))', version: '[^']+'(, apply: false)?\\] was not found|Received status code (429|502|503|504)|HTTP/[0-9.]+ (429|502|503|504)" "$log"; then
  exit "${statuses[0]}"
fi

printf 'ci: dependency configuration failed; refreshing metadata once with --info\n' >&2
"$@" --no-configuration-cache --refresh-dependencies --info help

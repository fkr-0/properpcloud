#!/usr/bin/env bash
set -euo pipefail

# Retry only documented transient dependency-repository responses, never test failures.
if (( $# == 0 )); then
  printf "usage: %s COMMAND [ARG ...]\n" "$0" >&2
  exit 2
fi

retry_delay="${PROPERPCLOUD_CI_RETRY_DELAY_SECONDS:-30}"
if [[ ! "$retry_delay" =~ ^[0-9]+$ ]]; then
  printf "ci: retry delay must be a non-negative integer\n" >&2
  exit 2
fi

ci_log=$(mktemp)
trap 'rm -f "$ci_log"' EXIT

for attempt in 1 2 3; do
  set +e
  "$@" 2>&1 | tee "$ci_log"
  statuses=("${PIPESTATUS[@]}")
  set -e

  if (( statuses[1] != 0 )); then
    exit "${statuses[1]}"
  fi
  if (( statuses[0] == 0 )); then
    exit 0
  fi
  if (( attempt == 3 )) || ! grep -Eq "Received status code (429|503)|HTTP/[0-9.]+ (429|503)" "$ci_log"; then
    exit "${statuses[0]}"
  fi

  printf "ci: transient dependency HTTP failure; retrying command (attempt %d/3)\n" "$((attempt + 1))" >&2
  sleep "$retry_delay"
done

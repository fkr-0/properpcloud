#!/usr/bin/env bash
set -euo pipefail

version="${ROBOLECTRIC_ANDROID_ALL_VERSION:-16-robolectric-13921718-2-i7}"
expected_sha256="${ROBOLECTRIC_ANDROID_ALL_SHA256:-1dbb8f78966631f0483b7e625f279c3b33931de573660645fb2c41d130732a9b}"
artifact="android-all-instrumented-${version}.jar"
destination="${ROBOLECTRIC_CACHE_DIR:-$PWD/.cache/robolectric}/${artifact}"
artifact_path="org/robolectric/android-all-instrumented/${version}/${artifact}"
# Maven Central endpoints and Google mirror can fail independently.
# Every download must match the same immutable pinned checksum.
central_urls=("https://repo.maven.apache.org/maven2" "https://repo1.maven.org/maven2" "https://maven-central.storage-download.googleapis.com/maven2")

mkdir -p "$(dirname "$destination")"

if [[ -f "$destination" ]] && echo "${expected_sha256}  ${destination}" | sha256sum --check --strict --status; then
  printf 'Robolectric runtime cache verified: %s\n' "$destination"
  exit 0
fi

rm -f "$destination"
partial="${destination}.part"

download_from() {
  local url="$1"
  if command -v aria2c >/dev/null 2>&1; then
    aria2c \
      --allow-overwrite=true \
      --auto-file-renaming=false \
      --continue=true \
      --file-allocation=none \
      --max-connection-per-server=2 \
      --max-tries=8 \
      --min-split-size=1M \
      --retry-wait=2 \
      --split=2 \
      --dir "$(dirname "$partial")" \
      --out "$(basename "$partial")" \
      "$url"
  else
    curl \
      --continue-at - \
      --fail \
      --location \
      --retry 8 \
      --retry-delay 2 \
      --output "$partial" \
      "$url"
  fi
}

for central_url in "${central_urls[@]}"; do
  if download_from "${central_url}/${artifact_path}" && \
    echo "${expected_sha256}  ${partial}" | sha256sum --check --strict --status; then
    mv "$partial" "$destination"
    rm -f "${partial}.aria2"
    printf 'Robolectric runtime cached: %s\n' "$destination"
    exit 0
  fi
  printf 'Robolectric runtime unavailable or invalid via %s; trying next endpoint\n' "$central_url" >&2
  rm -f "$partial" "${partial}.aria2"
done

printf 'Could not download a checksum-valid Robolectric runtime from Maven Central\n' >&2
exit 1

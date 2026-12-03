#!/usr/bin/env bash
set -euo pipefail
# Compile against the historical platform family, not the user's installed IDE.
DEST="${1:-$PWD/.sdk}"
mkdir -p "$DEST"
DEST="$(cd "$DEST" && pwd)"
ARCHIVE="$DEST/phpstorm-sdk.tar.gz"
if [[ ! -d "$DEST/ide/lib" ]]; then
  urls=(
    'https://download.jetbrains.com/webide/PhpStorm-7.1.4.tar.gz'
    'https://data.services.jetbrains.com/products/download?code=PS&version=7.1.4&platform=linux'
    'https://download.jetbrains.com/webide/PhpStorm-133.1777.tar.gz'
    'https://download.jetbrains.com/webide/PhpStorm-7.1.5.tar.gz'
  )
  if [[ -n "${PHPSTORM_SDK_URL:-}" ]]; then urls=("$PHPSTORM_SDK_URL"); fi
  found=false
  for url in "${urls[@]}"; do
    if curl --fail --location --retry 2 --connect-timeout 20 --max-time 240 --output "$ARCHIVE.tmp" "$url" && gzip -t "$ARCHIVE.tmp"; then
      mv "$ARCHIVE.tmp" "$ARCHIVE"
      found=true
      break
    fi
    rm -f "$ARCHIVE.tmp"
  done
  [[ "$found" == true ]] || { echo 'Historical SDK unavailable. Provide a local SDK or PHPSTORM_SDK_URL.' >&2; exit 1; }
  rm -rf "$DEST/extract"
  mkdir -p "$DEST/extract"
  tar -xzf "$ARCHIVE" -C "$DEST/extract"
  ROOT=''
  for candidate in "$DEST/extract" "$DEST/extract"/*; do
    if [[ -d "$candidate/lib" && -f "$candidate/bin/phpstorm.sh" ]]; then ROOT="$candidate"; break; fi
  done
  [[ -n "$ROOT" ]] || { echo 'No PhpStorm SDK directory found.' >&2; exit 1; }
  if [[ -f "$ROOT/build.txt" ]]; then
    grep -Eq '(^|-)133\.' "$ROOT/build.txt" || { echo 'Expected a build-133 SDK.' >&2; exit 1; }
  fi
  mv "$ROOT" "$DEST/ide"
  rm -rf "$DEST/extract" "$ARCHIVE"
fi
[[ -d "$DEST/ide/lib" ]]
if [[ -f "$DEST/ide/build.txt" ]]; then
  grep -Eq '(^|-)133\.' "$DEST/ide/build.txt" || { echo 'Expected a build-133 SDK.' >&2; exit 1; }
fi
printf '%s\n' "$DEST/ide"

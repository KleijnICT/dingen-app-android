#!/usr/bin/env bash
# Refreshes the vendored copy of the conformance test set from the main
# repository. Usage: scripts/update-conformance.sh [path-to-dingen-app]
set -euo pipefail

here="$(cd "$(dirname "$0")/.." && pwd)"
source_repo="${1:-$here/../dingen-app}"
source_dir="$source_repo/spec/conformance"

if [ ! -f "$source_dir/manifest.json" ]; then
  echo "No conformance set found in $source_dir" >&2
  exit 1
fi

target="$here/spec/conformance"
rm -rf "$target"
mkdir -p "$target"
cp "$source_dir"/*.json "$source_dir"/README.md "$target"/

version="$(sed -n 's/^ *"version": *\([0-9]*\).*/\1/p' "$target/manifest.json" | head -1)"
echo "Vendored conformance set version $version into spec/conformance."
echo "Run ./gradlew :core:test and update the version in README.md when it passes."

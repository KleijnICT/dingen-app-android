#!/usr/bin/env bash
# Refreshes the copy of the completion sound from the main repository
# (assets/sounds/complete.wav, spec/entities.md 11). Every client ships that
# exact file. Usage: scripts/update-sound.sh [path-to-dingen-app]
set -euo pipefail

here="$(cd "$(dirname "$0")/.." && pwd)"
source_file="${1:-$here/../dingen-app}/assets/sounds/complete.wav"

if [ ! -f "$source_file" ]; then
  echo "No sound found at $source_file" >&2
  exit 1
fi

cp "$source_file" "$here/app/src/main/res/raw/complete.wav"
echo "Copied complete.wav: sha256 $(sha256sum "$source_file" | cut -d' ' -f1)"
echo "Put that hash in CompletionSoundTest (SHA256) and run the tests."

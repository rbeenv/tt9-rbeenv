#!/usr/bin/env bash
# Copies the newest results of a branch from "emulator-results" to a local folder.
# Usage: fetch_results.sh <branch> [destination, default /home/user/emu]
set -euo pipefail
cd "$(dirname "$0")"
DEST=${2:-/home/user/emu}
git fetch -q --depth 1 origin emulator-results
NAME=$(git show "FETCH_HEAD:latest-${1//\//_}.txt")
SHA=$(echo "$NAME" | awk -F- '{print $(NF-1)}')
mkdir -p "$DEST"
rm -rf "${DEST:?}/$SHA"
git -C "$(git rev-parse --show-toplevel)" archive FETCH_HEAD "runs/$NAME" | tar -x -C "$DEST"
mv "$DEST/runs/$NAME" "$DEST/$SHA"
rmdir "$DEST/runs"
echo "$DEST/$SHA"

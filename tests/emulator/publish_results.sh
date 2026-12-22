#!/usr/bin/env bash
# Puts the results of a run into the branch "emulator-results" (runs/<date>-<branch>-<sha>-<run>),
# because the artifacts of GitHub Actions cannot be downloaded from everywhere. Keeps the last 12 runs.
# Usage: publish_results.sh <results dir>   (needs GITHUB_TOKEN and the variables of GitHub Actions)
set -euo pipefail
SRC=$(realpath "$1")
BRANCH=emulator-results
NAME="$(date -u +%Y%m%d-%H%M%S)-${GITHUB_REF_NAME//\//_}-${GITHUB_SHA:0:8}-${GITHUB_RUN_NUMBER}"
URL="https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git"

for attempt in 1 2 3 4 5; do
	W=$(mktemp -d)
	if ! git clone -q --depth 1 --single-branch --branch $BRANCH "$URL" "$W" 2>/dev/null; then
		git init -q -b $BRANCH "$W"
		git -C "$W" remote add origin "$URL"
	fi
	cd "$W"
	mkdir -p "runs/$NAME"
	cp -r "$SRC"/. "runs/$NAME/"
	echo "$NAME" > "latest-${GITHUB_REF_NAME//\//_}.txt"
	ls runs | sort | head -n -12 | while read -r old; do rm -rf "runs/$old"; done
	git add -A
	git -c user.name="github-actions[bot]" -c user.email="41898282+github-actions[bot]@users.noreply.github.com" \
		commit -q -m "Emulator results of ${GITHUB_REF_NAME} ${GITHUB_SHA:0:8}"
	if git push -q origin HEAD:$BRANCH; then
		echo "published: runs/$NAME"
		exit 0
	fi
	sleep $((RANDOM % 10 + 3)) # another run has just published
done
exit 1

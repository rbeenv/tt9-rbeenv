#!/bin/sh
# Compile the real classes of the app + the evaluation program, and run it.
# eval.sh es|en MODEL.bin probes|next|words FILE...
set -e
HERE=$(cd "$(dirname "$0")" && pwd); REPO=$HERE/../..; SRC=$REPO/app/src/main/java/io/github/sspanak/tt9
OUT=${LM_CLASSES:-/tmp/lm-classes}; mkdir -p "$OUT"
javac -nowarn -d "$OUT" "$SRC"/ime/mindreader/lm/NextWordModel.java "$SRC"/ime/mindreader/lm/LmTokenizer.java "$SRC"/ime/mindreader/lm/KeyNeighbours.java "$SRC"/ime/mindreader/lm/LanguageMix.java "$SRC"/ime/mindreader/lm/PrefixMatcher.java \
	"$SRC"/ime/mindreader/lm/WordRanker.java "$SRC"/ime/mindreader/lm/SuggestionBlender.java "$SRC"/db/words/FuzzyKeys.java "$SRC"/db/words/FuzzyResult.java "$HERE"/java/*.java 2>&1 | grep -v "^Picked up" >&2 || true
L=$1; M=$2; MODE=$3; shift 3
[ "$MODE" = mix ] && exec java -Xmx3g -cp "$OUT" MixEval "$REPO" "$@" # eval.sh es - mix ES_TESTS EN_TESTS
exec java -Xmx3g -cp "$OUT" LmEval "$L" "$M" "$REPO" "$MODE" "$@" 2>/dev/null

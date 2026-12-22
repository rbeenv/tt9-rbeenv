#!/bin/sh
# Build the files for the web preview: reduced models + lm.js, and check that JavaScript and Java give the same results.
# preview/export.sh WORK_DIR OUT_DIR   (after prep.py; needs node; PYTHON = the interpreter that has numpy and wordfreq)
set -e
HERE=$(cd "$(dirname "$0")" && pwd); W=$1; OUT=$2; mkdir -p "$OUT"
cp "$HERE/lm.js" "$HERE/README.md" "$OUT/"
for L in es en; do
	"${PYTHON:-python3}" "$HERE/../train.py" $L "$W" "$W/$L.small.bin" --vocab 25000 --entries2 78000 --entries3 62000 --entries4 28000
	node "$HERE/check.js" pack $L "$W/$L.small.bin" "$OUT/$L.json"
	node "$HERE/check.js" cases "$OUT/$L.json" "$W/$L.chat.txt" "$W/$L.test.txt" > "$W/$L.cases.txt"
	sh "$HERE/../eval.sh" $L "$W/$L.small.bin" compare "$W/$L.cases.txt" > "$W/$L.java.txt"
	node "$HERE/check.js" run "$OUT/$L.json" "$W/$L.cases.txt" > "$W/$L.js.txt"
	cmp "$W/$L.java.txt" "$W/$L.js.txt" && echo "$L: Java and JavaScript agree on $(wc -l < "$W/$L.cases.txt") cases"
done
ls -l "$OUT"

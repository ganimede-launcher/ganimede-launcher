#!/usr/bin/env bash
# The instrumented classes split over at most N emulators by their measured seconds (issue 297), one "A,B,C" line per
# emulator for `-e class`. The classes come from the sources, never from the times: a new one (30 s until measured) is not lost.
# With a class filter (workflow input `tests`) only its own classes.
# Usage: e2e/instrumented-shards.sh N [filter]   (check: e2e/instrumented-shards-check.sh)
# Times: e2e/instrumented-ci-times, "class seconds"; refresh after a green full run: gh run download <id> -n instrumented-ci-times -D e2e
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
n=${1:?usage: instrumented-shards.sh N [filter]}; filter=${2:-}
src=${SRC:-$here/../src/androidTest/java}; times=${TIMES:-$here/instrumented-ci-times}
bash "$here/../tools/class-filter.sh" "$filter"
if [ -n "$filter" ]; then tr ',' '\n' <<<"$filter"
else (cd "$src" && grep -rlE '^\s*@Test\b' --include='*.java' .) | sed 's#^\./##; s#/#.#g; s#\.java$##'; fi \
  | awk -v f="$times" 'BEGIN { while ((getline l < f) > 0) { split(l, a, " "); t[a[1]] = a[2] } } NF { c = $1; sub(/#.*/, "", c); print (c in t ? t[c] : 30), $1 }' \
  | sort -k1,1nr -k2 | awk -v k="$n" -v sep=, -f "$here/plan.awk"

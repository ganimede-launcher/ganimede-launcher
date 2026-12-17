#!/usr/bin/env bash
# Check, no emulator (issue 297): e2e/instrumented-shards.sh splits the instrumented classes by their measured seconds.
# Every class with a @Test in the sources is in exactly one shard, a class without a measured time too; the slowest shard
# stays near the mean; a class filter splits only its own classes, and an invalid one is refused.
# Usage: e2e/instrumented-shards-check.sh
HERE="$(cd "$(dirname "$0")" && pwd)"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
bad=0
check() { if [ "$2" = "$3" ]; then echo "ok: $1"; else echo "FAIL: $1"; echo "    expected: $2"; echo "    got:      $3"; bad=1; fi; }
split() { SRC="$T/src" TIMES="$T/times" bash "$HERE/instrumented-shards.sh" "$@"; }

mkdir -p "$T/src/p"
for c in A B C D E New; do printf 'package p;\nfinal class %s {\n    @Test public void t() {}\n}\n' $c > "$T/src/p/$c.java"; done
printf 'package p;\nfinal class Kit {}\n' > "$T/src/p/Kit.java"
printf 'p.A 100\np.B 60\np.C 50\np.D 40\np.E 20\np.Gone 900\n' > "$T/times"

out=$(split 3)
check "3 shards asked, 3 given" 3 "$(wc -l <<<"$out")"
check "every class once, the unmeasured one too, no helper and no deleted class" "p.A p.B p.C p.D p.E p.New" "$(tr ',' '\n' <<<"$out" | sort | xargs)"
check "the longest class is not put with another long one" "p.A" "$(grep -E '(^|,)p\.A(,|$)' <<<"$out")"
check "more shards than classes: none is empty" 6 "$(split 20 | grep -c .)"
check "a filter splits its own classes, a method stays with its class name" "p.B p.C#t" "$(split 3 'p.B,p.C#t' | tr ',' '\n' | sort | xargs)"
check "a filter's unknown class still reaches a shard: the total then says that no test ran" "p.Typo" "$(split 3 p.Typo)"
split 3 'p.A;id' >/dev/null 2>&1; check "an invalid filter is refused" 1 $?

real=$(bash "$HERE/instrumented-shards.sh" 12 | tr ',' '\n' | sort)
check "the real sources: every class with a @Test, once" \
  "$(grep -rlE '^\s*@Test\b' "$HERE/../src/androidTest/java" | sed 's#.*/java/##; s#/#.#g; s#\.java$##' | sort)" "$real"
exit $bad

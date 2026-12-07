#!/usr/bin/env bash
set -u
BASE="$(cd "$(dirname "$0")" && pwd)"
cd "$BASE/legacy" || exit 1
export PYTHONPATH=src
pids=()
for n in 0 1 2 3 4 5; do
  (
    python -u ../audit.py opening-grid "../opening-grid/part-$n.jsonl.partial" --shard "$n" --shards 6 > "../opening-grid/part-$n.summary.tmp" 2> "../opening-grid/part-$n.err"
    rc=$?
    if [ "$rc" -eq 0 ]; then
      mv "../opening-grid/part-$n.jsonl.partial" "../opening-grid/part-$n.jsonl"
      mv "../opening-grid/part-$n.summary.tmp" "../opening-grid/part-$n.summary.json"
    fi
    exit "$rc"
  ) & pids+=("$!")
done
bad=0
for p in "${pids[@]}"; do wait "$p" || bad=1; done
printf '%s\n' "$bad" > ../opening-grid/exit-code.txt
exit "$bad"

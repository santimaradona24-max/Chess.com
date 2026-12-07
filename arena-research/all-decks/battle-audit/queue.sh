#!/usr/bin/env bash
set -euo pipefail
BASE="$(cd "$(dirname "$0")" && pwd)"
cd "$BASE"
mkdir -p queue-results
exec 9>queue-results/lock
flock -n 9 || exit 2
mark(){
  printf '%s\t%s\t%s\n' "$(date -u +%FT%TZ)" "$1" "$2" >> queue-results/status.tsv
}
run(){
  local kind="$1" dir="$BASE/queue-results/$1"
  local -a pids=()
  local bad=0 rc=0 p n
  mkdir -p "$dir"
  if [[ -f "$dir/complete.json" ]]; then return; fi
  mark "$kind" running
  cd "$BASE/legacy"
  export PYTHONPATH=src
  for n in 0 1 2 3 4 5; do
    if [[ -f "$dir/$n.summary.json" && -f "$dir/$n.jsonl" ]]; then continue; fi
    (
      python -u ../audit.py "$kind" "$dir/$n.jsonl.partial" --shards 6 --shard "$n" > "$dir/$n.summary.tmp" 2> "$dir/$n.stderr"
      mv "$dir/$n.jsonl.partial" "$dir/$n.jsonl"
      mv "$dir/$n.summary.tmp" "$dir/$n.summary.json"
    ) & pids+=("$!")
  done
  for p in "${pids[@]}"; do wait "$p" || bad=1; done
  if [[ "$bad" == 1 ]]; then mark "$kind" failed; return 1; fi
  cd "$BASE"
  python queue-proof.py "$dir" numbered 140544 > "$dir/complete.tmp" || rc=$?
  if [[ "$rc" != 0 ]]; then mark "$kind" invariant-failed; return "$rc"; fi
  mv "$dir/complete.tmp" "$dir/complete.json"
  mark "$kind" complete
}
if [[ ! -f queue-results/opening-complete.json ]]; then
  mark opening-grid awaiting-existing-process
  # The current run is already writing the six shards. Do not double-launch it.
  end=$((SECONDS + 3600))
  while [[ ! -f opening-grid/exit-code.txt && "$SECONDS" -lt "$end" ]]; do sleep 4; done
  if [[ "$(cat opening-grid/exit-code.txt 2>/dev/null || true)" != 0 ]]; then
    mark opening-grid previous-batch-incomplete
    exit 1
  fi
  python queue-proof.py opening-grid opening 140544 > queue-results/opening-complete.tmp
  mv queue-results/opening-complete.tmp queue-results/opening-complete.json
  mark opening-grid complete
fi
for phase in hog-grid air-grid counter-grid; do run "$phase"; done
mark audit-queue complete

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
src="$PWD/android-capture/src/org/arena/capture"
test_java="$PWD/ci/suprema-timeline/AdviceTimelineMatrix.java"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# Copy only the exact Advice DTO from the production source. The scheduling
# classes under test are compiled verbatim and require no Android runtime.
python3 - "$src/CastleCoach.java" "$work/CastleCoach.java" <<'PY'
from pathlib import Path
import re, sys
source = Path(sys.argv[1]).read_text()
part = re.search(r'(?ms)^    static final class Advice \{.*?^    \}', source)
if not part:
    raise SystemExit("Production Advice DTO missing")
Path(sys.argv[2]).write_text("package org.arena.capture;\nfinal class CastleCoach {\n"+part.group()+"\n}\n")
PY
if [[ -n "${ARENA_ECJ:-}" ]]; then
  compiler=(java -jar "$ARENA_ECJ" -17)
else
  compiler=(javac --release 17)
fi
"${compiler[@]}" -d "$work" "$work/CastleCoach.java" "$src"/{AdviceLatch,PresentationLease,Freshness,OwnMark,LatestSample}.java "$test_java"
java -cp "$work" org.arena.capture.AdviceTimelineMatrix

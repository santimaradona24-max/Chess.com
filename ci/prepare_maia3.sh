#!/usr/bin/env bash
# User-authorized private CI only. Downloads public upstream dependencies locally;
# never uploads or publishes any generated artifact.
set -euo pipefail
source_rev=1e13597c42d4858b7cfd7cfdae01e297263364b2
source_sha=774c363dd2f2d10d6996ef5ef0bdba473ae769a79e442132bd82d0e999b7b488
weights_rev=b6559de2398d7140b985f28fd2c19fb5e47ddabe
weights_sha=ba14208b2992d85502f5fb501934abf6aaaeb355e9f3fdf90e326911f562524f
path_to_script="$(cd "$(dirname "$0")" && pwd)"
output="${1:?usage: prepare_maia3.sh /path/to/maia3-5m.onnx}"
if [[ "${GITHUB_ACTIONS:-false}" == true ]]; then
  python3 - "${GITHUB_EVENT_PATH:?Missing GitHub event path}" <<'PY'
import json,sys
from pathlib import Path
if json.loads(Path(sys.argv[1]).read_text()).get('repository',{}).get('private') is not True:
    raise SystemExit('Refusing model generation in a public/unverified GitHub repository')
PY
fi
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
curl --fail --silent --show-error --location --retry 2 --max-time 120 \
  "https://codeload.github.com/CSSLab/maia3/tar.gz/$source_rev" -o "$tmp/upstream.tar.gz"
curl --fail --silent --show-error --location --retry 2 --max-time 120 \
  "https://huggingface.co/UofTCSSLab/Maia3-5M/resolve/$weights_rev/maia3-5m.pt" -o "$tmp/maia3-5m.pt"
printf '%s  %s\n%s  %s\n' "$source_sha" "$tmp/upstream.tar.gz" "$weights_sha" "$tmp/maia3-5m.pt" | sha256sum --check --strict
mkdir "$tmp/upstream"
tar -xzf "$tmp/upstream.tar.gz" --strip-components=1 -C "$tmp/upstream"
export ORT_DISABLE_TELEMETRY=1 HF_HUB_DISABLE_TELEMETRY=1 HF_HUB_OFFLINE=1 TRANSFORMERS_OFFLINE=1
"${PYTHON:-python3}" "$path_to_script/export_maia3.py" \
  --maia-source "$tmp/upstream" --checkpoint "$tmp/maia3-5m.pt" --output "$output"

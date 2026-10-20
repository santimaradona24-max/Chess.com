#!/usr/bin/env bash
set -euo pipefail

# Run from the extracted ChessVisionNative project root.
# Requires: git, gh CLI, and `gh auth login` completed for the intended account.
# Usage: ./tools/publish_to_github.sh [repository-name] [private|public]
REPO_NAME="${1:-chess-vision-native}"
VISIBILITY="${2:-private}"

if ! command -v git >/dev/null 2>&1; then
  echo "Error: instala Git primero." >&2
  exit 1
fi
if ! command -v gh >/dev/null 2>&1; then
  echo "Error: instala GitHub CLI (gh) desde https://cli.github.com/ y vuelve a intentar." >&2
  exit 1
fi
if [[ "$VISIBILITY" != "private" && "$VISIBILITY" != "public" ]]; then
  echo "Uso: $0 [repository-name] [private|public]" >&2
  exit 2
fi
gh auth status >/dev/null

if [[ ! -d .git ]]; then
  git init -b main
fi
LOGIN="$(gh api user --jq .login)"
USER_ID="$(gh api user --jq .id)"
git config user.name "$LOGIN"
git config user.email "${USER_ID}+${LOGIN}@users.noreply.github.com"
git add -A
if ! git diff --cached --quiet; then
  git commit -m "Initial Chess Vision Native Lab prototype"
fi

gh repo create "$REPO_NAME" "--$VISIBILITY" --source=. --remote=origin --push
printf '\nRepositorio creado: https://github.com/%s/%s\n' "$LOGIN" "$REPO_NAME"
printf 'El flujo de Actions empezará al publicar la rama main.\n'

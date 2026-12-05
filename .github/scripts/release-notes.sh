#!/usr/bin/env bash
set -euo pipefail

from_ref="${1:-}"
to_ref="${2:-HEAD}"
limit=""

if [ -z "$from_ref" ]; then
  from_ref=$(git describe --tags --abbrev=0 "$to_ref" 2>/dev/null || true)
fi

if [ -n "$from_ref" ]; then
  range="$from_ref..$to_ref"
else
  range="$to_ref"
  limit="--max-count=30"
fi

declare -A headings=(
  [feat]="New"
  [fix]="Fixes"
  [refactor]="Improvements"
  [perf]="Improvements"
  [docs]="Docs"
  [chore]="Maintenance"
  [ci]="Maintenance"
  [build]="Maintenance"
  [style]="Maintenance"
  [test]="Maintenance"
)
order=("New" "Fixes" "Improvements" "Docs" "Maintenance" "Other")
declare -A sections
pattern='^([a-z]+)(\(([^)]+)\))?!?: (.+)$'

while IFS= read -r subject; do
  [ -z "$subject" ] && continue
  if [[ "$subject" =~ $pattern ]]; then
    heading="${headings[${BASH_REMATCH[1]}]:-Other}"
    text="${BASH_REMATCH[4]}"
    scope="${BASH_REMATCH[3]}"
    if [ -z "$scope" ]; then
      line="- ${text^}"
    elif [ "${#scope}" -le 2 ]; then
      line="- **${scope^^}:** $text"
    else
      line="- **${scope^}:** $text"
    fi
  else
    heading="Other"
    line="- ${subject^}"
  fi
  sections[$heading]+="$line"$'\n'
done < <(git log --no-merges --pretty=tformat:%s $limit "$range")

echo "## What's changed"
for heading in "${order[@]}"; do
  if [ -n "${sections[$heading]:-}" ]; then
    printf '\n### %s\n%s' "$heading" "${sections[$heading]}"
  fi
done

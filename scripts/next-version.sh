#!/usr/bin/env bash
# Works out the next release tag from Conventional Commits since the last vX.Y.Z tag.
#   feat!: / BREAKING CHANGE  -> major
#   feat:                     -> minor
#   anything else             -> patch
# With no previous tag, the version given as the first argument is released.
# Prints tag, version, previous and skip in GitHub Actions output format.
set -euo pipefail

first="${1:?usage: next-version.sh <first version, e.g. 1.0.0>}"
previous=$(git tag --list 'v[0-9]*.[0-9]*.[0-9]*' --sort=-v:refname | sed -n 1p)
skip=false

if [[ -z "$previous" ]]; then
  version="$first"
else
  IFS=. read -r major minor patch <<<"${previous#v}"
  log=$(git log --format=%B "$previous..HEAD")
  if [[ -z "$log" ]]; then
    skip=true
    version="${previous#v}"
  elif grep -qE '^[a-z]+(\([^)]*\))?!:|^BREAKING[ -]CHANGE:' <<<"$log"; then
    version="$((major + 1)).0.0"
  elif grep -qE '^feat(\([^)]*\))?:' <<<"$log"; then
    version="$major.$((minor + 1)).0"
  else
    version="$major.$minor.$((patch + 1))"
  fi
fi

printf 'tag=v%s\nversion=%s\nprevious=%s\nskip=%s\n' "$version" "$version" "$previous" "$skip" | tee -a "${GITHUB_OUTPUT:-/dev/null}"

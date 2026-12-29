#!/usr/bin/env bash
# Points the `beta` pre-release, which the private beta installs, at one tested build of main.
#   promote-beta.sh <commit>    the commit of the current `edge`, or of an earlier promotion (rollback)
#   DRY_RUN=1                   check everything, publish nothing
# Each promoted build also stays under its own tag, `beta-<first 12 characters of the commit>`, which is
# never rewritten: a rollback reads it, and infra can pin it.
# Tests: promote-beta.test.sh
set -euo pipefail

commit="${1:-}"
jars=(arffornia.jar arffornia-earlywindow.jar)
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

fail() { echo "::error::$*"; exit 1; }

published_sums() {
  gh release view "$1" --json assets --jq '.assets[] | "\(.digest | ltrimstr("sha256:"))  \(.name)"' | LC_ALL=C sort -k2
}

# `edge` gets its new jars before its new notes: only the checksums in the notes prove which commit
# the jars come from.
fetch_verified() {
  local tag="$1" notes jar
  notes="$(gh release view "$tag" --json body --jq .body | tr -d '\r')"
  [[ "$notes" == *" at $commit "* ]] || fail "$tag is not the build of $commit. Its notes: ${notes%%$'\n'*}"
  for jar in "${jars[@]}"; do
    grep -xE "[0-9a-f]{64}  ${jar//./\\.}" <<< "$notes" >> "$work/SHA256SUMS" ||
      fail "the notes of $tag have no checksum for $jar"
    gh release download "$tag" --pattern "$jar" --dir "$work"
  done
  (cd "$work" && sha256sum --check --strict SHA256SUMS) ||
    fail "the jars of $tag do not match its notes: it is being published, try again in a minute"
}

[[ "$commit" =~ ^[0-9a-f]{40}$ ]] || fail "give the full commit, 40 characters"
on_main="$(gh api "repos/{owner}/{repo}/compare/main...$commit" --jq .status)"
[[ "$on_main" == identical || "$on_main" == behind ]] || fail "$commit is not on main"

build="beta-${commit:0:12}"
files=("${jars[@]/#/$work/}")
if gh release view "$build" >/dev/null 2>&1; then
  source_tag="$build"
else
  source_tag=edge
fi
fetch_verified "$source_tag"
LC_ALL=C sort -k2 -o "$work/SHA256SUMS" "$work/SHA256SUMS"
notes="Build of main at $commit for the private beta. Not for players: the pack uses the latest v* release.

$(cat "$work/SHA256SUMS")"

if [ -n "${DRY_RUN:-}" ]; then
  echo "Dry run: beta would become $commit, from $source_tag."
  exit 0
fi

if [ "$source_tag" = edge ]; then
  gh release create "$build" "${files[@]}" --prerelease --latest=false --target "$commit" \
    --title "$build" --notes "$notes"
fi

if ! gh release view beta >/dev/null 2>&1; then
  gh release create beta "${files[@]}" --prerelease --latest=false --target "$commit" \
    --title "beta (private beta)" --notes "$notes"
else
  if [ "$(published_sums beta)" != "$(cat "$work/SHA256SUMS")" ]; then
    gh release upload beta "${files[@]}" --clobber
  fi
  gh release edit beta --prerelease --latest=false --notes "$notes"
fi

[ "$(published_sums beta)" = "$(cat "$work/SHA256SUMS")" ] ||
  fail "beta does not serve the expected jars: run this again before anyone launches the game"
echo "beta is now $commit, from $source_tag. Restart the beta server: until then it differs from the launchers."

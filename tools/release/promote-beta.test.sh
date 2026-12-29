#!/usr/bin/env bash
# promote-beta.sh against a fake `gh` that keeps releases in local folders. No network.
set -uo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
T="$(mktemp -d)"
trap 'rm -rf "$T"' EXIT
export STORE="$T/releases" PATH="$T/bin:$PATH"
mkdir -p "$T/bin" "$STORE"
A="$(printf 'a%.0s' {1..40})"
B="$(printf 'b%.0s' {1..40})"
failures=0

cat > "$T/bin/gh" <<'GH'
#!/usr/bin/env bash
set -euo pipefail
echo "$*" >> "$STORE/../calls"
if [ "$1" = api ]; then
  case "$2" in
    */compare/*) echo "${COMPARE_STATUS:-behind}" ;;
    */releases/tags/*)
      dir="$STORE/${2##*/}"
      [ -d "$dir" ] && [ ! -e "$dir/draft" ] || exit 1
      (cd "$dir/assets" && sha256sum -- *) ;;
  esac
  exit
fi
action="$2" tag="$3" dir="$STORE/$3"
shift 3
files=() notes="" pattern="" out="" json=""
while [ $# -gt 0 ]; do
  case "$1" in
    --notes) notes="$2"; shift ;;
    --pattern) pattern="$2"; shift ;;
    --dir) out="$2"; shift ;;
    --json) json="$2"; shift ;;
    --jq|--title|--target) shift ;;
    --*) ;;
    *) files+=("$1") ;;
  esac
  shift
done
[ "$action" = create ] || [ -d "$dir" ] || { echo "release not found" >&2; exit 1; }
case "$action" in
  view)
    case "$json" in
      body) cat "$dir/body" ;;
      isDraft) if [ -e "$dir/draft" ]; then echo true; else echo false; fi ;;
    esac ;;
  download) cp "$dir/assets/$pattern" "$out/" ;;
  create)
    [ ! -d "$dir" ] || { echo "$tag exists" >&2; exit 1; }
    mkdir -p "$dir/assets"; echo "$notes" > "$dir/body"; touch "$dir/draft"
    [ "${CREATE_BREAKS:-}" != "$tag" ] || exit 1
    cp "${files[@]}" "$dir/assets/"; rm "$dir/draft" ;;
  delete) rm -r "$dir" ;;
  upload)
    cp "${files[0]}" "$dir/assets/"
    [ -z "${UPLOAD_BREAKS:-}" ] || exit 1
    cp "${files[@]}" "$dir/assets/" ;;
  edit) echo "$notes" > "$dir/body" ;;
esac
GH
chmod +x "$T/bin/gh"

publish_edge() {
  rm -rf "$STORE/edge"
  mkdir -p "$STORE/edge/assets"
  echo "mod $2" > "$STORE/edge/assets/arffornia.jar"
  echo "window $2" > "$STORE/edge/assets/arffornia-earlywindow.jar"
  {
    printf 'Test build of main at %s (2026-12-29T15:17Z). Not for players.\n\n' "$1"
    (cd "$STORE/edge/assets" && sha256sum arffornia.jar arffornia-earlywindow.jar)
  } > "$STORE/edge/body"
}
promote() { bash "$here/promote-beta.sh" "$@" > "$T/out" 2>&1; }
serves() {
  [ "$(cat "$STORE/$1/assets/arffornia.jar")" = "mod $2" ] &&
    [ "$(cat "$STORE/$1/assets/arffornia-earlywindow.jar")" = "window $2" ]
}
snapshot() { (cd "$STORE" && find . -type f -exec sha256sum {} + | sort); }
changes_nothing() {
  local before
  before="$(snapshot)"
  "$@"
  [ "$(snapshot)" = "$before" ]
}
refuses() {
  local before
  before="$(snapshot)"
  ! promote "$@" && [ "$(snapshot)" = "$before" ]
}
check() {
  if "${@:2}"; then
    echo "ok    $1"
  else
    echo "FAIL  $1"
    cat "$T/out"
    failures=$((failures + 1))
  fi
}

publish_edge "$A" one
export DRY_RUN=1
check "a dry run succeeds" promote "$A"
check "a dry run publishes nothing" changes_nothing promote "$A"
unset DRY_RUN
check "refuses a short commit" refuses "${A:0:12}"
check "refuses a commit that edge does not have" refuses "$B"
export COMPARE_STATUS=diverged
check "refuses a commit that is not on main" refuses "$A"
unset COMPARE_STATUS

for tag in beta-aaaaaaaaaaaa beta; do
  export CREATE_BREAKS="$tag"
  promote "$A"
  check "a creation of $tag cut before its end fails the run" [ "$?" -ne 0 ]
  check "and leaves a draft" [ -e "$STORE/$tag/draft" ]
done
unset CREATE_BREAKS
check "the first promotion succeeds after them" promote "$A"
check "and leaves no draft" [ ! -e "$STORE/beta/draft" ]
check "beta serves the promoted build" serves beta one
check "the promoted build is kept under its own tag" serves beta-aaaaaaaaaaaa one
check "the notes name the source commit" grep -q "$A" "$STORE/beta/body"

publish_edge "$B" two
echo "half published" > "$STORE/edge/assets/arffornia.jar"
check "refuses jars that do not match the notes" refuses "$B"
publish_edge "$B" two
sed -i '/earlywindow/d' "$STORE/edge/body"
check "refuses notes without a checksum" refuses "$B"

publish_edge "$B" two
export UPLOAD_BREAKS=1
promote "$B"
check "an interrupted upload fails the run" [ "$?" -ne 0 ]
unset UPLOAD_BREAKS
check "running it again succeeds" promote "$B"
check "and repairs beta" serves beta two
check "the earlier build is untouched" serves beta-aaaaaaaaaaaa one

: > "$T/calls"
check "promoting the current build again succeeds" promote "$B"
check "without uploading, so nobody downloads a missing file" [ "$(grep -c 'release upload' "$T/calls")" = 0 ]

rm -rf "$STORE/edge"
check "a rollback does not need edge" promote "$A"
check "a rollback serves the earlier build" serves beta one
check "its notes name the earlier commit" grep -q "$A" "$STORE/beta/body"
check "and forward again" promote "$B"
check "serves the newer build" serves beta two

[ "$failures" -eq 0 ] || { echo "$failures failed"; exit 1; }

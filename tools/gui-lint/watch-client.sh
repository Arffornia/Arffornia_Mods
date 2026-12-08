#!/usr/bin/env bash
# Runs one GUI lint client (the command after the first two arguments) under a watchdog and retries it once.
# usage: watch-client.sh <gui-lint-out> <label> <command...>
# A client is killed when it reports a mod loading failure, when its output and the shots stop changing for
# GUI_LINT_STALL_SECONDS once the game JVM is up, or after GUI_LINT_ATTEMPT_MINUTES. Every failed attempt leaves its
# console, latest.log, hs_err files and a jstack dump in <gui-lint-out>/diagnostics/<label>-attempt<n>/ and a line
# with the last log lines in <gui-lint-out>/retries.md, which CI adds to the job summary.
set -uo pipefail

out=$1
label=$2
shift 2

stall_seconds=${GUI_LINT_STALL_SECONDS:-180}
attempt_seconds=$(( ${GUI_LINT_ATTEMPT_MINUTES:-10} * 60 ))
max_attempts=${GUI_LINT_ATTEMPTS:-2}
game_dir=run/screens
shots=$out/shots
retries=$out/retries.md
loading_failure='Cowardly refusing to send event|Caught exception during event .* dispatch for modid|Failed to complete lifecycle event'

game_pid() {
    pgrep -g "$1" -f 'devlaunch|RunVmArgs' | head -n 1
}

progress_mark() {
    local newest
    newest=$(find "$shots" -type f -printf '%T@\n' 2>/dev/null | sort -n | tail -n 1)
    echo "$(stat -c %s "$1" 2>/dev/null)-$newest"
}

kill_group() {
    kill -TERM -- "-$1" 2>/dev/null
    for _ in $(seq 20); do
        kill -0 -- "-$1" 2>/dev/null || return 0
        sleep 0.5
    done
    kill -KILL -- "-$1" 2>/dev/null
}

dump_threads() {
    local java_pid=$1 dir=$2
    [ -n "$java_pid" ] || return 0
    if command -v jstack >/dev/null; then
        timeout 60 jstack -l "$java_pid" > "$dir/threads.txt" 2>&1 || true
    fi
    if [ ! -s "$dir/threads.txt" ]; then
        kill -QUIT "$java_pid" 2>/dev/null && sleep 2
        echo "jstack unavailable: thread dump sent to the console (SIGQUIT)" > "$dir/threads.txt"
    fi
}

record_failure() {
    local attempt=$1 reason=$2 dir=$3 next
    next=$([ "$attempt" -lt "$max_attempts" ] && echo "retrying" || echo "no retry left")
    {
        echo "- **$label attempt $attempt failed: $reason** ($next). Diagnostics: \`diagnostics/$(basename "$dir")/\`"
        echo
        echo "  <details><summary>last lines of latest.log</summary>"
        echo
        echo '  ```'
        tail -n 40 "$dir/latest.log" 2>/dev/null | sed 's/^/  /'
        echo '  ```'
        echo
        echo "  </details>"
        if [ -s "$dir/threads.txt" ]; then
            echo
            echo "  <details><summary>Render thread stack</summary>"
            echo
            echo '  ```'
            awk '/^"Render thread"/{p=1} p&&/^$/{exit} p' "$dir/threads.txt" | head -n 60 | sed 's/^/  /'
            echo '  ```'
            echo
            echo "  </details>"
        fi
        echo
    } >> "$retries"
    echo "::warning::GUI lint $label attempt $attempt failed: $reason ($next)"
}

mkdir -p "$out/diagnostics"
for attempt in $(seq "$max_attempts"); do
    dir=$out/diagnostics/$label-attempt$attempt
    rm -rf "$dir" "$game_dir"/saves/arffornia-gui-lint* "$game_dir"/hs_err_pid*.log "$game_dir/logs/latest.log"
    mkdir -p "$dir"
    console=$dir/console.log

    setsid "$@" > >(tee "$console") 2>&1 &
    pid=$!
    started=$SECONDS
    java_pid=''
    mark=''
    last_change=$SECONDS
    reason=''

    while kill -0 "$pid" 2>/dev/null; do
        sleep 5
        [ -n "$java_pid" ] || { java_pid=$(game_pid "$pid"); last_change=$SECONDS; }
        if grep -Eq "$loading_failure" "$console"; then
            reason='mod loading failed'
        elif [ -n "$java_pid" ]; then
            now_mark=$(progress_mark "$console")
            if [ "$now_mark" != "$mark" ]; then
                mark=$now_mark
                last_change=$SECONDS
            elif (( SECONDS - last_change >= stall_seconds )); then
                reason="no new output or shot for ${stall_seconds} s"
            fi
        fi
        if [ -z "$reason" ] && (( SECONDS - started >= attempt_seconds )); then
            reason="attempt over $(( attempt_seconds / 60 )) min"
        fi
        if [ -n "$reason" ]; then
            dump_threads "$java_pid" "$dir"
            kill_group "$pid"
            break
        fi
    done
    wait "$pid"
    status=$?
    if [ -z "$reason" ] && [ "$status" -eq 0 ]; then
        [ "$attempt" -gt 1 ] && echo "- **$label passed on attempt $attempt.**" >> "$retries"
        exit 0
    fi
    if [ -z "$reason" ]; then
        reason="client exited with status $status"
        [ "$status" -eq 134 ] && reason="$reason (SIGABRT, native crash)"
    fi
    cp "$game_dir"/logs/latest.log "$dir/" 2>/dev/null
    cp "$game_dir"/hs_err_pid*.log "$dir/" 2>/dev/null
    record_failure "$attempt" "$reason" "$dir"
done
exit 1

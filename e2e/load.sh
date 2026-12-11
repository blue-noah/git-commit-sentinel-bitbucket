#!/usr/bin/env bash
# Concurrent pushes against a running Bitbucket, started by `e2e/run.sh e2e/load.sh`. For each number of developers in
# USERS and each scenario (no hook, the commit messages hook, the files hook, both), every developer pushes at the same
# moment, PUSHES times in a row with no pause: new commits on a feature branch of their own, started from main, in one
# of REPOS shared repositories. The worst case: real developers do not all push in the same second.
# One CSV line per push in LOAD_OUT; the output of every push that failed or that a hook reported on goes next to it.
#
#   USERS="1 10 50 100 150" PUSHES=3 SHAPE=1x10 e2e/run.sh e2e/load.sh   # SHAPE: commits x files per commit
#
# Every push is valid: a hook that reports anything did not check it all (a limit or a failure of its own).
# Bitbucket keeps its defaults: past its concurrent git operations, pushes wait in its queue, and fail past its wait.
# A push that fails is classified in the CSV: timeout (no answer in PUSH_TIMEOUT seconds), hook-callback (Bitbucket's
# git hooks could not be run in time, "Communication breakdown"), server-error (an HTTP error), plugin (rejected by a
# hook of this plugin), other.
set -u
BB=${BB_URL:-http://localhost:7990}
SCM=${BB/:\/\//://admin:admin@}/scm
AUTH=admin:admin
PLUGIN=com.github.bluenoah.git-commit-sentinel-bitbucket
HOOK=$PLUGIN:git-commit-sentinel-bitbucket-hook
FILES_HOOK=$PLUGIN:git-commit-sentinel-bitbucket-files-hook
USERS=${USERS:-1 10 50 100 150}
PUSHES=${PUSHES:-3}
SHAPE=${SHAPE:-1x10}
REPOS=${REPOS:-10}
PUSH_TIMEOUT=${PUSH_TIMEOUT:-900}
OUT=${LOAD_OUT:-bitbucket-dc-9/target/load.csv}
SCENARIOS=(none messages files both)
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT   # clones and generated files never outlive the run
ID=$(date +%H%M%S)
COMMITS=${SHAPE%x*} FILES=${SHAPE#*x}
MAX_USERS=$(tr ' ' '\n' <<<"$USERS" | sort -n | tail -1)

api() { curl -s -u $AUTH -H 'Content-Type: application/json' "$@"; }
key() { echo "L${1:0:1}$ID" | tr a-z A-Z; }
repo() { echo "u$1r$2"; }
url() { echo "$SCM/$(key "$1" | tr A-Z a-z)/$(repo "$2" "$3").git"; }

setup() {
  for scenario in "${SCENARIOS[@]}"; do
    api -X POST "$BB/rest/api/1.0/projects" -d "{\"key\":\"$(key "$scenario")\",\"name\":\"load $scenario $ID\"}" >/dev/null
  done
  enable() { api -X PUT "$BB/rest/api/1.0/projects/$(key "$1")/settings/hooks/$2/enabled" -d '{}' >/dev/null; }
  enable messages "$HOOK"; enable files "$FILES_HOOK"; enable both "$HOOK"; enable both "$FILES_HOOK"
  git init -q "$WORK/base"; git -C "$WORK/base" config user.email base@example.com; git -C "$WORK/base" config user.name Base
  echo base > "$WORK/base/README.md"; git -C "$WORK/base" add README.md; git -C "$WORK/base" commit -q -m "docs: add readme"
}

# history DEV: a clone of main with PUSHES batches of COMMITS commits of FILES new text files each.
# No automatic gc or maintenance: run in the background after a commit, they repack while a push reads objects.
history() {
  local dir=$WORK/dev$1
  git clone -q "$WORK/base" "$dir"
  git -C "$dir" config user.email "dev$1@example.com"; git -C "$dir" config user.name "Dev $1"
  git -C "$dir" config gc.auto 0; git -C "$dir" config maintenance.auto false
  (cd "$dir" && mkdir "dev$1" && for b in $(seq 1 "$PUSHES"); do
     for c in $(seq 1 "$COMMITS"); do
       for f in $(seq 1 "$FILES"); do echo "dev $1 batch $b commit $c file $f $RANDOM" > "dev$1/b$b-c$c-f$f.txt"; done
       git add "dev$1" && git commit -q -m "feat(dev$1): add batch $b part $c" || exit 1
     done
   done)
  git -C "$dir" rev-list --reverse HEAD > "$dir.commits"
  [ "$(wc -l < "$dir.commits")" -eq $((1 + PUSHES * COMMITS)) ] || { echo "history $1: wrong commit count" >&2; exit 1; }
}

# tip DEV PUSH: the last commit of the push's batch.
tip() { sed -n "$((1 + $2 * COMMITS))p" "$WORK/dev$1.commits"; }

# within SECONDS COMMAND...: run COMMAND in a process group of its own; past SECONDS, kill the whole group and exit 142
# (SIGALRM's code). Killing only the command is not enough: git push leaves git-remote-http, which keeps the output
# open, and $(...) waits for it forever.
within() {
  perl -e '
    my $seconds = shift;
    my $pid = fork // die "fork: $!";
    if (!$pid) { setpgrp(0, 0); exec @ARGV or exit 127 }
    setpgrp($pid, $pid);
    $SIG{ALRM} = sub { kill "KILL", -$pid; waitpid $pid, 0; exit 142 };
    alarm $seconds;
    waitpid $pid, 0;
    exit($? & 127 ? 128 + ($? & 127) : $? >> 8);
  ' "$@"
}

# failure EXIT OUTPUT: why a push failed, or nothing.
failure() {
  if [ "$1" = 0 ]; then echo
  elif [ "$1" = 142 ]; then echo timeout
  elif grep -q 'Communication breakdown\|aborted by hook' <<<"$2"; then echo hook-callback
  elif grep -q 'HTTP [45][0-9][0-9]\|RPC failed' <<<"$2"; then echo server-error
  elif grep -q 'git-commit-sentinel-bitbucket' <<<"$2"; then echo plugin
  else echo other
  fi
}

# developer SCENARIO USERS DEV: waits for the start, then pushes PUSHES times, one after the other.
developer() {
  local scenario=$1 users=$2 dev=$3 start out code secs reported
  while [ ! -e "$WORK/go" ]; do sleep 0.05; done
  for push in $(seq 1 "$PUSHES"); do
    start=$EPOCHREALTIME
    out=$(within "$PUSH_TIMEOUT" git -C "$WORK/dev$dev" push \
      "$(url "$scenario" "$users" $((dev % REPOS)))" "$(tip "$dev" "$push"):refs/heads/feature/dev$dev" 2>&1); code=$?
    secs=$(awk "BEGIN { printf \"%.3f\", $EPOCHREALTIME - $start }")
    reported=$(grep -c 'git-commit-sentinel-bitbucket' <<<"$out")
    echo "$users,$scenario,$dev,$push,$start,$secs,$code,$reported,$(failure "$code" "$out")" \
      >> "$WORK/$scenario-$users-$dev.csv"
    if [ "$code" != 0 ] || [ "$reported" != 0 ]; then
      printf '== %s developers, %s, developer %s, push %s\n%s\n' "$users" "$scenario" "$dev" "$push" "$out" \
        >> "$WORK/reported-$scenario-$users-$dev.txt"
    fi
  done
}

# wave SCENARIO USERS: repositories with main set up off the clock, then every developer at once.
wave() {
  local scenario=$1 users=$2 dev r
  for r in $(seq 0 $((REPOS - 1))); do
    api -X POST "$BB/rest/api/1.0/projects/$(key "$scenario")/repos" -d "{\"name\":\"$(repo "$users" "$r")\"}" >/dev/null
    git -C "$WORK/base" push -q "$(url "$scenario" "$users" "$r")" HEAD:refs/heads/main 2>/dev/null \
      || { echo "setup push failed: $scenario $users $r" >&2; exit 1; }
  done
  rm -f "$WORK/go"
  for dev in $(seq 1 "$users"); do developer "$scenario" "$users" "$dev" & done
  local started=$EPOCHREALTIME
  touch "$WORK/go"
  wait
  cat "$WORK/$scenario-$users-"*.csv >> "$OUT"
  cat "$WORK/reported-$scenario-$users-"*.txt >> "${OUT%.csv}-reported.txt" 2>/dev/null
  printf '%4s developers %-9s %4s pushes in %6.1fs, %s failed\n' "$users" "$scenario" $((users * PUSHES)) \
    "$(awk "BEGIN { print $EPOCHREALTIME - $started }")" "$(cat "$WORK/$scenario-$users-"*.csv | awk -F, '$7 != 0' | wc -l)"
}

echo "== setup: $MAX_USERS developers, $PUSHES pushes of $SHAPE each, $REPOS repositories per wave"
setup
for dev in $(seq 1 "$MAX_USERS"); do
  history "$dev" &
  (( dev % 16 == 0 )) && wait
done
wait
mkdir -p "$(dirname "$OUT")"; rm -f "${OUT%.csv}-reported.txt"
echo "users,scenario,developer,push,started,seconds,exit,reported_lines,failure" > "$OUT"

echo "== waves"
round=0
for users in $USERS; do
  for i in 0 1 2 3; do wave "${SCENARIOS[$(((i + round) % 4))]}" "$users"; done
  round=$((round + 1))
done
echo "== results in $OUT"

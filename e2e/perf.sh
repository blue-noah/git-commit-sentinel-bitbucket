#!/usr/bin/env bash
# Push timings against a running Bitbucket, started by `e2e/run.sh e2e/perf.sh`. The same local histories are pushed
# to repositories with no hook, the commit messages hook, the files hook, or both (each with its defaults), and, for
# one shape, the files hook with some rules off. Every push goes to a new repository, so each carries every object.
# RUNS rounds, the scenarios of a round in a rotated order; one CSV line per push in PERF_OUT.
#
#   RUNS=5 SHAPES="1x1 5x20 500x10" e2e/run.sh e2e/perf.sh   # a shape is commits x files per commit
#
# Every file of a shape has its own content, the files hook's worst case: each one is read. With an "s" after it
# (500x10s), every file has the same content, its best case: the hook reads a content once per push (ADR 0023).
#
# On a laptop, keep it awake for the whole run (macOS: caffeinate -i e2e/run.sh e2e/perf.sh): a push that spans a
# sleep takes as long as the sleep. The output of every push the hooks report on goes next to PERF_OUT.
set -u
BB=${BB_URL:-http://localhost:7990}
SCM=${BB/:\/\//://admin:admin@}/scm
AUTH=admin:admin
PLUGIN=com.github.bluenoah.git-commit-sentinel-bitbucket
HOOK=$PLUGIN:git-commit-sentinel-bitbucket-hook
FILES_HOOK=$PLUGIN:git-commit-sentinel-bitbucket-files-hook
RUNS=${RUNS:-5}
SHAPES=${SHAPES:-1x1 5x20 20x50 5x1000 50x100 500x10 500x10s}
BREAKDOWN_SHAPE=${BREAKDOWN_SHAPE:-500x10}
OUT=${PERF_OUT:-bitbucket-dc-9/target/perf.csv}
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT   # clones and generated files never outlive the run
ID=$(date +%H%M%S)

api() { curl -s -u $AUTH -H 'Content-Type: application/json' "$@"; }
now() { python3 -c 'import time; print(time.time())'; }

# Scenario -> project key; the hooks are enabled on the project, so every repository of it inherits them.
declare -A PROJECT=(
  [none]=N$ID [messages]=M$ID [files]=F$ID [both]=B$ID
  [files-paths]=FP$ID [files-paths-size]=FS$ID [files-paths-head]=FH$ID)
setup() {
  for scenario in "${!PROJECT[@]}"; do
    api -X POST "$BB/rest/api/1.0/projects" -d "{\"key\":\"${PROJECT[$scenario]}\",\"name\":\"$scenario $ID\"}" >/dev/null
  done
  enable() { api -X PUT "$BB/rest/api/1.0/projects/${PROJECT[$1]}/settings/hooks/$2/enabled" -d "$3" >/dev/null; }
  enable messages "$HOOK" '{}'
  enable files "$FILES_HOOK" '{}'
  enable both "$HOOK" '{}'
  enable both "$FILES_HOOK" '{}'
  enable files-paths "$FILES_HOOK" '{"rule-file-size":"off","rule-binary":"off"}'
  enable files-paths-size "$FILES_HOOK" '{"rule-binary":"off"}'
  enable files-paths-head "$FILES_HOOK" '{"rule-file-size":"off"}'
}

# history SHAPE: a local repository with COMMITS commits of FILES new text files each, valid commit messages; the
# files all differ, or with an "s" shape all have the same content.
# No automatic gc or maintenance: run in the background after a commit, they repack while a push reads objects.
history() {
  local dir=$WORK/h$1 commits=${1%x*} files=${1#*x} same=
  [ "${files%s}" = "$files" ] || { files=${files%s}; same=1; }
  git init -q "$dir"; git -C "$dir" config user.email perf@example.com; git -C "$dir" config user.name Perf
  git -C "$dir" config gc.auto 0; git -C "$dir" config maintenance.auto false
  (cd "$dir" && mkdir p && for c in $(seq 1 "$commits"); do
     for f in $(seq 1 "$files"); do
       if [ -n "$same" ]; then echo "the same content in every file" > "p/c$c-f$f.txt"
       else echo "commit $c file $f $RANDOM" > "p/c$c-f$f.txt"; fi
     done
     git add p && git commit -q -m "feat: add batch $c" || exit 1
   done)
  [ "$(git -C "$dir" rev-list --count HEAD)" = "$commits" ] || { echo "history $1: wrong commit count" >&2; exit 1; }
}

# push SCENARIO SHAPE ROUND: push the shape's history to a new repository of the scenario's project, append a CSV line.
push() {
  local project=${PROJECT[$1]} repo=s$2r$3 start out code secs
  api -X POST "$BB/rest/api/1.0/projects/$project/repos" -d "{\"name\":\"$repo\"}" >/dev/null
  start=$(now)
  out=$(git -C "$WORK/h$2" push "$SCM/$(echo "$project" | tr A-Z a-z)/$repo.git" HEAD:refs/heads/feature/perf 2>&1); code=$?
  secs=$(python3 -c "print(f'{$(now) - $start:.2f}')")
  local limit; limit=$(grep -c 'not all checked' <<<"$out")
  local reported; reported=$(grep -c 'git-commit-sentinel-bitbucket' <<<"$out")
  local files=${2#*x}
  [ "$3" = warmup ] || echo "$3,$2,${2%x*},${files%s},$1,$secs,$code,$limit,$reported" >> "$OUT"
  printf '%-7s %-7s %-17s %8ss exit=%s limit=%s reported=%s\n' "$3" "$2" "$1" "$secs" "$code" "$limit" "$reported"
  if [ "$code" != 0 ] || [ "$reported" != 0 ]; then
    echo "$out" | sed 's/^/    /'
    printf '== round %s, %s, %s\n%s\n' "$3" "$2" "$1" "$out" >> "${OUT%.csv}-reported.txt"
  fi
}

echo "== setup"
setup
for shape in $SHAPES; do history "$shape"; done
[ -d "$WORK/h1x1" ] || history 1x1
mkdir -p "$(dirname "$OUT")"; rm -f "${OUT%.csv}-reported.txt"
echo "round,shape,commits,files_per_commit,scenario,seconds,exit,limit_reached,reported_lines" > "$OUT"

echo "== warm-up (not recorded)"
for scenario in none messages files both; do push $scenario 1x1 warmup; done

echo "== $RUNS rounds"
for round in $(seq 1 "$RUNS"); do
  for shape in $SHAPES; do
    scenarios=(none messages files both)
    [ "$shape" = "$BREAKDOWN_SHAPE" ] && scenarios+=(files-paths files-paths-size files-paths-head)
    n=${#scenarios[@]}
    for i in $(seq 0 $((n - 1))); do push "${scenarios[$(((i + round) % n))]}" "$shape" "$round"; done
  done
done
echo "== results in $OUT"

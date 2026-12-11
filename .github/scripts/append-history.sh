#!/usr/bin/env bash
# Append a run's summary to a file of the perf-data branch, which docs/performance.html and docs/concurrency.html chart.
# Each try starts again from the branch as it is, so concurrent runs and jobs cannot conflict.
#
#   GH_TOKEN=... .github/scripts/append-history.sh perf/summary.jsonl history.jsonl
#
# Needs GITHUB_REPOSITORY, GITHUB_SHA and GITHUB_RUN_ID (set by GitHub Actions) and a token that can push.
set -eu
summary=$1 file=$2
git config --global user.name "github-actions[bot]"
git config --global user.email "41898282+github-actions[bot]@users.noreply.github.com"
for attempt in 1 2 3 4 5; do
  rm -rf data && git init -q data
  git -C data remote add origin "https://x-access-token:$GH_TOKEN@github.com/$GITHUB_REPOSITORY.git"
  if git -C data fetch -q --depth 1 origin perf-data; then
    git -C data checkout -q -B perf-data FETCH_HEAD
  else
    git -C data checkout -q --orphan perf-data
  fi
  cat "$summary" >> "data/$file"
  git -C data add "$file"
  git -C data commit -q -m "chore(perf): record $file of ${GITHUB_SHA::7}, run $GITHUB_RUN_ID"
  git -C data push -q origin perf-data && exit 0
  sleep $((attempt * 10))
done
echo "could not push $file to perf-data" >&2
exit 1

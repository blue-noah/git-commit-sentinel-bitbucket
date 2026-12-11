# 17. Push timings on every CI run

## Status

Accepted

## Context

The cost of the hooks on a push was measured once, on a laptop
(`e2e/perf.sh`). A change that makes a hook slower would go unnoticed.

## Decision

- Every CI run measures push timings with `e2e/perf.sh` on Bitbucket
  9.4.13, with fewer and smaller pushes than a full local run, and keeps the
  CSV and its summary as the artifact `perf`.
- On main, the summary (`e2e/perf-summary.py`, one JSON line) is appended to
  `history.jsonl` on the `perf-data` branch, written only by CI.
- `docs/performance.html` reads that file from GitHub and charts the latest
  run and the history with Apache ECharts, styled with UnoCSS.

## Consequences

- The pipeline runs one more Bitbucket, in parallel with the end-to-end
  tests.
- GitHub-hosted runners vary: a single run is noisy, the history shows the
  trend.
- One job, on main only, may write to the repository: to `perf-data`.

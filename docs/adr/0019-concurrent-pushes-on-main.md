# 19. Concurrent pushes measured on main

## Status

Accepted

## Context

[ADR 0017](0017-push-timings-on-every-ci-run.md) measures one push at a
time. In production pushes arrive together: Bitbucket runs a limited number
of git operations at once and queues the rest, so a hook that makes each
push longer makes the queue longer for everyone.

## Decision

- On every commit to main, `e2e/load.sh` makes 1, 10, 50, 100, 250 and 500
  developers push at the same moment, 3 pushes each with no pause, for each
  scenario (no hook, commit messages hook, files hook, both), on Bitbucket
  9.4.13 with its defaults.
- Pull requests do not run it: it takes longer than the rest of the
  pipeline.
- The CSV is the artifact `load`; its summary (`e2e/load-summary.py`) is
  appended to `load.jsonl` on `perf-data` and charted by
  `docs/concurrency.html`.

## Consequences

- The developers and Bitbucket share one runner: the numbers are a relative
  measure, between scenarios and over time, not a sizing of a production
  cluster.

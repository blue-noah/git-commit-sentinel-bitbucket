# 24. Concurrent pushes: up to 150 developers in CI

## Status

Accepted

## Context

[ADR 0019](0019-concurrent-pushes-on-main.md) made 1 to 500 developers push at once on every commit to main. The first
run on main ([run 48756931269](https://github.com/blue-noah/git-commit-sentinel-bitbucket/actions/runs/48756931269)):

- Up to 100 developers, no push failed, in any scenario.
- At 250, with no hook, 107 of 750 pushes failed: Bitbucket and the developers share the 4 CPUs of the runner, and the
  runner, not the plugin, was the limit.
- The next wave never ended: `load.sh` stopped a push past `PUSH_TIMEOUT` by killing `git`, but `git-remote-http`
  kept the output open and the script waited for it. GitHub cancelled the job at 120 minutes, with no data.

## Decision

- CI makes 1, 10, 50, 100 and 150 developers push at once; the job stops at 60 minutes. This amends ADR 0019.
- `load.sh` runs each push in a process group of its own and, past `PUSH_TIMEOUT`, kills the whole group.
- 250, 500 and more stay possible with `USERS` on a larger machine.

## Consequences

- The measure stays below the runner's own limit, where a difference between scenarios is the hooks'.
- How the hooks behave near Bitbucket's limits is not measured in CI.

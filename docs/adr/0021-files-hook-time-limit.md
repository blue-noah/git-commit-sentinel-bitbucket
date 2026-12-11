# 21. Files hook: a time limit per push

## Status

Accepted

## Context

Bitbucket runs a limited number of git operations at once, and a push holds one while its hooks run: past that number,
pushes wait in a queue, and fail past their wait. `maxCommits` and `maxFiles`
([ADR 0012](0012-branches-limits-and-failure-mode-per-hook.md)) bound the time of the files hook only if every read
costs the same, and it does not: on a busy server, with a slow disk or many pushes at once
([ADR 0019](0019-concurrent-pushes-on-main.md)), the same 5,000 files can take minutes instead of about 30 seconds.

## Decision

- New setting `maxSeconds`, default 30: past it, the rest of the push is not checked and counts as a failure, like
  the other limits (`onFailure` decides); errors already found still reject it. It amends ADR 0012.
- The time runs from the start of the check, on a monotonic clock, and is checked before each commit's changes are
  listed and before each file is read. The check never interrupts a read in progress, because interrupting
  Bitbucket's services from a plugin is not safe: a push can go past the limit by one read at most.
- The commit messages hook has no time limit: it reads no file, and adds nothing measurable to a push.

## Consequences

- A slow push holds a git operation for about `maxSeconds` at most, whatever the load of the server.
- With `onFailure: closed`, a push that takes longer to check than `maxSeconds` is rejected: on a slow server, raise
  `maxSeconds` rather than push in smaller parts.

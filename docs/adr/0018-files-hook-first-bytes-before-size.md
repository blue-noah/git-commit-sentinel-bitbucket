# 18. Files hook: first bytes before the size

## Status

Accepted

## Context

Reading a file's size (`ContentService.getSize`) and its first 8000 bytes
(`ContentService.streamFile`) each costs one git process in Bitbucket, about
3 ms per file: together nearly all the files hook's time
([performance page](https://blue-noah.github.io/git-commit-sentinel-bitbucket/performance.html)).

## Decision

- The first bytes are read first, once per file. A file shorter than 8000
  bytes is whole in them: its size is their count, with no `getSize`.
- `getSize` is called only for files of 8000 bytes or more. This amends the
  layer 1 of [ADR 0014](0014-content-checks-layered-by-cost.md).

## Consequences

- Most files cost one read instead of two.
- With `binary` off, the size of a short file is still read through
  `streamFile`, which costs about as much as `getSize`.

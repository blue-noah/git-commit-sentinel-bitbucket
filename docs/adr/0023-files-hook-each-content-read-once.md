# 23. Files hook: each content read once per push, changes listed without comments

## Status

Accepted

## Context

Nearly all the files hook's time is git processes in Bitbucket: one per commit to list its changes, one per added
file to read its first bytes, one more for the size of a file of 8000 bytes or more
([ADR 0018](0018-files-hook-first-bytes-before-size.md)).

- The same content often comes several times in one push: a copied file, an empty `__init__.py`, a file that several
  commits of the push add again. Each time it was read again.
- `ChangesRequest` asks Bitbucket for the comments on the changes by default (`withComments` is `true` in 9.4.13); the
  hook never uses them.

## Decision

- Each changed file carries git's id of its content (`Change.getContentId()`). Within one push, a content id is read
  once: the files that share it share its first bytes and its size. A file without a content id is read on its own.
  This amends ADR 0018.
- Only what the rules need is kept per content: whether it is binary, whether it is an image, its size; not the bytes.
  The cache lives as long as the push's check, so it holds a few dozen bytes per content and is never shared between
  pushes or repositories.
- Changes are listed with `withComments(false)`.
- Path rules still run for every path, and `maxFiles` still counts every file: only reads are saved.

## Consequences

- A push with repeated contents reads each one once; one with only distinct contents reads as many as before.
  `e2e/perf.sh` measures both ends: its shapes with distinct contents, and those with an "s" (`200x10s`) where every
  file has the same content.
- The single git process per push (`git cat-file --batch`) stays out: a new dependency and a larger change, for later.

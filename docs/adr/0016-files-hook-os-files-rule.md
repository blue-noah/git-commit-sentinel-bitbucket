# 16. Files hook: operating system files are an error

## Status

Accepted

## Context

`.DS_Store`, `Thumbs.db` and `desktop.ini` are written by the operating
system and are never meant to be committed. The `local-files` rule of
[ADR 0013](0013-files-hook-configuration.md) only warns about them, like
the IDE files and logs that some teams commit on purpose.

## Decision

- New rule `os-files`, default `error`: `.DS_Store`, `Thumbs.db`,
  `desktop.ini`. It amends the rules of ADR 0013.
- `local-files` keeps the other patterns, default `warn`.

## Consequences

- A push that adds an operating system file is rejected by default; a team
  that wants the old behaviour sets `rule-os-files` to `warn`.

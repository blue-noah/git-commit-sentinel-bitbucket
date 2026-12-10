# 12. Branches, limits and failure mode, per hook

## Status

Accepted

## Context

Hooks differ in cost and in the risk of letting a push through unchecked.

## Decision

- Each hook has its own `branchPattern` (default `feature/.+`) and
  `bypassUsers`.
- Files hook limits per push: `maxCommits` (default 500) and `maxFiles`
  (default 5000). Past a limit the rest of the push counts as a failure;
  errors already found still reject it.
- `onFailure` per hook, superseding [ADR 0005](0005-fail-open.md):
  - `open` (default): the push is accepted with a warning;
  - `closed`: the push is rejected, asking to tell the administrator.

  Either way the failure is logged at `ERROR`.
- Bypass users are never checked, whatever `onFailure`.

## Consequences

- With `closed`, a failure blocks pushes until an admin acts.

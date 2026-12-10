# 11. Files hook: forbidden paths and file size

## Status

Proposed, until an end-to-end test shows that `CommitService.streamChanges`
and `ContentService.getSize` see the pushed commits during pre-receive.

## Context

A pushed file stays in the history even if a later commit deletes it.

## Decision

- Every commit new to the repository on a checked branch is checked; merge
  commits are skipped ([ADR 0006](0006-scope-push-only-skip-merges.md)).
- Paths and change types come from `streamChanges`, sizes from `getSize`; no
  file content is read. This amends [ADR 0001](0001-push-time-enforcement.md)
  and [ADR 0002](0002-no-bundled-dependencies-no-io.md): the hook calls git
  through Bitbucket's services, within the limits of
  [ADR 0012](0012-branches-limits-and-failure-mode-per-hook.md).
- By change type:
  - `ADD`, `COPY`, `MOVE` (destination path): the rule's level.
  - `MODIFY`: at most a warning, `file-size` included.
  - `DELETE` and submodules: never reported.
- Rules `secrets`, `dumps`, `build-output`, `local-files`, `custom`,
  `file-size` ([ADR 0013](0013-files-hook-configuration.md)). If several match
  a file, the highest level wins.
- Patterns are gitignore-style globs (`*`, `**`, `?`), case-insensitive,
  implemented in `core`:
  - without `/`: a file name at any depth;
  - ending in `/`: a directory at any depth, and every file below it;
  - any other `/`: a path from the repository root.
- A rejection tells the developer to remove the file from the history (e.g.
  `fixup` the commit that deletes it into the one that adds it).
- What Bitbucket 9.4 does natively is checked before acceptance.

## Consequences

- A forbidden file never enters the repository through a checked push, even
  if a later commit of the same push deletes it.
- Files already in the repository are untouched; editing them warns.
- Unchecked branches stay unchecked: with the default `feature/.+`, a push to
  `main` is not checked, nor are commits pushed first to another branch
  (ADR 0001). A broader `branchPattern` covers them.
